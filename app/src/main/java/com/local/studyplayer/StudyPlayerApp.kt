package com.local.studyplayer

import android.app.Application
import com.local.studyplayer.data.media.ThumbnailLoader
import com.local.studyplayer.data.storage.PreferencesStore
import com.local.studyplayer.data.storage.VideoRepository
import com.local.studyplayer.data.vocab.VocabRepository

class StudyPlayerApp : Application() {

    lateinit var preferencesStore: PreferencesStore
        private set

    lateinit var videoRepository: VideoRepository
        private set

    lateinit var thumbnailLoader: ThumbnailLoader
        private set

    lateinit var vocabRepository: VocabRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesStore = PreferencesStore(this)
        videoRepository = VideoRepository(this)
        thumbnailLoader = ThumbnailLoader(this)
        vocabRepository = VocabRepository(this)
    }
}
