package com.example.application.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.viewModelScope
import com.example.application.data.AlertHistory
import com.example.application.data.AlertHistoryRepository
import com.example.application.data.AppDatabase
import kotlinx.coroutines.launch

class AlertHistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: AlertHistoryRepository
    val allAlerts: LiveData<List<AlertHistory>>

    init {
        val dao = AppDatabase.getDatabase(application).alertHistoryDao()
        repository = AlertHistoryRepository(dao)
        allAlerts = repository.allAlerts
    }

    fun insertAlert(alert: AlertHistory) = viewModelScope.launch {
        repository.insert(alert)
    }

    fun clearAll() = viewModelScope.launch {
        repository.clearAll()
    }
}