package com.example.feature.avatar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.Base64
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream

/**
 * Pure Android Canvas renderer used identically inside Compose previews, animated game
 * scenes (Tug of War, Avatar Throw, Penalty Shootout), AND PNG export for profile photos!
 */
object SnapAvatarRenderer {

    fun renderToDataUri(config: SnapAvatarConfig, sizePx: Int = 256): String {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawAvatar(canvas, sizePx.toFloat(), sizePx.toFloat(), config, drawBackdrop = true)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
        bmp.recycle()
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/png;base64,$b64"
    }

    fun drawAvatar(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: SnapAvatarConfig,
        drawBackdrop: Boolean = true
    ) {
        val s = minOf(width, height)
        val cx = width / 2f
        val cy = height / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val skin = SnapAvatarConfig.SKIN_TONES[config.skinIndex.coerceIn(0, SnapAvatarConfig.SKIN_TONES.lastIndex)].toInt()
        val hair = SnapAvatarConfig.HAIR_COLORS[config.hairColorIndex.coerceIn(0, SnapAvatarConfig.HAIR_COLORS.lastIndex)].toInt()
        val outfit = SnapAvatarConfig.OUTFIT_COLORS[config.outfitIndex.coerceIn(0, SnapAvatarConfig.OUTFIT_COLORS.lastIndex)].toInt()
        val backdrop = SnapAvatarConfig.BACKDROP_PAIRS[config.backdropIndex.coerceIn(0, SnapAvatarConfig.BACKDROP_PAIRS.lastIndex)]

        if (drawBackdrop) {
            paint.shader = LinearGradient(
                0f, 0f, width, height,
                backdrop.first.toInt(), backdrop.second.toInt(),
                Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy, s * 0.5f, paint)
            paint.shader = null

            // Subtle glossy highlight bubble
            paint.color = 0x26FFFFFF
            canvas.drawCircle(cx - s * 0.18f, cy - s * 0.22f, s * 0.28f, paint)
        }

        // Back hair layer (long / bob / curly puff / space buns)
        paint.color = hair
        paint.style = Paint.Style.FILL
        when (config.hairStyleIndex) {
            1 -> { // Curly puff
                canvas.drawCircle(cx - s * 0.18f, cy - s * 0.21f, s * 0.14f, paint)
                canvas.drawCircle(cx + s * 0.18f, cy - s * 0.21f, s * 0.14f, paint)
                canvas.drawCircle(cx, cy - s * 0.27f, s * 0.17f, paint)
                canvas.drawCircle(cx - s * 0.25f, cy - s * 0.08f, s * 0.11f, paint)
                canvas.drawCircle(cx + s * 0.25f, cy - s * 0.08f, s * 0.11f, paint)
            }
            3 -> { // Long flow
                canvas.drawRoundRect(
                    RectF(cx - s * 0.28f, cy - s * 0.20f, cx + s * 0.28f, cy + s * 0.36f),
                    s * 0.16f, s * 0.16f, paint
                )
            }
            4 -> { // Bob
                canvas.drawRoundRect(
                    RectF(cx - s * 0.27f, cy - s * 0.20f, cx + s * 0.27f, cy + s * 0.22f),
                    s * 0.18f, s * 0.18f, paint
                )
            }
            6 -> { // Space buns
                canvas.drawCircle(cx - s * 0.22f, cy - s * 0.28f, s * 0.105f, paint)
                canvas.drawCircle(cx + s * 0.22f, cy - s * 0.28f, s * 0.105f, paint)
            }
        }

        // Shoulders & hoodie/outfit
        paint.color = outfit
        val bodyPath = Path().apply {
            moveTo(cx - s * 0.36f, cy + s * 0.50f)
            quadTo(cx - s * 0.34f, cy + s * 0.22f, cx - s * 0.12f, cy + s * 0.21f)
            lineTo(cx + s * 0.12f, cy + s * 0.21f)
            quadTo(cx + s * 0.34f, cy + s * 0.22f, cx + s * 0.36f, cy + s * 0.50f)
            close()
        }
        canvas.drawPath(bodyPath, paint)

        // Hoodie collar/strings accent
        paint.color = 0x33FFFFFF
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.022f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx - s * 0.07f, cy + s * 0.28f, cx - s * 0.07f, cy + s * 0.41f, paint)
        canvas.drawLine(cx + s * 0.07f, cy + s * 0.28f, cx + s * 0.07f, cy + s * 0.41f, paint)
        paint.style = Paint.Style.FILL

