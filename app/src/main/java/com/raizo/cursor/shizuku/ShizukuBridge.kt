package com.raizo.cursor.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/** Optional. The cursor works without Shizuku. Add your own ADB / popup logic from here. */
object ShizukuBridge {

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isGranted(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) Shizuku.requestPermission(1001)
        }
    }
}
