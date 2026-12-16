package com.example.cricketscore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class ScoreService : Service() {

    private var executor: ScheduledExecutorService? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Live score", NotificationManager.IMPORTANCE_DEFAULT)
            ch.setSound(null, null)
            ch.enableVibration(false)
            nm.createNotificationChannel(ch)
        }
        val first = build("Cricket Score", "Loading...", "--", "")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, first)
        }

        executor?.shutdownNow()
        executor = Executors.newSingleThreadScheduledExecutor().also {
            it.scheduleWithFixedDelay({ poll(nm) }, 0, 30, TimeUnit.SECONDS)
        }
        return START_STICKY
    }

    private fun poll(nm: NotificationManager) {
        val prefs = getSharedPreferences("cs", Context.MODE_PRIVATE)
        val token = prefs.getString("token", "") ?: ""
        val fixtureId = prefs.getInt("fixture", 0)
        try {
            val live = Api.fetchLive(token)
            val m = live.firstOrNull { it.id == fixtureId } ?: live.firstOrNull()
            if (m == null) {
                nm.notify(ID, build("Cricket Score", "No live match right now", "--", ""))
            } else {
                val runs = m.innings.lastOrNull()?.score?.toString() ?: ""
                nm.notify(ID, build(m.title, m.summary, m.shortScore, runs))
            }
        } catch (e: Exception) {
            nm.notify(ID, build("Cricket Score", "Update failed: ${e.message?.take(80)}", "ERR", ""))
        }
    }

    private fun build(title: String, text: String, chip: String, iconText: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(Icon.createWithBitmap(textIcon(iconText)))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(open)
        if (Build.VERSION.SDK_INT >= 36) {
            b.setShortCriticalText(chip)
                                    b.addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
        }
        return b.build()
    }

    private fun textIcon(text: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val t = if (text.isBlank()) "CR" else text
        p.textSize = if (t.length >= 3) 52f else 70f
        val y = size / 2f - (p.descent() + p.ascent()) / 2f
        c.drawText(t, size / 2f, y, p)
        return bmp
    }

    override fun onDestroy() {
        executor?.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "live_score"
        const val ID = 1
    }
}
