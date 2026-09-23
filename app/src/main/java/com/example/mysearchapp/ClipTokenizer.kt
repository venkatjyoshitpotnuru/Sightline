package com.example.mysearchapp

import android.content.Context
import android.util.Log
import org.json.JSONObject

class ClipTokenizer(private val context: Context) {

    private val vocab = mutableMapOf<String, Int>()

    // CLIP specific token constraints
    private val sotToken = 49406
    private val eotToken = 49407
    private val contextLength = 77

    init {
        loadVocab()
    }

    /**
     * Loads the vocab.json file from the assets folder into a Map for fast lookups.
     */
    private fun loadVocab() {
        try {
            val jsonString = context.assets.open("vocab.json").bufferedReader().use { it.readText() }
            val jsonObject = JSONObject(jsonString)

            val keys = jsonObject.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                vocab[key] = jsonObject.getInt(key)
            }
            Log.d("ClipTokenizer", "Loaded vocab with ${vocab.size} tokens.")
        } catch (e: Exception) {
            Log.e("ClipTokenizer", "Failed to load vocab.json", e)
        }
    }

    /**
     * Converts a text string into an array of exactly 77 Longs (Token IDs).
     * This uses a simplified whitespace-based lookup mapping directly to CLIP's vocab.
     */
    fun tokenize(text: String): LongArray {
        val tokens = mutableListOf<Int>()

        // 1. Always start with the Start-Of-Text token
        tokens.add(sotToken)

        // 2. Clean and split the user's search query
        val words = text.lowercase().trim().split("\\s+".toRegex())

        for (word in words) {
            if (word.isBlank()) continue

            // In the CLIP vocabulary, full words usually end with a special '</w>' marker
            val wordWithSuffix = "$word</w>"

            val tokenId = vocab[wordWithSuffix] ?: vocab[word]

            if (tokenId != null) {
                tokens.add(tokenId)
            } else {
                // For unknown words, we can break them down to characters as a fallback,
                // but for simplicity, we skip strictly unknown strings in this basic implementation.
                Log.d("ClipTokenizer", "Unknown token: $word")
            }
        }

        // 3. Always cap the actual words with the End-Of-Text token
        tokens.add(eotToken)

        // 4. Pad with zeros (or truncate) to enforce exactly 77 tokens
        val paddedTokens = LongArray(contextLength) { 0L }
        for (i in 0 until minOf(tokens.size, contextLength)) {
            paddedTokens[i] = tokens[i].toLong()
        }

        // Ensure the absolute last token is EOT if the user typed an extremely long query
        if (tokens.size > contextLength) {
            paddedTokens[contextLength - 1] = eotToken.toLong()
        }

        return paddedTokens
    }
}