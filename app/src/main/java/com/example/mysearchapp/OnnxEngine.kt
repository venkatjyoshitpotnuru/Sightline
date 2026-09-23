package com.example.mysearchapp

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer
import kotlin.math.sqrt

class OnnxEngine(private val context: Context) {

    // Public OrtEnvironment so ImagePreprocessor can allocate tensors directly
    val ortEnvironment: OrtEnvironment = OrtEnvironment.getEnvironment()

    private var textSession: OrtSession? = null
    private var visionSession: OrtSession? = null

    init {
        loadModels()
    }

    /**
     * Copies FP16 models from assets into internal cache and creates ORT sessions.
     */
    private fun loadModels() {
        val sessionOptions = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        }

        val textModelPath = copyAssetToInternalStorage("text_encoder_fp16.onnx")
        val visionModelPath = copyAssetToInternalStorage("vision_encoder_fp16.onnx")

        textSession = ortEnvironment.createSession(textModelPath, sessionOptions)
        visionSession = ortEnvironment.createSession(visionModelPath, sessionOptions)
    }

    /**
     * Executes the vision encoder model on a preprocessed image tensor (1, 3, 224, 224).
     * Automatically normalizes the output embedding vector to unit length (L2 norm).
     */
    fun encodeImage(imageTensor: OnnxTensor): FloatArray {
        val session = visionSession ?: throw IllegalStateException("Vision session is not initialized")
        val inputName = session.inputNames.iterator().next()

        session.run(mapOf(inputName to imageTensor)).use { results ->
            val rawOutput = results[0].value

            val embedding = when (rawOutput) {
                is Array<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    rawOutput[0] as FloatArray
                }
                is FloatBuffer -> {
                    val array = FloatArray(rawOutput.remaining())
                    rawOutput.get(array)
                    array
                }
                else -> throw IllegalStateException("Unexpected output tensor format: ${rawOutput?.javaClass?.name}")
            }

            return normalize(embedding)
        }
    }

    /**
     * Executes the text encoder on tokenized input IDs (1, 77).
     * Automatically normalizes the resulting text embedding vector to unit length (L2 norm).
     */
    fun encodeText(tokenIds: LongArray): FloatArray {
        val session = textSession ?: throw IllegalStateException("Text session is not initialized")
        val inputName = session.inputNames.iterator().next()

        // FIX: Downcast 64-bit Longs to 32-bit Ints to match the ONNX model expectations
        val intArray = IntArray(tokenIds.size) { i -> tokenIds[i].toInt() }
        val intBuffer = IntBuffer.wrap(intArray)

        // The shape array itself must still be Longs for the ONNX Runtime API
        val shape = longArrayOf(1, tokenIds.size.toLong())

        val inputTensor = OnnxTensor.createTensor(ortEnvironment, intBuffer, shape)

        inputTensor.use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                val rawOutput = results[0].value

                val embedding = when (rawOutput) {
                    is Array<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        rawOutput[0] as FloatArray
                    }
                    is FloatBuffer -> {
                        val array = FloatArray(rawOutput.remaining())
                        rawOutput.get(array)
                        array
                    }
                    else -> throw IllegalStateException("Unexpected output tensor format: ${rawOutput?.javaClass?.name}")
                }

                return normalize(embedding)
            }
        }
    }

    /**
     * Computes cosine similarity between two normalized 512-dim embedding vectors via dot product.
     */
    fun calculateCosineSimilarity(vectorA: FloatArray, vectorB: FloatArray): Float {
        require(vectorA.size == vectorB.size) { "Vectors must be of equal size" }
        var dotProduct = 0f
        for (i in vectorA.indices) {
            dotProduct += vectorA[i] * vectorB[i]
        }
        return dotProduct
    }

    /**
     * L2-normalizes a float array to unit length ($||v|| = 1$).
     */
    private fun normalize(vector: FloatArray): FloatArray {
        var sumSquares = 0.0
        for (value in vector) {
            sumSquares += (value * value).toDouble()
        }
        val norm = sqrt(sumSquares).toFloat().coerceAtLeast(1e-12f)
        val normalized = FloatArray(vector.size)
        for (i in vector.indices) {
            normalized[i] = vector[i] / norm
        }
        return normalized
    }

    private fun copyAssetToInternalStorage(filename: String): String {
        val file = File(context.filesDir, filename)
        if (!file.exists() || file.length() == 0L) {
            context.assets.open(filename).use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
        }
        return file.absolutePath
    }

    fun close() {
        textSession?.close()
        visionSession?.close()
        ortEnvironment.close()
    }
}