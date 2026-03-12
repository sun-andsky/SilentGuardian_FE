package com.example.application.ui.settings

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.application.data.AppDatabase
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val prefs = application.getSharedPreferences(
        "silentguardian_prefs", Context.MODE_PRIVATE
    )

    // Clear everything — contacts + alert history + preferences
    fun clearAllData(onComplete: () -> Unit) = viewModelScope.launch {
        // Clear Room database tables
        db.contactDao().let { dao ->
            dao.getAllContactsSync().forEach { dao.deleteContact(it) }
        }
        db.alertHistoryDao().clearAll()

        // Clear SharedPreferences
        prefs.edit().clear().apply()

        onComplete()
    }

    // Save sensitivity setting
    fun saveSensitivity(value: Int) {
        prefs.edit().putInt("sensitivity", value).apply()
    }

    // Get saved sensitivity
    fun getSensitivity(): Int {
        return prefs.getInt("sensitivity", 75)
    }

    // Save monitoring enabled state
    fun saveMonitoringEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("monitoring_enabled", enabled).apply()
    }

    // Get monitoring enabled state
    fun getMonitoringEnabled(): Boolean {
        return prefs.getBoolean("monitoring_enabled", true)
    }
}