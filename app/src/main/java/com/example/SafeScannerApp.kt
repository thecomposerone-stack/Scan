package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.ScanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val database: AppDatabase = AppDatabase.getInstance(application)
    val scanRepository: ScanRepository = ScanRepository(database.scanDao())
}

class SafeScannerApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.scanRepository.ensureChecklistSeeded()
        }
    }
}
