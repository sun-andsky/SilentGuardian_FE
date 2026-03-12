package com.example.application.data

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AlertHistoryDao {

    @Query("SELECT * FROM alert_history ORDER BY timestamp DESC")
    fun getAllAlerts(): LiveData<List<AlertHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertHistory)

    @Query("DELETE FROM alert_history")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM alert_history")
    suspend fun getAlertCount(): Int
}