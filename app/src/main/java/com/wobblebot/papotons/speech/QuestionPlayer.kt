package com.wobblebot.papotons.speech

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import javax.inject.Inject

private const val TAG = "QuestionPlayer"
private const val MILLISECONDS_PER_SECOND = 1_000L

/**
 * Plays the file of a question, its last syllable raised. Test seam: [RecoveringSpeaker], which orders
 * questions and the words touched meanwhile, is tested on the JVM with a fake player.
 */
interface QuestionPlayer {
    /** Reads [file] (then deletes it) and plays it; any previous question stops. */
    fun play(file: File, listener: Listener)

    /** Stops the question being read or played: its listener hears nothing more. */
    fun stop()

    fun release()

    /** Always called on the main thread, at most one of [onFinished] and [onFailed]. */
    interface Listener {
        fun onStarted(durationMs: Long)

        fun onFinished()

        /** Nothing was played: the sentence must be said another way. */
        fun onFailed()
    }
}

/** Main thread only. A worker reads and raises the sound; the main thread plays it, if still wanted. */
class AndroidQuestionPlayer @Inject constructor() : QuestionPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    /** Bumped by every play and stop: a worker result for an older value is thrown away. */
    private var token = 0L
    private var track: AudioTrack? = null

    override fun play(file: File, listener: QuestionPlayer.Listener) {
        stop()
        val playToken = token
        try {
            worker.execute {
                val audio = try {
                    readQuestion(file)
                } catch (throwable: Throwable) {
                    // Out of memory on a long sentence, or a bug in the rise: the sentence is still said, flat.
                    Log.e(TAG, "Question could not be prepared", throwable)
                    file.delete()
                    null
                }
                mainHandler.post { if (playToken == token) start(audio, listener) }
            }
        } catch (exception: RejectedExecutionException) {
            Log.w(TAG, "Question player released", exception)
            file.delete()
            mainHandler.post { if (playToken == token) listener.onFailed() }
        }
    }

    private fun readQuestion(file: File): PcmAudio? {
        val bytes = try {
            file.readBytes()
        } catch (exception: IOException) {
            Log.w(TAG, "Question file unreadable", exception)
            return null
        } finally {
            file.delete()
        }
        val audio = readPcm16Mono(bytes) ?: run {
            Log.w(TAG, "Question file of ${bytes.size} bytes is not PCM 16-bit mono")
            return null
        }
        val raised = riseFinalSyllable(audio.samples, audio.sampleRate)
        if (raised == null) Log.i(TAG, "Final syllable not raised (none voiced near the end, too short, or already rising): played as synthesized")
        return raised?.let { PcmAudio(it, audio.sampleRate) } ?: audio
    }

    private fun start(audio: PcmAudio?, listener: QuestionPlayer.Listener) {
        if (audio == null || audio.samples.isEmpty()) {
            listener.onFailed()
            return
        }
        val playToken = token
        try {
            val newTrack = createTrack(audio)
            track = newTrack
            check(newTrack.setNotificationMarkerPosition(audio.samples.size) == AudioTrack.SUCCESS) { "End marker refused" }
            newTrack.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(reached: AudioTrack) {
                    if (playToken != token) return
                    releaseTrack()
                    listener.onFinished()
                }

                override fun onPeriodicNotification(reached: AudioTrack) = Unit
            }, mainHandler)
            newTrack.play()
        } catch (exception: RuntimeException) {
            // IllegalArgumentException, UnsupportedOperationException or IllegalStateException alike.
            Log.w(TAG, "Question could not be played", exception)
            releaseTrack()
            listener.onFailed()
            return
        }
        listener.onStarted(audio.samples.size * MILLISECONDS_PER_SECOND / audio.sampleRate)
    }

    private fun createTrack(audio: PcmAudio): AudioTrack {
        val created = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(audio.sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(audio.samples.size * Short.SIZE_BYTES)
            .build()
        try {
            val written = created.write(audio.samples, 0, audio.samples.size)
            check(written == audio.samples.size) { "Only $written of ${audio.samples.size} samples written" }
            check(created.state == AudioTrack.STATE_INITIALIZED) { "Track not initialized" }
        } catch (exception: RuntimeException) {
            created.release()
            throw exception
        }
        return created
    }

    override fun stop() {
        token++
        releaseTrack()
    }

    override fun release() {
        stop()
        worker.shutdownNow()
    }

    private fun releaseTrack() {
        val playing = track ?: return
        track = null
        try {
            playing.stop()
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "Question track stop failed", exception)
        }
        playing.release()
    }
}
