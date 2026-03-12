package com.example.application.data

import androidx.lifecycle.LiveData

class AlertHistoryRepository(private val dao: AlertHistoryDao) {

    val allAlerts: LiveData<List<AlertHistory>> = dao.getAllAlerts()

    suspend fun insert(alert: AlertHistory) {
        dao.insertAlert(alert)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun getCount(): Int {
        return dao.getAlertCount()
    }
}