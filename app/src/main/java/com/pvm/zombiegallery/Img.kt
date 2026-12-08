package com.pvm.zombiegallery

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.widget.ImageView
import com.bumptech.glide.Glide
import java.io.File
import kotlin.math.max

object Img {

    // Decodifica una imagen (incluye GIF, WebP y otras animadas) limitando el tamano.
    fun decodeDrawable(path: String, maxDim: Int): Drawable? = try {
        val src = ImageDecoder.createSource(File(path))
        ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val m = max(w, h)
            if (m > maxDim) {
                val f = maxDim.toFloat() / m
                decoder.setTargetSize(max(1, (w * f).toInt()), max(1, (h * f).toInt()))
            }
        }
    } catch (e: Throwable) {
        null
    }

    // Para editar: bitmap en memoria comun (no de hardware), hasta maxDim de lado largo.
    fun decodeBitmap(path: String, maxDim: Int): Bitmap? = try {
        val src = ImageDecoder.createSource(File(path))
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val m = max(w, h)
            if (m > maxDim) {
                val f = maxDim.toFloat() / m
                decoder.setTargetSize(max(1, (w * f).toInt()), max(1, (h * f).toInt()))
            }
        }
    } catch (e: Throwable) {
        null
    }

    // Miniatura cuadrada (un solo cuadro, sin animar).
    fun thumb(iv: ImageView, path: String, sizePx: Int) {
        Glide.with(iv.context)
            .asBitmap()
            .load(File(path))
            .override(sizePx, sizePx)
            .centerCrop()
            .into(iv)
    }
}
