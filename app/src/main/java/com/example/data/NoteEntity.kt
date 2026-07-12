package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@Entity(tableName = "english_notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val originalText: String,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val isCorrected: Boolean = false,
    val isCorrecting: Boolean = false,
    val correctionError: String? = null,
    val correctedText: String? = null,
    val grammarSuggestionsJson: String? = null, // JSON list of GrammarSuggestion
    val vocabularySuggestionsJson: String? = null, // JSON list of VocabularySuggestion
    val overallScore: Int? = null,
    val cefrLevel: String? = null,
    val encouragement: String? = null
)

@JsonClass(generateAdapter = true)
data class GrammarSuggestion(
    val original: String,
    val corrected: String,
    val explanation: String
)

@JsonClass(generateAdapter = true)
data class VocabularySuggestion(
    val original: String,
    val suggested: String,
    val explanation: String
)

@JsonClass(generateAdapter = true)
data class CorrectionResponse(
    val correctedText: String,
    val grammarSuggestions: List<GrammarSuggestion>,
    val vocabularySuggestions: List<VocabularySuggestion>,
    val overallScore: Int,
    val cefrLevel: String,
    val encouragement: String
)
