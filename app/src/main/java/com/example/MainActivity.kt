package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.NoteDetailScreen
import com.example.ui.NoteEditScreen
import com.example.ui.NoteListScreen
import com.example.ui.NoteViewModel
import com.example.ui.theme.MyApplicationTheme

sealed class Screen {
    object List : Screen()
    data class Detail(val noteId: Long) : Screen()
    object Create : Screen()
    data class Edit(val noteId: Long) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainAppNav()
            }
        }
    }
}

@Composable
fun MainAppNav() {
    val viewModel: NoteViewModel = viewModel()
    
    // Simple state-stack back navigation
    val screenStack = remember { mutableStateListOf<Screen>(Screen.List) }
    val currentScreen = screenStack.lastOrNull() ?: Screen.List

    fun navigateTo(screen: Screen) {
        screenStack.add(screen)
    }

    fun navigateBack() {
        if (screenStack.size > 1) {
            screenStack.removeAt(screenStack.lastIndex)
        }
    }

    AnimatedContent(
        targetState = currentScreen,
        label = "screen_transition",
        modifier = Modifier.fillMaxSize()
    ) { screen ->
        when (screen) {
            is Screen.List -> {
                NoteListScreen(
                    viewModel = viewModel,
                    onNoteClick = { noteId -> navigateTo(Screen.Detail(noteId)) },
                    onCreateClick = { navigateTo(Screen.Create) },
                    modifier = Modifier.fillMaxSize()
                )
            }
            is Screen.Detail -> {
                NoteDetailScreen(
                    noteId = screen.noteId,
                    viewModel = viewModel,
                    onBackClick = { navigateBack() },
                    onEditClick = { navigateTo(Screen.Edit(screen.noteId)) },
                    modifier = Modifier.fillMaxSize()
                )
            }
            is Screen.Create -> {
                NoteEditScreen(
                    noteId = null,
                    viewModel = viewModel,
                    onBackClick = { navigateBack() },
                    onSaveSuccess = { newNoteId ->
                        // Remove "Create" from the stack so back goes to List
                        if (screenStack.size > 1) {
                            screenStack.removeAt(screenStack.lastIndex)
                        }
                        navigateTo(Screen.Detail(newNoteId))
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            is Screen.Edit -> {
                NoteEditScreen(
                    noteId = screen.noteId,
                    viewModel = viewModel,
                    onBackClick = { navigateBack() },
                    onSaveSuccess = { noteId ->
                        // Remove "Edit" from the stack so back goes to Details
                        if (screenStack.size > 1) {
                            screenStack.removeAt(screenStack.lastIndex)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
