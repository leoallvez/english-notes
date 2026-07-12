package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.Content
import com.example.api.GeminiClient
import com.example.api.GeminiRequest
import com.example.api.GenerationConfig
import com.example.api.Part
import com.example.data.AppDatabase
import com.example.data.CorrectionResponse
import com.example.data.NoteEntity
import com.example.data.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: NoteRepository

    val allNotes: StateFlow<List<NoteEntity>>

    init {
        val database = AppDatabase.getDatabase(application)
        repository = NoteRepository(database.noteDao())
        allNotes = repository.allNotes.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    private val _isCorrectingAll = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val isCorrectingAll = _isCorrectingAll.asStateFlow()

    fun getNoteById(id: Long) = repository.getNoteById(id)

    fun saveNote(title: String, originalText: String, onComplete: (Long) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val note = NoteEntity(
                title = title.ifBlank { "Daily Entry" },
                originalText = originalText
            )
            val newId = repository.insertNote(note)
            withContext(Dispatchers.Main) {
                onComplete(newId)
            }
        }
    }

    fun updateNote(id: Long, title: String, originalText: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.getNoteByIdSync(id)
            if (existing != null) {
                // If text changed, we reset correction state so it can be corrected again
                val textChanged = existing.originalText != originalText
                val updated = existing.copy(
                    title = title.ifBlank { "Daily Entry" },
                    originalText = originalText,
                    isCorrected = if (textChanged) false else existing.isCorrected,
                    correctedText = if (textChanged) null else existing.correctedText,
                    grammarSuggestionsJson = if (textChanged) null else existing.grammarSuggestionsJson,
                    vocabularySuggestionsJson = if (textChanged) null else existing.vocabularySuggestionsJson,
                    overallScore = if (textChanged) null else existing.overallScore,
                    cefrLevel = if (textChanged) null else existing.cefrLevel,
                    encouragement = if (textChanged) null else existing.encouragement,
                    correctionError = if (textChanged) null else existing.correctionError
                )
                repository.updateNote(updated)
            }
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteNoteById(id)
        }
    }

    fun correctNote(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val note = repository.getNoteByIdSync(id) ?: return@launch

            // Set loading state in DB and state flow
            repository.updateNote(note.copy(isCorrecting = true, correctionError = null))
            _isCorrectingAll.value = _isCorrectingAll.value + (id to true)

            try {
                val apiKey = GeminiClient.getApiKey()
                if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
                    throw IllegalStateException("API Key do Gemini não configurada. Por favor, adicione sua chave de API nos Segredos do AI Studio.")
                }

                val systemPrompt = """
                    You are an expert English teacher and language coach helping a Portuguese speaker practice their daily English writing.
                    Analyze their journal entry. Correct grammar, spelling, punctuation, and phrasing.
                    You must respond with a single, valid JSON object matching this schema:
                    {
                      "correctedText": "Full corrected English text of the journal entry.",
                      "grammarSuggestions": [
                        {
                          "original": "The incorrect fragment/phrase in English from the input text",
                          "corrected": "The corrected fragment/phrase in English",
                          "explanation": "Explanation in Portuguese of why it was wrong and how the correction helps."
                        }
                      ],
                      "vocabularySuggestions": [
                        {
                          "original": "Word or phrase in the original text that is grammatically correct but could be more natural, rich, or appropriate.",
                          "suggested": "A better, more natural or advanced alternative word/phrase in English.",
                          "explanation": "Explanation in Portuguese of why this suggestion sounds more natural or standard in daily/professional English."
                        }
                      ],
                      "overallScore": 85,
                      "cefrLevel": "A2",
                      "encouragement": "A warm, supportive, and encouraging sentence in Portuguese specifically tailored to their entry to keep them motivated to practice."
                    }
                    Return ONLY the JSON object. Do not wrap it in any text, and use Portuguese for explanations and encouragement.
                """.trimIndent()

                val userText = "Please review this English text:\n\n${note.originalText}"
                val combinedPrompt = """
                    $systemPrompt
                    
                    USER INPUT TO REVIEW:
                    $userText
                """.trimIndent()

                val request = GeminiRequest(
                    contents = listOf(Content(parts = listOf(Part(text = combinedPrompt)))),
                    generationConfig = GenerationConfig(
                        temperature = 0.3
                    )
                )

                val response = GeminiClient.service.generateContent(apiKey, request)
                val rawText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw IllegalStateException("O modelo não retornou conteúdo.")

                val cleanJsonText = cleanJson(rawText)
                Log.d("NoteViewModel", "Raw JSON text: $cleanJsonText")

                val adapter = GeminiClient.moshi.adapter(CorrectionResponse::class.java)
                val correction = adapter.fromJson(cleanJsonText)
                    ?: throw IllegalStateException("Não foi possível analisar a resposta do corretor de IA.")

                val grammarAdapter = GeminiClient.moshi.adapter(Any::class.java) // we will store suggestions as JSON string
                val grammarJson = GeminiClient.moshi.adapter(List::class.java).toJson(correction.grammarSuggestions)
                val vocabularyJson = GeminiClient.moshi.adapter(List::class.java).toJson(correction.vocabularySuggestions)

                repository.updateNote(note.copy(
                    isCorrecting = false,
                    isCorrected = true,
                    correctedText = correction.correctedText,
                    grammarSuggestionsJson = grammarJson,
                    vocabularySuggestionsJson = vocabularyJson,
                    overallScore = correction.overallScore,
                    cefrLevel = correction.cefrLevel,
                    encouragement = correction.encouragement,
                    correctionError = null
                ))
            } catch (e: Exception) {
                Log.e("NoteViewModel", "Erro ao corrigir nota", e)
                repository.updateNote(note.copy(
                    isCorrecting = false,
                    correctionError = e.localizedMessage ?: "Erro desconhecido ao chamar a IA."
                ))
            } finally {
                _isCorrectingAll.value = _isCorrectingAll.value - id
            }
        }
    }

    private fun cleanJson(raw: String): String {
        return raw.trim()
            .removePrefix("```json")
            .removeSuffix("```")
            .trim()
    }
}
