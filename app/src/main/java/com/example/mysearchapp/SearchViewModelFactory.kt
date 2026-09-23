package com.example.mysearchapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class SearchViewModelFactory(
    private val tokenizer: ClipTokenizer,
    private val onnxEngine: OnnxEngine,
    private val database: AppDatabase
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SearchViewModel::class.java)) {
            return SearchViewModel(tokenizer, onnxEngine, database) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}