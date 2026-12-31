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
import com.local.studyplayer.ui.vocab.EbbinghausReviewScreen
import com.local.studyplayer.ui.vocab.VocabStandaloneScreen
import com.local.studyplayer.ui.vocab.VocabViewModel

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

private enum class AppRoute {
    LIBRARY,
    PLAYER,
    VOCAB_STANDALONE,
    EBBINGHAUS_REVIEW
}

@Composable
private fun StudyPlayerRoot(
    libraryViewModel: LibraryViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
    vocabViewModel: VocabViewModel = viewModel()
) {
    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.LIBRARY) }
    var reviewReturnRoute by rememberSaveable { mutableStateOf(AppRoute.LIBRARY) }

    Crossfade(targetState = currentRoute, label = "screen_transition") { route ->
        when (route) {
            AppRoute.LIBRARY -> {
                LibraryScreen(
                    viewModel = libraryViewModel,
                    vocabViewModel = vocabViewModel,
                    onVideoClick = { video, playlist ->
                        playerViewModel.openVideo(video, playlist)
                        currentRoute = AppRoute.PLAYER
                    },
                    onStartVocabReview = {
                        reviewReturnRoute = AppRoute.LIBRARY
                        currentRoute = AppRoute.EBBINGHAUS_REVIEW
                    }
                )
            }

            AppRoute.PLAYER -> {
                PlayerScreen(
                    viewModel = playerViewModel,
                    onBack = {
                        currentRoute = AppRoute.LIBRARY
                        libraryViewModel.refreshFavorites()
                    },
                    onOpenVocabBook = {
                        playerViewModel.pauseForSubtitleEdit()
                        vocabViewModel.refreshClock()
                        currentRoute = AppRoute.VOCAB_STANDALONE
                    }
                )
            }

            AppRoute.VOCAB_STANDALONE -> {
                VocabStandaloneScreen(
                    viewModel = vocabViewModel,
                    onBack = { currentRoute = AppRoute.PLAYER },
                    onStartReview = {
                        reviewReturnRoute = AppRoute.VOCAB_STANDALONE
                        currentRoute = AppRoute.EBBINGHAUS_REVIEW
                    }
                )
            }

            AppRoute.EBBINGHAUS_REVIEW -> {
                EbbinghausReviewScreen(
                    viewModel = vocabViewModel,
                    onExit = { currentRoute = reviewReturnRoute }
                )
            }
        }
    }
}
