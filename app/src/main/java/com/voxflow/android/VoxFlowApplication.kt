package com.voxflow.android

import android.app.Application
import com.voxflow.android.data.HistoryRepository
import com.voxflow.android.data.SettingsRepository
import com.voxflow.android.models.ModelDownloadManager
import com.voxflow.android.pipeline.VoicePipelineController

class VoxFlowApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var downloadManager: ModelDownloadManager
        private set

    lateinit var pipelineController: VoicePipelineController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        historyRepository = HistoryRepository(this)
        downloadManager = ModelDownloadManager(this)
        pipelineController = VoicePipelineController(
            context = this,
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            downloadManager = downloadManager
        )
    }
}
