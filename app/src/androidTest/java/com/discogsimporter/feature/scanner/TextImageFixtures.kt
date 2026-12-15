package com.discogsimporter.feature.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

internal object TextImageFixtures {
    fun album(): Bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).apply {
        val canvas = Canvas(this)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 76f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("MILES DAVIS", 100f, 220f, paint)
        canvas.drawText("KIND OF BLUE", 100f, 370f, paint)
    }
}