        // Neck & chin shadow
        paint.color = darken(skin, 0.08f)
        canvas.drawRoundRect(
            RectF(cx - s * 0.075f, cy + s * 0.12f, cx + s * 0.075f, cy + s * 0.28f),
            s * 0.05f, s * 0.05f, paint
        )

        // Ears
        paint.color = skin
        canvas.drawCircle(cx - s * 0.21f, cy - s * 0.01f, s * 0.055f, paint)
        canvas.drawCircle(cx + s * 0.21f, cy - s * 0.01f, s * 0.055f, paint)
        paint.color = darken(skin, 0.14f)
        canvas.drawCircle(cx - s * 0.21f, cy - s * 0.01f, s * 0.026f, paint)
        canvas.drawCircle(cx + s * 0.21f, cy - s * 0.01f, s * 0.026f, paint)

        // Face oval
        paint.color = skin
        canvas.drawOval(
            RectF(cx - s * 0.205f, cy - s * 0.23f, cx + s * 0.205f, cy + s * 0.19f),
            paint
        )

        // Subtle rosy cheeks
        paint.color = 0x38FF6B7A
        canvas.drawOval(RectF(cx - s * 0.16f, cy + s * 0.015f, cx - s * 0.085f, cy + s * 0.06f), paint)
        canvas.drawOval(RectF(cx + s * 0.085f, cy + s * 0.015f, cx + s * 0.16f, cy + s * 0.06f), paint)

        // Front hair layer (skipped only if covered by beanie/cap/bucket)
        val hatCoversHair = config.hatIndex in 1..3
        if (!hatCoversHair) {
            paint.color = hair
            when (config.hairStyleIndex) {
                0 -> { // Short Fade
                    canvas.drawArc(
                        RectF(cx - s * 0.215f, cy - s * 0.26f, cx + s * 0.215f, cy - s * 0.03f),
                        180f, 180f, true, paint
                    )
                    canvas.drawRoundRect(
                        RectF(cx - s * 0.16f, cy - s * 0.28f, cx + s * 0.16f, cy - s * 0.16f),
                        s * 0.06f, s * 0.06f, paint
                    )
                }
                1 -> { // Curly puff front bangs
                    canvas.drawCircle(cx - s * 0.11f, cy - s * 0.19f, s * 0.075f, paint)
                    canvas.drawCircle(cx, cy - s * 0.20f, s * 0.08f, paint)
                    canvas.drawCircle(cx + s * 0.11f, cy - s * 0.19f, s * 0.075f, paint)
                }
                2 -> { // Side wave
                    val p = Path().apply {
                        moveTo(cx - s * 0.215f, cy - s * 0.09f)
                        quadTo(cx - s * 0.23f, cy - s * 0.29f, cx + s * 0.05f, cy - s * 0.28f)
                        quadTo(cx + s * 0.26f, cy - s * 0.25f, cx + s * 0.21f, cy - s * 0.07f)
                        quadTo(cx + s * 0.06f, cy - s * 0.19f, cx - s * 0.215f, cy - s * 0.09f)
                        close()
                    }
                    canvas.drawPath(p, paint)
                }
                3, 4 -> { // Long flow / Bob swept fringe
                    val p = Path().apply {
                        moveTo(cx - s * 0.22f, cy - s * 0.06f)
                        quadTo(cx - s * 0.23f, cy - s * 0.28f, cx, cy - s * 0.275f)
                        quadTo(cx + s * 0.23f, cy - s * 0.28f, cx + s * 0.22f, cy - s * 0.06f)
                        quadTo(cx + s * 0.08f, cy - s * 0.18f, cx - s * 0.05f, cy - s * 0.15f)
                        quadTo(cx - s * 0.15f, cy - s * 0.18f, cx - s * 0.22f, cy - s * 0.06f)
                        close()
                    }
                    canvas.drawPath(p, paint)
                }
                5 -> { // Spiky quiff
                    val p = Path().apply {
                        moveTo(cx - s * 0.20f, cy - s * 0.12f)
                        lineTo(cx - s * 0.16f, cy - s * 0.28f)
                        lineTo(cx - s * 0.06f, cy - s * 0.22f)
                        lineTo(cx + s * 0.01f, cy - s * 0.34f)
                        lineTo(cx + s * 0.08f, cy - s * 0.22f)
                        lineTo(cx + s * 0.18f, cy - s * 0.29f)
                        lineTo(cx + s * 0.20f, cy - s * 0.12f)
                        quadTo(cx, cy - s * 0.18f, cx - s * 0.20f, cy - s * 0.12f)
                        close()
                    }
                    canvas.drawPath(p, paint)
                }
                6 -> { // Space buns front hairline
                    canvas.drawArc(
                        RectF(cx - s * 0.21f, cy - s * 0.25f, cx + s * 0.21f, cy - s * 0.05f),
                        180f, 180f, true, paint
                    )
                }
                7 -> { // Buzz
                    paint.alpha = 185
                    canvas.drawArc(
                        RectF(cx - s * 0.20f, cy - s * 0.235f, cx + s * 0.20f, cy - s * 0.08f),
                        180f, 180f, true, paint
                    )
                    paint.alpha = 255
                }
            }
        }

