package com.example.mysearchapp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Converts a FloatArray (ONNX embedding) to a ByteArray (for Room database storage).
 */
fun FloatArray.toByteArray(): ByteArray {
    val buffer = ByteBuffer.allocate(this.size * 4)
    buffer.order(ByteOrder.LITTLE_ENDIAN)
    for (float in this) {
        buffer.putFloat(float)
    }
    return buffer.array()
}

/**
 * Converts a ByteArray (from Room database) back into a FloatArray (for cosine similarity).
 */
fun ByteArray.toFloatArray(): FloatArray {
    val buffer = ByteBuffer.wrap(this)
    buffer.order(ByteOrder.LITTLE_ENDIAN)
    val floatArray = FloatArray(this.size / 4)
    for (i in floatArray.indices) {
        floatArray[i] = buffer.float
    }
    return floatArray
}