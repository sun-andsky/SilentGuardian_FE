package com.example.application.ui.history

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.application.R
import com.example.application.data.AlertHistory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlertHistoryAdapter :
    ListAdapter<AlertHistory, AlertHistoryAdapter.AlertViewHolder>(DiffCallback()) {

    inner class AlertViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvDetectionType: TextView = itemView.findViewById(R.id.tvDetectionType)
        val tvTimestamp: TextView = itemView.findViewById(R.id.tvTimestamp)
        val tvAudioConfidence: TextView = itemView.findViewById(R.id.tvAudioConfidence)
        val tvMotionConfidence: TextView = itemView.findViewById(R.id.tvMotionConfidence)
        val progressAudio: ProgressBar = itemView.findViewById(R.id.progressAudio)
        val progressMotion: ProgressBar = itemView.findViewById(R.id.progressMotion)
        val rowGps: LinearLayout = itemView.findViewById(R.id.rowGps)
        val tvGpsLocation: TextView = itemView.findViewById(R.id.tvGpsLocation)
        val rowSms: LinearLayout = itemView.findViewById(R.id.rowSms)
        val cvCancelledBadge: CardView = itemView.findViewById(R.id.cvCancelledBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AlertViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_alert_history, parent, false)
        return AlertViewHolder(view)
    }

    override fun onBindViewHolder(holder: AlertViewHolder, position: Int) {
        val alert = getItem(position)

        // Detection type
        holder.tvDetectionType.text = when (alert.detectionType) {
            "AUDIO" -> "AUDIO DETECTED"
            "MOTION" -> "MOTION DETECTED"
            "BOTH" -> "AUDIO + MOTION"
            else -> alert.detectionType
        }

        // Timestamp
        val sdf = SimpleDateFormat("dd MMM yyyy  hh:mm a", Locale.getDefault())
        holder.tvTimestamp.text = sdf.format(Date(alert.timestamp))

        // Confidence scores
        val audioPct = (alert.audioConfidence * 100).toInt()
        val motionPct = (alert.motionConfidence * 100).toInt()
        holder.tvAudioConfidence.text = "$audioPct%"
        holder.tvMotionConfidence.text = "$motionPct%"
        holder.progressAudio.progress = audioPct
        holder.progressMotion.progress = motionPct

        // GPS
        if (alert.gpsLocation.isNotEmpty()) {
            holder.rowGps.visibility = View.VISIBLE
            holder.tvGpsLocation.text = alert.gpsLocation
        } else {
            holder.rowGps.visibility = View.GONE
        }

        // SMS sent
        holder.rowSms.visibility = if (alert.smsSent) View.VISIBLE else View.GONE

        // Cancelled
        holder.cvCancelledBadge.visibility =
            if (alert.wasCancelled) View.VISIBLE else View.GONE
    }

    class DiffCallback : DiffUtil.ItemCallback<AlertHistory>() {
        override fun areItemsTheSame(oldItem: AlertHistory, newItem: AlertHistory) =
            oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: AlertHistory, newItem: AlertHistory) =
            oldItem == newItem
    }
}