        // Eyebrows
        paint.color = darken(hair, 0.05f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.022f
        paint.strokeCap = Paint.Cap.ROUND
        val eyeY = cy - s * 0.02f
        val leftX = cx - s * 0.082f
        val rightX = cx + s * 0.082f
        when (config.browsIndex) {
            0 -> {
                canvas.drawLine(leftX - s * 0.036f, eyeY - s * 0.055f, leftX + s * 0.036f, eyeY - s * 0.062f, paint)
                canvas.drawLine(rightX - s * 0.036f, eyeY - s * 0.062f, rightX + s * 0.036f, eyeY - s * 0.055f, paint)
            }
            1 -> {
                canvas.drawArc(RectF(leftX - s * 0.042f, eyeY - s * 0.092f, leftX + s * 0.042f, eyeY - s * 0.038f), 200f, 140f, false, paint)
                canvas.drawArc(RectF(rightX - s * 0.042f, eyeY - s * 0.092f, rightX + s * 0.042f, eyeY - s * 0.038f), 200f, 140f, false, paint)
            }
            2 -> {
                canvas.drawLine(leftX - s * 0.038f, eyeY - s * 0.068f, leftX + s * 0.036f, eyeY - s * 0.046f, paint)
                canvas.drawLine(rightX - s * 0.036f, eyeY - s * 0.046f, rightX + s * 0.038f, eyeY - s * 0.068f, paint)
            }
            3 -> {
                canvas.drawLine(leftX - s * 0.036f, eyeY - s * 0.055f, leftX + s * 0.036f, eyeY - s * 0.060f, paint)
                canvas.drawArc(RectF(rightX - s * 0.042f, eyeY - s * 0.10f, rightX + s * 0.042f, eyeY - s * 0.042f), 200f, 140f, false, paint)
            }
        }

        // Eyes
        paint.style = Paint.Style.FILL
        val eyeColor = 0xFF18151A.toInt()
        when (config.eyesIndex) {
            0 -> { // Happy dot eyes
                paint.color = eyeColor
                canvas.drawCircle(leftX, eyeY, s * 0.028f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.028f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX - s * 0.008f, eyeY - s * 0.009f, s * 0.009f, paint)
                canvas.drawCircle(rightX - s * 0.008f, eyeY - s * 0.009f, s * 0.009f, paint)
            }
            1 -> { // Sparkle big eyes
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX, eyeY, s * 0.038f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.038f, paint)
                paint.color = eyeColor
                canvas.drawCircle(leftX, eyeY, s * 0.026f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.026f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX - s * 0.01f, eyeY - s * 0.011f, s * 0.011f, paint)
                canvas.drawCircle(rightX - s * 0.01f, eyeY - s * 0.011f, s * 0.011f, paint)
            }
            2 -> { // Chill half-lids
                paint.color = eyeColor
                canvas.drawOval(RectF(leftX - s * 0.030f, eyeY - s * 0.018f, leftX + s * 0.030f, eyeY + s * 0.022f), paint)
                canvas.drawOval(RectF(rightX - s * 0.030f, eyeY - s * 0.018f, rightX + s * 0.030f, eyeY + s * 0.022f), paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.018f
                canvas.drawLine(leftX - s * 0.035f, eyeY - s * 0.015f, leftX + s * 0.035f, eyeY - s * 0.015f, paint)
                canvas.drawLine(rightX - s * 0.035f, eyeY - s * 0.015f, rightX + s * 0.035f, eyeY - s * 0.015f, paint)
                paint.style = Paint.Style.FILL
            }
            3 -> { // Wink
                paint.color = eyeColor
                canvas.drawCircle(leftX, eyeY, s * 0.028f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX - s * 0.008f, eyeY - s * 0.008f, s * 0.009f, paint)
                paint.color = eyeColor
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.022f
                canvas.drawArc(RectF(rightX - s * 0.032f, eyeY - s * 0.014f, rightX + s * 0.032f, eyeY + s * 0.026f), 195f, 150f, false, paint)
                paint.style = Paint.Style.FILL
            }
            4 -> { // Starry
                paint.color = 0xFFFBBF24.toInt()
                canvas.drawCircle(leftX, eyeY, s * 0.031f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.031f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX - s * 0.009f, eyeY - s * 0.009f, s * 0.011f, paint)
                canvas.drawCircle(rightX - s * 0.009f, eyeY - s * 0.009f, s * 0.011f, paint)
            }
            5 -> { // Focused
                paint.color = eyeColor
                canvas.drawCircle(leftX, eyeY + s * 0.004f, s * 0.025f, paint)
                canvas.drawCircle(rightX, eyeY + s * 0.004f, s * 0.025f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(leftX + s * 0.007f, eyeY - s * 0.004f, s * 0.008f, paint)
                canvas.drawCircle(rightX + s * 0.007f, eyeY - s * 0.004f, s * 0.008f, paint)
            }
        }

        // Cute subtle nose
        paint.color = darken(skin, 0.16f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.016f
        canvas.drawArc(RectF(cx - s * 0.022f, cy + s * 0.012f, cx + s * 0.022f, cy + s * 0.048f), 20f, 140f, false, paint)

        // Mouth / Mood
        val mouthY = cy + s * 0.092f
        paint.color = 0xFF6B282E.toInt()
        when (config.mouthIndex) {
            0 -> { // Big smile
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.022f
                canvas.drawArc(RectF(cx - s * 0.068f, mouthY - s * 0.04f, cx + s * 0.068f, mouthY + s * 0.04f), 15f, 150f, false, paint)
            }
            1 -> { // Smirk
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.022f
                canvas.drawLine(cx - s * 0.045f, mouthY + s * 0.008f, cx + s * 0.055f, mouthY - s * 0.018f, paint)
            }
            2 -> { // Laugh open grin
                paint.style = Paint.Style.FILL
                canvas.drawArc(RectF(cx - s * 0.07f, mouthY - s * 0.032f, cx + s * 0.07f, mouthY + s * 0.055f), 0f, 180f, true, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawRect(cx - s * 0.05f, mouthY - s * 0.008f, cx + s * 0.05f, mouthY + s * 0.010f, paint)
            }
            3 -> { // Cool flat smile
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.020f
                canvas.drawLine(cx - s * 0.046f, mouthY, cx + s * 0.046f, mouthY, paint)
            }
            4 -> { // Oh!
                paint.style = Paint.Style.FILL
                canvas.drawOval(RectF(cx - s * 0.028f, mouthY - s * 0.024f, cx + s * 0.028f, mouthY + s * 0.032f), paint)
            }
            5 -> { // Cheeky tongue out
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.020f
                canvas.drawArc(RectF(cx - s * 0.062f, mouthY - s * 0.034f, cx + s * 0.062f, mouthY + s * 0.032f), 15f, 150f, false, paint)
                paint.style = Paint.Style.FILL
                paint.color = 0xFFFF6B8A.toInt()
                canvas.drawOval(RectF(cx - s * 0.022f, mouthY + s * 0.004f, cx + s * 0.024f, mouthY + s * 0.052f), paint)
            }
        }

        // Glasses overlay
        when (config.glassesIndex) {
            1 -> { // Round wire
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.016f
                paint.color = 0xFFE4E4E7.toInt()
                canvas.drawCircle(leftX, eyeY, s * 0.056f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.056f, paint)
                canvas.drawLine(leftX + s * 0.056f, eyeY, rightX - s * 0.056f, eyeY, paint)
            }
            2 -> { // Cool Shades
                paint.style = Paint.Style.FILL
                paint.color = 0xFF0E0E12.toInt()
                canvas.drawRoundRect(RectF(leftX - s * 0.066f, eyeY - s * 0.038f, leftX + s * 0.058f, eyeY + s * 0.038f), s * 0.02f, s * 0.02f, paint)
                canvas.drawRoundRect(RectF(rightX - s * 0.058f, eyeY - s * 0.038f, rightX + s * 0.066f, eyeY + s * 0.038f), s * 0.02f, s * 0.02f, paint)
                paint.strokeWidth = s * 0.016f
                paint.style = Paint.Style.STROKE
                canvas.drawLine(leftX + s * 0.056f, eyeY - s * 0.012f, rightX - s * 0.056f, eyeY - s * 0.012f, paint)
                paint.color = 0x55FFFFFF
                canvas.drawLine(leftX - s * 0.036f, eyeY - s * 0.018f, leftX - s * 0.012f, eyeY + s * 0.014f, paint)
            }
            3 -> { // Heart frames
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.018f
                paint.color = 0xFFFB7185.toInt()
                canvas.drawCircle(leftX, eyeY, s * 0.052f, paint)
                canvas.drawCircle(rightX, eyeY, s * 0.052f, paint)
                canvas.drawLine(leftX + s * 0.052f, eyeY, rightX - s * 0.052f, eyeY, paint)
            }
            4 -> { // Neon tech visor
                paint.style = Paint.Style.FILL
                paint.color = 0xCC22D3EE.toInt()
                canvas.drawRoundRect(RectF(cx - s * 0.165f, eyeY - s * 0.038f, cx + s * 0.165f, eyeY + s * 0.038f), s * 0.03f, s * 0.03f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.014f
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawRoundRect(RectF(cx - s * 0.165f, eyeY - s * 0.038f, cx + s * 0.165f, eyeY + s * 0.038f), s * 0.03f, s * 0.03f, paint)
            }
        }

        // Headwear overlay
        paint.style = Paint.Style.FILL
        when (config.hatIndex) {
            1 -> { // Beanie
                paint.color = darken(outfit, 0.25f)
                canvas.drawArc(RectF(cx - s * 0.22f, cy - s * 0.34f, cx + s * 0.22f, cy - s * 0.02f), 180f, 180f, true, paint)
                paint.color = outfit
                canvas.drawRoundRect(RectF(cx - s * 0.235f, cy - s * 0.18f, cx + s * 0.235f, cy - s * 0.105f), s * 0.04f, s * 0.04f, paint)
            }
            2 -> { // Baseball Cap
                paint.color = darken(outfit, 0.20f)
                canvas.drawArc(RectF(cx - s * 0.22f, cy - s * 0.31f, cx + s * 0.22f, cy - s * 0.06f), 180f, 180f, true, paint)
                paint.color = 0xFF18181B.toInt()
                canvas.drawRoundRect(RectF(cx - s * 0.18f, cy - s * 0.18f, cx + s * 0.29f, cy - s * 0.13f), s * 0.03f, s * 0.03f, paint)
            }
            3 -> { // Bucket hat
                paint.color = 0xFFF4EBE5.toInt()
                canvas.drawRoundRect(RectF(cx - s * 0.19f, cy - s * 0.30f, cx + s * 0.19f, cy - s * 0.14f), s * 0.08f, s * 0.08f, paint)
                paint.color = 0xFFE5D7CE.toInt()
                canvas.drawOval(RectF(cx - s * 0.29f, cy - s * 0.19f, cx + s * 0.29f, cy - s * 0.105f), paint)
            }
            4 -> { // Crown
                paint.color = 0xFFFBBF24.toInt()
                val crown = Path().apply {
                    moveTo(cx - s * 0.14f, cy - s * 0.22f)
                    lineTo(cx - s * 0.15f, cy - s * 0.35f)
                    lineTo(cx - s * 0.05f, cy - s * 0.28f)
                    lineTo(cx, cy - s * 0.39f)
                    lineTo(cx + s * 0.05f, cy - s * 0.28f)
                    lineTo(cx + s * 0.15f, cy - s * 0.35f)
                    lineTo(cx + s * 0.14f, cy - s * 0.22f)
                    close()
                }
                canvas.drawPath(crown, paint)
                paint.color = 0xFFFB7185.toInt()
                canvas.drawCircle(cx, cy - s * 0.26f, s * 0.02f, paint)
            }
            5 -> { // Gaming Headphones
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.032f
                paint.color = 0xFF1F2937.toInt()
                canvas.drawArc(RectF(cx - s * 0.245f, cy - s * 0.285f, cx + s * 0.245f, cy + s * 0.08f), 190f, 160f, false, paint)
                paint.style = Paint.Style.FILL
                paint.color = outfit
                canvas.drawRoundRect(RectF(cx - s * 0.275f, cy - s * 0.08f, cx - s * 0.195f, cy + s * 0.07f), s * 0.04f, s * 0.04f, paint)
                canvas.drawRoundRect(RectF(cx + s * 0.195f, cy - s * 0.08f, cx + s * 0.275f, cy + s * 0.07f), s * 0.04f, s * 0.04f, paint)
            }
        }
    }

    private fun darken(color: Int, factor: Float): Int {
        val a = (color ushr 24) and 0xFF
        val r = (((color ushr 16) and 0xFF) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (((color ushr 8) and 0xFF) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * (1f - factor)).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

@Composable
fun SnapAvatar(
    config: SnapAvatarConfig,
    size: Dp = 52.dp,
    drawBackdrop: Boolean = true,
    contentDescription: String = "Custom avatar",
    modifier: Modifier = Modifier
) {
    val clipped = if (drawBackdrop) modifier.clip(CircleShape) else modifier
    ComposeCanvas(
        modifier = clipped
            .size(size)
            .semantics { this.contentDescription = contentDescription }
    ) {
        drawIntoCanvas { canvas ->
            SnapAvatarRenderer.drawAvatar(
                canvas = canvas.nativeCanvas,
                width = this.size.width,
                height = this.size.height,
                config = config,
                drawBackdrop = drawBackdrop
            )
        }
    }
}

@Composable
fun SnapAvatarFromConfig(
    encodedConfig: String?,
    fallbackSeed: String,
    size: Dp = 52.dp,
    drawBackdrop: Boolean = true,
    contentDescription: String = "Player avatar",
    modifier: Modifier = Modifier
) {
    val config = remember(encodedConfig, fallbackSeed) {
        SnapAvatarConfig.decode(encodedConfig, fallbackSeed)
    }
    SnapAvatar(
        config = config,
        size = size,
        drawBackdrop = drawBackdrop,
        contentDescription = contentDescription,
        modifier = modifier
    )
}
