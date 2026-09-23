package com.example.mysearchapp

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.nio.ShortBuffer

object ImagePreprocessor {

    // Standard OpenAI CLIP normalization constants
    private val MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
    private val STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)

    fun process(imagePath: String, env: OrtEnvironment): OnnxTensor? {
        val bitmap = BitmapFactory.decodeFile(imagePath) ?: return null

        // 1. Resize to exactly 224x224 (The resolution CLIP requires)
        val resizedBitmap = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
        val pixels = IntArray(224 * 224)
        resizedBitmap.getPixels(pixels, 0, 224, 0, 0, 224, 224)

        // 2. Prepare a ShortBuffer for FP16 data (Shape: 1 Batch x 3 Colors x 224 W x 224 H)
        val shortBuffer = ShortBuffer.allocate(3 * 224 * 224)

        // 3. Extract RGB, normalize, and convert to 16-bit Float
        for (c in 0 until 3) {
            for (i in 0 until 224 * 224) {
                val pixel = pixels[i]
                val colorValue = when (c) {
                    0 -> ((pixel shr 16) and 0xFF) / 255.0f // Red
                    1 -> ((pixel shr 8) and 0xFF) / 255.0f  // Green
                    else -> (pixel and 0xFF) / 255.0f       // Blue
                }

                val normalized = (colorValue - MEAN[c]) / STD[c]
                shortBuffer.put(float32ToFloat16(normalized))
            }
        }
        shortBuffer.rewind()

        // 4. Create an explicitly typed FLOAT16 OnnxTensor
        val shape = longArrayOf(1, 3, 224, 224)
        return OnnxTensor.createTensor(env, shortBuffer, shape, OnnxJavaType.FLOAT16)
    }

    /**
     * Fast IEEE 754 converter from 32-bit Float to 16-bit Float (Short).
     * This bridges the gap between Android's 32-bit architecture and the 16-bit ONNX model.
     */
    private fun float32ToFloat16(f: Float): Short {
        val bits = java.lang.Float.floatToIntBits(f)
        val sign = (bits ushr 16) and 0x8000
        var value = bits and 0x7fffffff
        var exp = (value ushr 23) - 127
        var mantissa = value and 0x007fffff

        if (exp == 128) {
            if (mantissa != 0) mantissa = (mantissa ushr 13) or 1
            return (sign or (31 shl 10) or mantissa).toShort()
        }
        if (exp > 15) return (sign or (31 shl 10)).toShort()
        if (exp > -15) {
            exp += 15
            mantissa = mantissa ushr 13
            return (sign or (exp shl 10) or mantissa).toShort()
        }
        if (exp > -25) {
            mantissa = mantissa or 0x00800000
            mantissa = mantissa ushr (-exp - 14 + 13)
            return (sign or mantissa).toShort()
        }
        return sign.toShort()
    }
}