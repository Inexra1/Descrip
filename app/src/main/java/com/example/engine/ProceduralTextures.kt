package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

object ProceduralTextures {

    fun uploadTexture(bitmap: Bitmap, repeat: Boolean = true): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        // Trilinear minification: all procedural bitmaps are power-of-two, so ES 2.0
        // mipmaps are legal and distant walls/floors stop shimmering.
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return id
    }

    fun createConcreteWallBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(42, 48, 54))
        val rnd = Random(42)
        val paint = Paint()
        // Subtle weathered noise blocks
        for (i in 0 until 650) {
            val v = 34 + rnd.nextInt(26)
            paint.color = Color.rgb(v, v + 3, v + 6)
            val x = rnd.nextFloat() * size
            val y = rnd.nextFloat() * size
            c.drawRect(x, y, x + 6 + rnd.nextInt(14), y + 4 + rnd.nextInt(10), paint)
        }
        // Horizontal concrete seam & industrial stripe
        paint.color = Color.rgb(24, 28, 32)
        c.drawRect(0f, 124f, size.toFloat(), 132f, paint)
        c.drawRect(126f, 0f, 130f, size.toFloat(), paint)
        // Lower muted crimson/amber containment band
        paint.color = Color.rgb(112, 34, 34)
        c.drawRect(0f, 184f, size.toFloat(), 196f, paint)
        // Warning chevrons on top edge of stripe
        paint.color = Color.rgb(176, 108, 22)
        for (x in -size until size * 2 step 32) {
            c.drawLine(x.toFloat(), 184f, (x + 12).toFloat(), 196f, paint.apply { strokeWidth = 5f })
        }
        // Rivet bolts
        paint.color = Color.rgb(72, 80, 88)
        for (y in listOf(16f, 114f, 142f, 240f)) {
            for (x in listOf(16f, 114f, 142f, 240f)) {
                c.drawCircle(x, y, 3f, paint)
            }
        }
        return bmp
    }

    fun createFloorTileBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(30, 35, 40))
        val rnd = Random(7)
        val paint = Paint()
        for (i in 0 until 550) {
            val v = 24 + rnd.nextInt(22)
            paint.color = Color.rgb(v, v + 2, v + 5)
            val x = rnd.nextFloat() * size
            val y = rnd.nextFloat() * size
            c.drawRect(x, y, x + 8 + rnd.nextInt(14), y + 8 + rnd.nextInt(14), paint)
        }
        // Industrial steel tile grid
        paint.color = Color.rgb(18, 22, 26)
        paint.strokeWidth = 6f
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint.apply { style = Paint.Style.STROKE })
        c.drawLine(size / 2f, 0f, size / 2f, size.toFloat(), paint)
        c.drawLine(0f, size / 2f, size.toFloat(), size / 2f, paint)
        // Subtle diamond tread ticks
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(46, 53, 60)
        for (y in 20 until size step 32) {
            for (x in 20 until size step 32) {
                c.drawRect(x.toFloat(), y.toFloat(), (x + 6).toFloat(), (y + 2).toFloat(), paint)
            }
        }
        return bmp
    }

    fun createHazardDoorBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(48, 52, 56))
        val paint = Paint()
        // Steel diagonal stripes
        paint.color = Color.rgb(217, 119, 7)
        paint.strokeWidth = 22f
        for (x in -size until size * 2 step 56) {
            c.drawLine(x.toFloat(), 0f, (x + size).toFloat(), size.toFloat(), paint)
        }
        // Dark steel armored plates leaving hazard border visible
        paint.color = Color.rgb(34, 38, 43)
        c.drawRect(0f, 34f, size.toFloat(), 222f, paint)
        paint.color = Color.rgb(185, 28, 28)
        c.drawRect(24f, 114f, size - 24f, 142f, paint)
        paint.color = Color.rgb(24, 28, 32)
        paint.strokeWidth = 8f
        c.drawLine(size / 2f, 0f, size / 2f, size.toFloat(), paint)
        return bmp
    }

    fun createCrateBitmap(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(58, 66, 62))
        val paint = Paint()
        paint.color = Color.rgb(38, 44, 42)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        c.drawRect(5f, 5f, size - 5f, size - 5f, paint)
        paint.strokeWidth = 6f
        c.drawLine(10f, 10f, size - 10f, size - 10f, paint)
        c.drawLine(size - 10f, 10f, 10f, size - 10f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(190, 128, 36)
        c.drawRect(44f, 54f, 84f, 74f, paint)
        return bmp
    }
}
