package com.wobblebot.papotons.apps

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.wobblebot.papotons.MainActivity
import com.wobblebot.papotons.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

private const val TAG = "AppTimeService"
private const val NOTIFICATION_ID = 1
private const val CHANNEL_ID = "app_time"
private const val TICK_INTERVAL_MS = 1_000L
private const val BUBBLE_SIZE_DP = 56
private const val BUBBLE_MARGIN_DP = 16

/** Ramène l'activité existante sans en créer une seconde, qui perdrait la phrase en cours. */
fun returnToPapotonsIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

/**
 * Décompte le temps de l'appli lancée et ramène Papotons à l'échéance. Service au premier plan :
 * sans lui, Android gèle ou tue le processus en arrière-plan et rien ne ramènerait l'enfant. S'arrête
 * dès que la session s'arrête (Papotons a repris, par quelque chemin que ce soit).
 */
@AndroidEntryPoint
class AppTimeService : Service() {
    @Inject
    lateinit var session: AppSession

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isCounting = false
    private var lastStartId = 0
    private var bubble: ReturnBubble? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (!startInForeground()) {
            session.stop()
            // The app is already opening (launchApp does not wait for this refusal): without a countdown, bring the child back now.
            startActivity(returnToPapotonsIntent(this))
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!isCounting) {
            isCounting = true
            scope.launch {
                session.timer.collectLatest { timer ->
                    if (timer == null) {
                        removeBubble()
                        // Seulement si aucun nouveau départ n'est arrivé depuis : une appli relancée aussitôt garde son décompte.
                        stopSelf(lastStartId)
                    } else {
                        countDown(timer)
                    }
                }
            }
        }
        // Processus tué : pas de relance, Android 15 la refuserait sans fenêtre visible.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        removeBubble()
        super.onDestroy()
    }

    private fun startInForeground(): Boolean {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.app_notification_channel))
                .build(),
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.app_notification_title))
            .setContentText(getString(R.string.app_notification_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, returnToPapotonsIntent(this), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            true
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "Foreground service refused: bringing the child back", exception)
            false
        } catch (exception: SecurityException) {
            Log.w(TAG, "Foreground service refused: bringing the child back", exception)
            false
        }
    }

    /** Vérifié chaque seconde, bulle ou pas : une bulle refusée n'arrête pas le décompte. */
    private suspend fun countDown(timer: AppTimer) {
        showBubble()
        var minutesShown = -1
        while (!timer.isOver(SystemClock.elapsedRealtime())) {
            val now = SystemClock.elapsedRealtime()
            bubble?.remainingFraction = timer.remainingFraction(now)
            val minutesLeft = timer.minutesLeft(now)
            if (minutesLeft != minutesShown) {
                minutesShown = minutesLeft
                bubble?.contentDescription = resources.getQuantityString(R.plurals.app_bubble_time_left, minutesLeft, minutesLeft)
            }
            delay(TICK_INTERVAL_MS)
        }
        // La bulle reste, « temps fini », tant que Papotons n'a pas repris : si le retour est bloqué, l'enfant a encore un bouton.
        bubble?.remainingFraction = 0f
        bubble?.contentDescription = getString(R.string.app_bubble_time_over)
        repeat(MAX_RETURN_ATTEMPTS) { attempt ->
            Log.i(TAG, "Return to Papotons requested (attempt ${attempt + 1}, ${SystemClock.elapsedRealtime() - timer.deadlineMs} ms after the deadline)")
            startActivity(returnToPapotonsIntent(this))
            delay(RETURN_RETRY_INTERVAL_MS)
        }
        Log.w(TAG, "Papotons did not come back after $MAX_RETURN_ATTEMPTS attempts: the return is blocked")
        session.stop()
    }

    private fun showBubble() {
        if (bubble != null) return
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission withdrawn: counting down without the bubble")
            return
        }
        val density = resources.displayMetrics.density
        val sizePx = (BUBBLE_SIZE_DP * density).roundToInt()
        val marginPx = (BUBBLE_MARGIN_DP * density).roundToInt()
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = marginPx
            y = marginPx
        }
        val view = ReturnBubble(this).apply {
            setOnClickListener { startActivity(returnToPapotonsIntent(context)) }
        }
        try {
            getSystemService(WindowManager::class.java).addView(view, params)
            bubble = view
        } catch (exception: WindowManager.BadTokenException) {
            Log.w(TAG, "Bubble refused: counting down without it", exception)
        } catch (exception: SecurityException) {
            Log.w(TAG, "Bubble refused: counting down without it", exception)
        }
    }

    private fun removeBubble() {
        val view = bubble ?: return
        bubble = null
        try {
            getSystemService(WindowManager::class.java).removeViewImmediate(view)
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Bubble already gone", exception)
        }
    }
}
