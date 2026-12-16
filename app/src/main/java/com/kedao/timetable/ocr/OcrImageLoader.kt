package com.kedao.timetable.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

object OcrImageLoader {
    private const val MAX_DIMENSION = 2600

    suspend fun loadFromUri(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_DIMENSION) {
                    val scale = MAX_DIMENSION.toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val original = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选图片")
            original.use { stream ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, bounds)
                val longest = max(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (longest / sample > MAX_DIMENSION) sample *= 2
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val second = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("无法读取所选图片")
                second.use { BitmapFactory.decodeStream(it, null, options) }
                    ?: throw IllegalStateException("无法解码所选图片")
            }
        }
    }

    suspend fun loadFromAsset(context: Context, name: String): Bitmap = withContext(Dispatchers.IO) {
        context.assets.open(name).use { stream ->
            BitmapFactory.decodeStream(stream) ?: throw IllegalStateException("示例图片解码失败")
        }
    }
}
