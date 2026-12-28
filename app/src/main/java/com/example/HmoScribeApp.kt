package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.SecurePreferences
import com.example.data.repository.HmoRepository
import com.example.engine.GeminiHandwritingEngine
import com.example.engine.ReminderHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Application) {
    val database: AppDatabase = AppDatabase.getInstance(context)
    val preferences: SecurePreferences = SecurePreferences(context)
    val repository: HmoRepository = HmoRepository(database)
    val handwritingEngine: GeminiHandwritingEngine = GeminiHandwritingEngine()
}

class HmoScribeApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderHelper.ensureChannel(this)

        appScope.launch {
            container.repository.ensureSeeded()
            val settings = container.preferences.settingsFlow.value
            if (settings.remindersEnabled) {
                ReminderHelper.scheduleDailyReminders(
                    this@HmoScribeApp,
                    settings.reminderHour,
                    settings.reminderMinute
                )
            }
        }
    }
}
