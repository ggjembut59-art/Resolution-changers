package com.resolution.changer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

class RevertService : Service() {
    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var task: Runnable? = null
    private var armed = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        startForeground(2, notif())
        when (i?.action) {
            "ARM" -> {
                val min = i.getIntExtra("min", 30)
                task?.let { ui.removeCallbacks(it) }
                val r = Runnable { revertAndStop() }
                task = r
                armed = true
                ui.postDelayed(r, min * 60_000L)
            }
            else -> {
                task?.let { ui.removeCallbacks(it) }
                task = null
                armed = false
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (armed) revertAndStop() else stopSelf()
    }

    private fun revertAndStop() {
        armed = false
        io.execute {
            run("wm size reset; wm density reset")
            ui.post { stopSelf() }
        }
    }

    private fun run(cmd: String) {
        try {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            p.waitFor()
        } catch (e: Throwable) {
        }
    }

    private fun notif(): Notification {
        val ch = "revert"
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(NotificationChannel(ch, "Kembali otomatis", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, ch)
            .setContentTitle("Resolusi akan kembali otomatis")
            .setSmallIcon(android.R.drawable.ic_menu_revert)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        task?.let { ui.removeCallbacks(it) }
        super.onDestroy()
    }
}
