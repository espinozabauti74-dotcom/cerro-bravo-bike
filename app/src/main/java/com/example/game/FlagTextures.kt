package com.example.game

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates crisp high-resolution procedural OpenGL ES textures for:
 * 1) Club Sportivo Independiente Rivadavia (Mendoza) — navy blue flag with white circular emblem,
 *    "INDEPENDIENTE RIVADAVIA" / "MENDOZA" curved lettering, interlocked CSIR monogram & golden star.
 * 2) Bandera de la República Argentina — celeste/blanco/celeste with golden Sol de Mayo.
 */
object FlagTextureFactory {

    fun uploadTexture(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return texId
    }

    fun createIndependienteRivadaviaBitmap(width: Int = 512, height: Int = 340): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Deep navy blue field matching the reference flag
        val bgGrad = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            Color.rgb(14, 34, 78),
            Color.rgb(8, 22, 54),
            Shader.TileMode.CLAMP,
        )
        paint.shader = bgGrad
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        // Subtle diagonal fabric fold sheen for realistic cloth look
        drawClothSheen(canvas, width.toFloat(), height.toFloat(), alpha = 26)

        // Center of circular emblem
        val cx = width * 0.50f
        val cy = height * 0.53f
        val outerR = height * 0.315f
        val innerR = height * 0.212f

        // Crisp navy backing inside crest so sheen doesn't wash out text contrast
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(10, 26, 62)
        canvas.drawCircle(cx, cy, outerR, paint)

        // Outer white ring
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = height * 0.025f
        canvas.drawCircle(cx, cy, outerR, paint)

        // Inner white ring separating text band from monogram
        paint.strokeWidth = height * 0.022f
        canvas.drawCircle(cx, cy, innerR, paint)

        // Curved uppercase lettering: "INDEPENDIENTE RIVADAVIA" (upper arc) & "MENDOZA" (lower arc)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = height * 0.068f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
        val textRadiusTop = (outerR + innerR) * 0.5f - textPaint.textSize * 0.28f
        val topRect = RectF(cx - textRadiusTop, cy - textRadiusTop, cx + textRadiusTop, cy + textRadiusTop)
        val topPath = Path().apply {
            addArc(topRect, 188f, 164f)
        }
        canvas.drawTextOnPath("INDEPENDIENTE RIVADAVIA", topPath, 0f, textPaint.textSize * 0.58f, textPaint)

        val textRadiusBot = (outerR + innerR) * 0.5f + textPaint.textSize * 0.24f
        val botRect = RectF(cx - textRadiusBot, cy - textRadiusBot, cx + textRadiusBot, cy + textRadiusBot)
        val botPath = Path().apply {
            addArc(botRect, 152f, -124f)
        }
        canvas.drawTextOnPath("MENDOZA", botPath, 0f, -textPaint.textSize * 0.05f, textPaint)

        // Iconic stylized interlocked white CSIR monogram inside the inner ring
        drawCsirMonogram(canvas, cx, cy, innerR * 0.80f)

        // Golden champion star positioned at the upper-right of the circular emblem
        val starCx = cx + outerR * 0.82f
        val starCy = cy - outerR * 0.90f
        drawFivePointStar(
            canvas = canvas,
            cx = starCx,
            cy = starCy,
            outerR = height * 0.072f,
            innerR = height * 0.029f,
            color = Color.rgb(245, 203, 66),
        )

        // Thin white stitched hoist trim on left & subtle outer seam
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(235, 240, 242, 246)
        canvas.drawRect(0f, 0f, 7f, height.toFloat(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.argb(90, 255, 255, 255)
        canvas.drawRect(1.5f, 1.5f, width - 1.5f, height - 1.5f, paint)

        return bmp
    }

    private fun drawCsirMonogram(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = r * 0.135f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Outer "C" arc wrapping around the left & bottom-right
        val cRect = RectF(cx - r * 0.92f, cy - r * 0.92f, cx + r * 0.92f, cy + r * 0.92f)
        canvas.drawArc(cRect, 62f, 248f, false, p)

        // Inner concentric "C" arc mirroring the double-line crest
        val cInner = RectF(cx - r * 0.66f, cy - r * 0.66f, cx + r * 0.66f, cy + r * 0.66f)
        canvas.drawArc(cInner, 75f, 215f, false, p)

        // Central bold "I" vertical bar
        canvas.drawLine(cx - r * 0.10f, cy - r * 0.72f, cx - r * 0.10f, cy + r * 0.66f, p)

        // Interlocking "S" curve crossing through the center
        val sPath = Path().apply {
            moveTo(cx + r * 0.24f, cy - r * 0.56f)
            cubicTo(
                cx - r * 0.42f, cy - r * 0.66f,
                cx - r * 0.48f, cy - r * 0.12f,
                cx + r * 0.02f, cy + r * 0.02f,
            )
            cubicTo(
                cx + r * 0.46f, cy + r * 0.14f,
                cx + r * 0.40f, cy + r * 0.62f,
                cx - r * 0.28f, cy + r * 0.54f,
            )
        }
        canvas.drawPath(sPath, p)

        // Bold "R" bowl & diagonal leg on the right side
        val rBowl = RectF(cx - r * 0.06f, cy - r * 0.42f, cx + r * 0.58f, cy + r * 0.12f)
        canvas.drawArc(rBowl, -90f, 180f, false, p)
        canvas.drawLine(cx - r * 0.06f, cy - r * 0.42f, cx + r * 0.26f, cy - r * 0.42f, p)
        canvas.drawLine(cx - r * 0.06f, cy + r * 0.12f, cx + r * 0.26f, cy + r * 0.12f, p)
        canvas.drawLine(cx + r * 0.18f, cy + r * 0.12f, cx + r * 0.56f, cy + r * 0.58f, p)
    }

    fun createArgentinaFlagBitmap(width: Int = 512, height: Int = 340): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val bandH = height / 3f
        val celeste = Color.rgb(116, 172, 223) // Official Argentine sky blue #74ACDF

        // Top celeste stripe
        paint.color = celeste
        canvas.drawRect(0f, 0f, width.toFloat(), bandH + 1f, paint)
        // Center pure white stripe
        paint.color = Color.rgb(252, 252, 254)
        canvas.drawRect(0f, bandH, width.toFloat(), bandH * 2f + 1f, paint)
        // Bottom celeste stripe
        paint.color = celeste
        canvas.drawRect(0f, bandH * 2f, width.toFloat(), height.toFloat(), paint)

        // Authentic Golden Sol de Mayo in the center
        drawSolDeMayo(canvas, width * 0.5f, height * 0.5f, bandH * 0.41f)

        // Subtle cloth fold sheen
        drawClothSheen(canvas, width.toFloat(), height.toFloat(), alpha = 20)

        // White hoist binding edge
        paint.color = Color.argb(230, 244, 246, 250)
        canvas.drawRect(0f, 0f, 7f, height.toFloat(), paint)

        return bmp
    }

    private fun drawSolDeMayo(canvas: Canvas, cx: Float, cy: Float, maxR: Float) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(246, 180, 14) // #F6B40E
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(138, 92, 10)
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        val faceR = maxR * 0.44f

        // 32 alternating rays (16 straight tapered, 16 wavy)
        val totalRays = 32
        for (i in 0 until totalRays) {
            val ang = (i * 2.0 * PI / totalRays).toFloat()
            val dirX = cos(ang)
            val dirY = sin(ang)
            val perpX = -dirY
            val perpY = dirX
            val isStraight = i % 2 == 0
            val rayPath = Path()
            val baseHalf = faceR * 0.16f
            val tipR = if (isStraight) maxR else maxR * 0.94f
            if (isStraight) {
                rayPath.moveTo(cx + dirX * faceR * 0.85f + perpX * baseHalf, cy + dirY * faceR * 0.85f + perpY * baseHalf)
                rayPath.lineTo(cx + dirX * tipR, cy + dirY * tipR)
                rayPath.lineTo(cx + dirX * faceR * 0.85f - perpX * baseHalf, cy + dirY * faceR * 0.85f - perpY * baseHalf)
                rayPath.close()
            } else {
                val midR = (faceR + tipR) * 0.52f
                val wave = faceR * 0.18f
                rayPath.moveTo(cx + dirX * faceR * 0.85f + perpX * baseHalf * 0.85f, cy + dirY * faceR * 0.85f + perpY * baseHalf * 0.85f)
                rayPath.quadTo(
                    cx + dirX * midR + perpX * wave, cy + dirY * midR + perpY * wave,
                    cx + dirX * tipR, cy + dirY * tipR,
                )
                rayPath.quadTo(
                    cx + dirX * midR - perpX * wave * 0.4f, cy + dirY * midR - perpY * wave * 0.4f,
                    cx + dirX * faceR * 0.85f - perpX * baseHalf * 0.85f, cy + dirY * faceR * 0.85f - perpY * baseHalf * 0.85f,
                )
                rayPath.close()
            }
            canvas.drawPath(rayPath, fillPaint)
            canvas.drawPath(rayPath, strokePaint)
        }

        // Radiant center disc
        canvas.drawCircle(cx, cy, faceR, fillPaint)
        canvas.drawCircle(cx, cy, faceR, strokePaint)

        // Minimal stylized sun face features
        strokePaint.strokeWidth = 2.0f
        canvas.drawLine(cx - faceR * 0.42f, cy - faceR * 0.18f, cx - faceR * 0.14f, cy - faceR * 0.22f, strokePaint)
        canvas.drawLine(cx + faceR * 0.14f, cy - faceR * 0.22f, cx + faceR * 0.42f, cy - faceR * 0.18f, strokePaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(138, 92, 10) }
        canvas.drawCircle(cx - faceR * 0.26f, cy - faceR * 0.06f, faceR * 0.08f, dotPaint)
        canvas.drawCircle(cx + faceR * 0.26f, cy - faceR * 0.06f, faceR * 0.08f, dotPaint)
        canvas.drawLine(cx, cy - faceR * 0.04f, cx, cy + faceR * 0.20f, strokePaint)
        canvas.drawArc(
            RectF(cx - faceR * 0.22f, cy + faceR * 0.26f, cx + faceR * 0.22f, cy + faceR * 0.48f),
            180f, 180f, false, strokePaint,
        )
    }

    private fun drawFivePointStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        outerR: Float,
        innerR: Float,
        color: Int,
    ) {
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (-PI / 2.0 + i * PI / 5.0).toFloat()
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, p)
    }

    private fun drawClothSheen(canvas: Canvas, w: Float, h: Float, alpha: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val sheen = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb(alpha, 255, 255, 255),
                Color.argb(alpha, 0, 0, 0),
                Color.argb((alpha * 0.9f).toInt(), 255, 255, 255),
                Color.argb(alpha, 0, 0, 0),
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        paint.shader = sheen
        canvas.drawRect(0f, 0f, w, h, paint)
    }
}
