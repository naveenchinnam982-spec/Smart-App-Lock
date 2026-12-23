package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Privacy-first, OOM-safe local photo manager storing:
 *  - Background wallpapers in `filesDir/lock_wallpapers/`
 *  - Circular Profile Pictures (DP) separately in `filesDir/lock_dp/`
 *
 * Changing or clearing one NEVER affects the other. Supports JPG, JPEG, PNG, and WebP,
 * downsamples oversized camera images safely, persists permanently across reboots, and
 * caches decoded bitmaps in a bounded LruCache.
 */
object WallpaperStorageManager {

    private const val TAG = "WallpaperStorage"
    private const val WALLPAPER_DIR_NAME = "lock_wallpapers"
    private const val DP_DIR_NAME = "lock_dp"
    private const val MAX_OUTPUT_WIDTH = 1080
    private const val MAX_OUTPUT_HEIGHT = 1920
    private const val MAX_DP_SIZE = 512
    private const val MAX_DECODE_DIMENSION = 1600
    private const val JPEG_QUALITY = 90

    // Bounded in-memory cache (16 MB max) to render lock wallpapers & DP instantaneously without OOM
    private val bitmapCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun getWallpaperDirectory(context: Context): File {
        val dir = File(context.applicationContext.filesDir, WALLPAPER_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getDpDirectory(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DP_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getCachedBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val cached = bitmapCache.get(path)
        return if (cached != null && !cached.isRecycled) cached else null
    }

    suspend fun decodeUriSafely(
        context: Context,
        uri: Uri,
        maxDimension: Int = MAX_DECODE_DIMENSION
    ): Bitmap? = withContext(Dispatchers.IO) {
        // 1. Primary path on Android 9+: ImageDecoder (handles EXIF orientation & HEIC/WebP/PNG/JPG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val largest = max(width, height)
                    if (largest > maxDimension && largest > 0) {
                        val scale = maxDimension.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
                if (decoded != null) return@withContext decoded
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "OOM in ImageDecoder, falling back to downsampled stream", e)
                System.gc()
            } catch (e: Throwable) {
                Log.w(TAG, "ImageDecoder failed for URI, falling back to stream decoder", e)
            }
        }

        // 2. Fallback path: downsampled InputStream via ContentResolver
        try {
            val streamBitmap = decodeStreamDownsampled(context, uri, maxDimension)
            if (streamBitmap != null) return@withContext streamBitmap
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "OOM in stream decoder, retrying at half resolution", e)
            System.gc()
            try {
                val smaller = decodeStreamDownsampled(context, uri, maxDimension / 2)
                if (smaller != null) return@withContext smaller
            } catch (_: Throwable) {
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Stream decode failed, trying file descriptor fallback", e)
        }

        // 3. Final fallback: ParcelFileDescriptor decode for provider URIs that do not support multiple openInputStream calls
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, opts)
                } else {
                    null
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "All image URI decode paths failed", e)
            null
        }
    }

    private fun decodeStreamDownsampled(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    /**
     * Loads a saved wallpaper or DP [File] from bounded cache or disk without OOM.
     * Returns null gracefully if the file has been deleted or corrupted.
     */
    suspend fun loadSavedWallpaper(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        getCachedBitmap(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists() || file.length() <= 0L) return@withContext null
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_OUTPUT_HEIGHT)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts)
                if (bitmap != null) {
                    bitmapCache.put(path, bitmap)
                }
                bitmap
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "OOM loading saved image, clearing cache", e)
                bitmapCache.evictAll()
                null
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading saved image file", e)
                null
            }
        }
    }

    /**
     * Crops, zooms, pans, resizes, and permanently saves a Background Wallpaper into `lock_wallpapers/`.
     */
    suspend fun saveCroppedBitmap(
        context: Context,
        sourceBitmap: Bitmap,
        targetKey: String,
        zoom: Float = 1f,
        panXFraction: Float = 0f,
        panYFraction: Float = 0f,
        targetAspectRatio: Float = 9f / 16f,
        previousPath: String? = null
    ): File? = withContext(Dispatchers.IO) {
        saveCroppedInternal(
            dir = getWallpaperDirectory(context),
            filePrefix = "wp_${sanitizeKey(targetKey)}",
            sourceBitmap = sourceBitmap,
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = panYFraction,
            targetAspectRatio = targetAspectRatio,
            maxW = MAX_OUTPUT_WIDTH,
            maxH = MAX_OUTPUT_HEIGHT,
            previousPath = previousPath
        )
    }

    /**
     * Crops, zooms, pans, resizes, and permanently saves a square 1:1 Profile Picture (DP)
     * into the strictly separate `lock_dp/` directory. Never touches background wallpapers.
     */
    suspend fun saveCroppedDpBitmap(
        context: Context,
        sourceBitmap: Bitmap,
        zoom: Float = 1f,
        panXFraction: Float = 0f,
        panYFraction: Float = 0f,
        previousPath: String? = null
    ): File? = withContext(Dispatchers.IO) {
        saveCroppedInternal(
            dir = getDpDirectory(context),
            filePrefix = "dp_profile",
            sourceBitmap = sourceBitmap,
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = panYFraction,
            targetAspectRatio = 1f,
            maxW = MAX_DP_SIZE,
            maxH = MAX_DP_SIZE,
            previousPath = previousPath
        )
    }

    private suspend fun saveCroppedInternal(
        dir: File,
        filePrefix: String,
        sourceBitmap: Bitmap,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        targetAspectRatio: Float,
        maxW: Int,
        maxH: Int,
        previousPath: String?
    ): File? {
        return try {
            val cropped = cropBitmapForLockScreen(
                source = sourceBitmap,
                zoom = zoom.coerceIn(1f, 5f),
                panXFraction = panXFraction,
                panYFraction = panYFraction,
                targetAspectRatio = targetAspectRatio
            )
            val scaled = scaleToMaxBounds(cropped, maxW, maxH)
            val outFile = File(dir, "${filePrefix}_${System.currentTimeMillis()}.jpg")

            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                fos.flush()
            }

            if (scaled !== cropped && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (cropped !== sourceBitmap && !cropped.isRecycled) {
                cropped.recycle()
            }

            if (!previousPath.isNullOrBlank() && previousPath != outFile.absolutePath) {
                deleteWallpaperFile(previousPath)
            }

            loadSavedWallpaper(outFile.absolutePath)
            outFile
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "OOM saving cropped image", e)
            bitmapCache.evictAll()
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving cropped image", e)
            null
        }
    }

    internal fun cropBitmapForLockScreen(
        source: Bitmap,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        targetAspectRatio: Float
    ): Bitmap {
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()
        if (srcW <= 1f || srcH <= 1f) return source

        val srcAspect = srcW / srcH
        val baseCropW: Float
        val baseCropH: Float
        if (srcAspect > targetAspectRatio) {
            baseCropH = srcH
            baseCropW = srcH * targetAspectRatio
        } else {
            baseCropW = srcW
            baseCropH = srcW / targetAspectRatio
        }

        val clampedZoom = zoom.coerceIn(1f, 5f)
        val cropW = (baseCropW / clampedZoom).coerceIn(1f, srcW)
        val cropH = (baseCropH / clampedZoom).coerceIn(1f, srcH)

        val centerX = (srcW / 2f) - (panXFraction * baseCropW / clampedZoom)
        val centerY = (srcH / 2f) - (panYFraction * baseCropH / clampedZoom)

        val left = (centerX - cropW / 2f).coerceIn(0f, (srcW - cropW).coerceAtLeast(0f)).roundToInt()
        val top = (centerY - cropH / 2f).coerceIn(0f, (srcH - cropH).coerceAtLeast(0f)).roundToInt()
        val finalW = cropW.roundToInt().coerceIn(1, source.width - left)
        val finalH = cropH.roundToInt().coerceIn(1, source.height - top)

        return Bitmap.createBitmap(source, left, top, finalW, finalH)
    }

    internal fun scaleToMaxBounds(bitmap: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxW && h <= maxH) return bitmap
        val ratio = min(maxW.toFloat() / w.toFloat(), maxH.toFloat() / h.toFloat())
        val newW = (w * ratio).roundToInt().coerceAtLeast(1)
        val newH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sampleSize = 1
        var curW = width
        var curH = height
        while (curW > maxDim * 2 || curH > maxDim * 2) {
            curW /= 2
            curH /= 2
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    fun deleteWallpaperFile(path: String?) {
        if (path.isNullOrBlank()) return
        bitmapCache.remove(path)
        try {
            val file = File(path)
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete image file", e)
        }
    }

    fun deleteAllWallpapers(context: Context) {
        try {
            val dir = getWallpaperDirectory(context)
            dir.listFiles()?.forEach {
                bitmapCache.remove(it.absolutePath)
                it.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clear wallpaper directory", e)
        }
    }

    fun deleteAllProfilePhotos(context: Context) {
        try {
            val dir = getDpDirectory(context)
            dir.listFiles()?.forEach {
                bitmapCache.remove(it.absolutePath)
                it.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clear DP directory", e)
        }
    }

    fun deleteAllMedia(context: Context) {
        deleteAllWallpapers(context)
        deleteAllProfilePhotos(context)
        bitmapCache.evictAll()
    }

    fun clearMemoryCache() {
        bitmapCache.evictAll()
    }

    private fun sanitizeKey(raw: String): String {
        return raw.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(48).ifBlank { "global" }
    }
}
