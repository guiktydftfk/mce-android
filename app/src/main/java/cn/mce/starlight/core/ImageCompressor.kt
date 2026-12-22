package cn.mce.starlight.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * v0.4.8：发帖 / 回帖图片压缩。
 *
 * v0.4.20：
 *  - 无论原图多大都先按尺寸压缩并转 JPEG。旧实现 ≤512KB 直接返回原始字节，
 *    高分辨率但体积小的截图 / PNG 会绕过压缩，被论坛的「服务器限制无法上传分辨率过高」
 *    （Discuz 上传状态 13）拒绝。
 *  - 按 EXIF 方向把照片摆正（旧实现重编码后方向丢失）。
 *  - 服务器仍提示过大/分辨率过高时，上传层会按 [UPLOAD_TIERS] 继续降档重试。
 */
object ImageCompressor {

    private const val DEFAULT_MAX_DIMEN = 1600
    private const val DEFAULT_QUALITY = 85

    /** 上传被「过大 / 分辨率过高」拒绝时依次尝试的档位（最长边 px → JPEG 质量） */
    val UPLOAD_TIERS: List<Pair<Int, Int>> = listOf(
        1600 to 85,
        1200 to 80,
        900 to 75,
        720 to 70,
    )

    /**
     * 返回压缩后的 JPEG 字节；无法解码时返回 null（调用方据此提示/重试）。
     * @param maxDimen 最长边上限（px）
     * @param quality JPEG 质量
     */
    fun compress(
        context: Context,
        uri: Uri,
        maxDimen: Int = DEFAULT_MAX_DIMEN,
        quality: Int = DEFAULT_QUALITY,
    ): ByteArray? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatchingCancellable {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimen) sample *= 2
        val decoded = runCatchingCancellable {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(
                    it,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            }
        }.getOrNull() ?: return null

        var bitmap = decoded
        val longest = max(bitmap.width, bitmap.height)
        if (longest > maxDimen) {
            val ratio = maxDimen.toFloat() / longest
            val scaled = runCatchingCancellable {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            }.getOrNull()
            if (scaled != null && scaled !== bitmap) {
                bitmap.recycle()
                bitmap = scaled
            }
        }

        // 拍照照片常见 EXIF 方向 6/8；转成 Bitmap 再压 JPEG 会丢掉 EXIF，这里先摆正
        val oriented = applyExifOrientation(context, uri, bitmap)
        if (oriented !== bitmap) {
            bitmap.recycle()
            bitmap = oriented
        }

        val out = ByteArrayOutputStream()
        val ok = runCatchingCancellable {
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }.getOrDefault(false)
        bitmap.recycle()
        val bytes = out.toByteArray()
        return if (ok && bytes.isNotEmpty()) bytes else null
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatchingCancellable {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return bitmap
        }
        return runCatchingCancellable {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    /** 上传用文件名（统一 jpg，避免服务端按扩展名拒绝） */
    fun jpegName(prefix: String): String = "${prefix}_${System.currentTimeMillis()}.jpg"
}
