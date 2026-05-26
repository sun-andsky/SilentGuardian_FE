package com.example.application.utils

import android.util.Log

object TestLogger {
    const val TAG_AUDIO    = "SG_AUDIO"
    const val TAG_MOTION   = "SG_MOTION"
    const val TAG_FUSION   = "SG_FUSION"
    const val TAG_SERVICE  = "SG_SERVICE"
    const val TAG_ALERT    = "SG_ALERT"

    fun audio(msg: String)   = Log.d(TAG_AUDIO,   "🎙️ $msg")
    fun motion(msg: String)  = Log.d(TAG_MOTION,  "📳 $msg")
    fun fusion(msg: String)  = Log.d(TAG_FUSION,  "⚡ $msg")
    fun service(msg: String) = Log.d(TAG_SERVICE, "🛡️ $msg")
    fun alert(msg: String)   = Log.d(TAG_ALERT,   "🚨 $msg")
}