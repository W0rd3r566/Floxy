package dev.floxy.profiles

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import dev.floxy.UnreadableQr

internal fun readQr(resolver: ContentResolver, uri: Uri): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw UnreadableQr()
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2_048) sample *= 2

    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw UnreadableQr()
    val source = try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
    } finally {
        bitmap.recycle()
    }

    val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    val reader = QRCodeReader()
    for (image in listOf(source, source.invert())) {
        try {
            return reader.decode(BinaryBitmap(HybridBinarizer(image)), hints).text
        } catch (_: ReaderException) {
            reader.reset()
        }
    }
    throw UnreadableQr()
}
