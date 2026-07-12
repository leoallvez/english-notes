package com.example.data

import com.example.api.GeminiClient
import com.squareup.moshi.Types

fun NoteEntity.getGrammarSuggestions(): List<GrammarSuggestion> {
    if (grammarSuggestionsJson.isNullOrBlank()) return emptyList()
    return try {
        val type = Types.newParameterizedType(List::class.java, GrammarSuggestion::class.java)
        val adapter = GeminiClient.moshi.adapter<List<GrammarSuggestion>>(type)
        adapter.fromJson(grammarSuggestionsJson) ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}

fun NoteEntity.getVocabularySuggestions(): List<VocabularySuggestion> {
    if (vocabularySuggestionsJson.isNullOrBlank()) return emptyList()
    return try {
        val type = Types.newParameterizedType(List::class.java, VocabularySuggestion::class.java)
        val adapter = GeminiClient.moshi.adapter<List<VocabularySuggestion>>(type)
        adapter.fromJson(vocabularySuggestionsJson) ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}
