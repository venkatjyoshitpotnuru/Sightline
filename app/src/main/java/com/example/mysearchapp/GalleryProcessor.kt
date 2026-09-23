package com.example.mysearchapp

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.Half
import android.util.Log
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GalleryProcessor(
    private val context: Context,
    private val onnxEngine: OnnxEngine,
    private val database: AppDatabase
) {
    private val ortEnv = OrtEnvironment.getEnvironment()

    // PRE-CALCULATED LOOKUP TABLES (Eliminates 150,000 math operations per image)
    private val rLut = ShortArray(256)
    private val gLut = ShortArray(256)
    private val bLut = ShortArray(256)

    init {
        val rScale = 1.0f / (255.0f * 0.26862954f)
        val rOffset = 0.48145466f / 0.26862954f
        val gScale = 1.0f / (255.0f * 0.26130258f)
        val gOffset = 0.4578275f / 0.26130258f
        val bScale = 1.0f / (255.0f * 0.27577711f)
        val bOffset = 0.40821073f / 0.27577711f

        for (i in 0..255) {
            rLut[i] = Half.toHalf((i * rScale) - rOffset)
            gLut[i] = Half.toHalf((i * gScale) - gOffset)
            bLut[i] = Half.toHalf((i * bScale) - bOffset)
        }
    }

    suspend fun syncGallery(batchLimit: Int, onProgress: suspend (Int, Int) -> Unit): Int = withContext(Dispatchers.IO) {
        var newlyProcessed = 0
        var examinedCount = 0

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val cursor = context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )

        if (cursor == null || cursor.count == 0) {
            throw Exception("No images found on device, or storage permission is completely blocked.")
        }

        cursor.use {
            val targetLimit = if (batchLimit == Int.MAX_VALUE) it.count else minOf(it.count, batchLimit)
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)

            while (it.moveToNext() && examinedCount < targetLimit) {
                examinedCount++
                onProgress(examinedCount, targetLimit)

                val id = it.getLong(idColumn)
                val path = it.getString(dataColumn)
                val lastModified = it.getLong(dateColumn)

                try {
                    val existing = database.imageDao().getCachedImage(path)
                    if (existing != null) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    )

                    var originalBitmap: Bitmap? = null

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try {
                            originalBitmap = context.contentResolver.loadThumbnail(contentUri, Size(224, 224), null)
                        } catch (e: Exception) {}
                    }

                    if (originalBitmap == null) {
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(contentUri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, options)
                        }

                        options.inSampleSize = calculateInSampleSize(options, 224, 224)
                        options.inJustDecodeBounds = false

                        originalBitmap = context.contentResolver.openInputStream(contentUri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, options)
                        }
                    }

                    if (originalBitmap == null) {
                        throw Exception("Android blocked image stream access for: $path")
                    }

                    val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 224, 224, true)

                    val tensor = bitmapToOnnxTensor(scaledBitmap)
                    val embedding = onnxEngine.encodeImage(tensor)
                    tensor.close()

                    val entity = ImageEntity(
                        imagePath = path,
                        lastModified = lastModified,
                        embeddingBytes = floatArrayToByteArray(embedding)
                    )
                    database.imageDao().insertImage(entity)
                    newlyProcessed++

                    if (scaledBitmap != originalBitmap) {
                        scaledBitmap.recycle()
                    }
                    originalBitmap.recycle()

                } catch (e: Exception) {
                    Log.e("AuraDebug", "Failed to process image: $path", e)
                    if (newlyProcessed == 0) {
                        throw Exception("Crash on Image 1: ${e.message ?: e.javaClass.simpleName}")
                    }
                }
            }
        }

        return@withContext newlyProcessed
    }

    private fun bitmapToOnnxTensor(bitmap: Bitmap): OnnxTensor {
        val width = 224
        val height = 224
        val channels = 3
        val numPixels = width * height

        val byteBuffer = ByteBuffer.allocateDirect(channels * numPixels * 2)
        byteBuffer.order(ByteOrder.nativeOrder())
        val shortBuffer = byteBuffer.asShortBuffer()

        val intValues = IntArray(numPixels)
        bitmap.getPixels(intValues, 0, width, 0, 0, width, height)

        val shortArray = ShortArray(channels * numPixels)

        // BLINDINGLY FAST LOOP: Zero math, just instant array lookups
        for (i in 0 until numPixels) {
            val pixel = intValues[i]
            shortArray[i] = rLut[(pixel shr 16) and 0xFF]
            shortArray[i + numPixels] = gLut[(pixel shr 8) and 0xFF]
            shortArray[i + 2 * numPixels] = bLut[pixel and 0xFF]
        }

        shortBuffer.put(shortArray)

        val shape = longArrayOf(1, 3, height.toLong(), width.toLong())
        return OnnxTensor.createTensor(ortEnv, byteBuffer, shape, OnnxJavaType.FLOAT16)
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun floatArrayToByteArray(floatArray: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(floatArray.size * 4)
        buffer.order(ByteOrder.nativeOrder())
        for (f in floatArray) {
            buffer.putFloat(f)
        }
        return buffer.array()
    }
}