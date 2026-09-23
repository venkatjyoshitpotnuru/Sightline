package com.example.mysearchapp

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class SearchResult(
    val imagePath: String,
    val score: Float = 0f
)

class SearchViewModel(
    private val tokenizer: ClipTokenizer,
    private val onnxEngine: OnnxEngine,
    private val database: AppDatabase
) : ViewModel() {

    private val _searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val searchResults: StateFlow<List<SearchResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    fun searchImages(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _searchError.value = null
            return
        }

        viewModelScope.launch {
            _isSearching.value = true
            _searchError.value = null

            val results: List<SearchResult> = withContext(Dispatchers.IO) {
                try {
                    val dbCount = database.imageDao().getCount()
                    if (dbCount == 0) {
                        _searchError.value = "Database is empty! The indexer did not save any photos."
                        return@withContext emptyList()
                    }

                    val tokens = tokenizer.tokenize(query)
                    val textEmbedding = onnxEngine.encodeText(tokens)
                    val allImages = database.imageDao().getAll()

                    allImages.map { entity ->
                        val imageEmbedding = byteArrayToFloatArray(entity.embeddingBytes)
                        val similarity = cosineSimilarity(textEmbedding, imageEmbedding)
                        SearchResult(entity.imagePath, similarity)
                    }.sortedByDescending { it.score }.take(50)

                } catch (e: Exception) {
                    Log.e("AuraSearch", "Engine Crash", e)
                    _searchError.value = "Crash: ${e.message ?: e.javaClass.simpleName}"
                    emptyList()
                }
            }

            _searchResults.value = results
            delay(150) // Ensures the UI loading indicator has time to flash
            _isSearching.value = false
        }
    }

    private fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in v1.indices) {
            dot += v1[i] * v2[i]
            normA += v1[i] * v1[i]
            normB += v2[i] * v2[i]
        }
        val denominator = sqrt(normA) * sqrt(normB)
        return if (denominator > 0f) (dot / denominator).coerceIn(0f, 1f) else 0f
    }

    private fun byteArrayToFloatArray(byteArray: ByteArray): FloatArray {
        val buffer = ByteBuffer.wrap(byteArray).order(ByteOrder.nativeOrder())
        val floatArray = FloatArray(byteArray.size / 4)
        buffer.asFloatBuffer().get(floatArray)
        return floatArray
    }
}