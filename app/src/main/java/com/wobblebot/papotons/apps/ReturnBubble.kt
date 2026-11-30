package com.wobblebot.papotons.apps

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.theme.PapotonsLightColorScheme

private const val RING_WIDTH_DP = 5f
private const val FULL_TURN_DEGREES = 360f
private const val TOP_DEGREES = -90f

/**
 * La bulle qui ramène à Papotons, par-dessus l'appli lancée : l'icône de Papotons dans un anneau
 * qui se vide avec le temps. Une `View` dessinée à la main : Compose dans une fenêtre de service
 * demanderait de fabriquer un cycle de vie, pour un rond et un arc.
 */
class ReturnBubble(context: Context) : View(context) {
    private val ringWidthPx = RING_WIDTH_DP * resources.displayMetrics.density
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PapotonsLightColorScheme.surface.toArgb() }
    private val trackPaint = ringPaint(PapotonsLightColorScheme.surfaceVariant.toArgb())
    private val remainingPaint = ringPaint(PapotonsLightColorScheme.primary.toArgb())
    private val ringBounds = RectF()
    private val icon = checkNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)) { "Launcher icon missing" }

    /** De 1 (temps entier) à 0 (temps fini). */
    var remainingFraction: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private fun ringPaint(ringColor: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidthPx
        strokeCap = Paint.Cap.ROUND
        color = ringColor
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        val inset = ringWidthPx / 2
        ringBounds.set(inset, inset, width - inset, height - inset)
        val iconInset = (ringWidthPx * 2).toInt()
        icon.setBounds(iconInset, iconInset, width - iconInset, height - iconInset)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawOval(ringBounds, backgroundPaint)
        icon.draw(canvas)
        canvas.drawArc(ringBounds, 0f, FULL_TURN_DEGREES, false, trackPaint)
        canvas.drawArc(ringBounds, TOP_DEGREES, FULL_TURN_DEGREES * remainingFraction, false, remainingPaint)
    }
}
