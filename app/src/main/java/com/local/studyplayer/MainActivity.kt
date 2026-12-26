package com.local.studyplayer

import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.local.studyplayer.ui.library.LibraryScreen
import com.local.studyplayer.ui.library.LibraryViewModel
import com.local.studyplayer.ui.player.PlayerScreen
import com.local.studyplayer.ui.player.PlayerViewModel
import com.local.studyplayer.ui.theme.LocalStudyPlayerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            LocalStudyPlayerTheme {
                StudyPlayerRoot()
            }
        }
    }
}

@Composable
private fun StudyPlayerRoot(
    libraryViewModel: LibraryViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel()
) {
    var inPlayer by rememberSaveable { mutableStateOf(false) }

    Crossfade(targetState = inPlayer, label = "screen_transition") { showingPlayer ->
        if (showingPlayer) {
            PlayerScreen(
                viewModel = playerViewModel,
                onBack = {
                    inPlayer = false
                    libraryViewModel.refreshFavorites()
                }
            )
        } else {
            LibraryScreen(
                viewModel = libraryViewModel,
                onVideoClick = { video, playlist ->
                    playerViewModel.openVideo(video, playlist)
                    inPlayer = true
                }
            )
        }
    }
}
