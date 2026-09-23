package com.example.mysearchapp

import kotlin.math.sqrt

object PromptEnsembler {
    private val templates = listOf(
        "a photo of a {}.",
        "a blurry photo of a {}.",
        "a black and white photo of a {}.",
        "a low contrast photo of a {}.",
        "a high contrast photo of a {}.",
        "a bad photo of a {}.",
        "a good photo of a {}.",
        "a photo of the {}."
    )

    fun expandQuery(query: String): List<String> {
        val sanitizedQuery = query.trim().lowercase()
        return templates.map { template ->
            template.replace("{}", sanitizedQuery)
        }
    }

    fun aggregateEnsembledEmbeddings(embeddings: List<FloatArray>): FloatArray {
        if (embeddings.isEmpty()) return FloatArray(512)

        val dimension = embeddings[0].size
        val averaged = FloatArray(dimension)

        for (embedding in embeddings) {
            for (i in 0 until dimension) {
                averaged[i] += embedding[i]
            }
        }

        val count = embeddings.size.toFloat()
        for (i in 0 until dimension) {
            averaged[i] /= count
        }

        return l2Normalize(averaged)
    }

    private fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) {
            sumSq += (v * v).toDouble()
        }
        val norm = sqrt(sumSq).toFloat()
        return if (norm == 0f) vector else vector.map { it / norm }.toFloatArray()
    }
}