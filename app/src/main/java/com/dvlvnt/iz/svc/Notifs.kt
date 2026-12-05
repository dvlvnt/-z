package com.dvlvnt.iz.svc

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dvlvnt.iz.MainActivity
import com.dvlvnt.iz.R

object Notifs {
    const val FG = 1
    const val SOS = 2
    const val POKE = 3
    const val INFO = 4
    const val ZONE = 5
    const val BAT = 6
    private const val PINK = 0xFFFF6FA3.toInt()

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("live", "Paylaşım durumu", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel("alert", "Haberler", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Dürtmeler, yerler, pil"
        })
        nm.createNotificationChannel(NotificationChannel("sos", "Yardım çağrısı", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Diğer telefon yardım istediğinde"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 900)
            setBypassDnd(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        })
    }

    fun open(c: Context, req: Int = 0): PendingIntent = PendingIntent.getActivity(
        c, req, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun svc(c: Context, action: String, req: Int): PendingIntent = PendingIntent.getService(
        c, req, Intent(c, ShareService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun sharing(c: Context, title: String, text: String, paused: Boolean): Notification =
        NotificationCompat.Builder(c, "live")
            .setSmallIcon(R.drawable.ic_stat).setColor(PINK)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open(c))
            .apply {
                if (paused) addAction(0, "Devam et", svc(c, ShareService.RESUME, 11))
                else addAction(0, "1 saat mola", svc(c, ShareService.PAUSE1H, 10))
            }
            .build()

    fun watching(c: Context, text: String): Notification =
        NotificationCompat.Builder(c, "live")
            .setSmallIcon(R.drawable.ic_stat).setColor(PINK)
            .setContentTitle("İz").setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open(c))
            .build()

    private fun can(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun alert(c: Context, id: Int, title: String, text: String) {
        if (!can(c)) return
        val n = NotificationCompat.Builder(c, "alert")
            .setSmallIcon(R.drawable.ic_stat).setColor(PINK)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(open(c, id))
            .build()
        c.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun poke(c: Context, from: String) {
        if (!can(c)) return
        val n = NotificationCompat.Builder(c, "alert")
            .setSmallIcon(R.drawable.ic_stat).setColor(PINK)
            .setContentTitle("$from seni dürttü")
            .setContentText("Her şey yolunda mı?")
            .setAutoCancel(true).setContentIntent(open(c, POKE))
            .addAction(0, "İyiyim", svc(c, ShareService.FINE, 12))
            .build()
        c.getSystemService(NotificationManager::class.java).notify(POKE, n)
    }

    fun sos(c: Context, name: String) {
        if (!can(c)) return
        val n = NotificationCompat.Builder(c, "sos")
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF5A5F.toInt())
            .setContentTitle("$name yardım istiyor!")
            .setContentText("Konumunu görmek için dokun")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true).setContentIntent(open(c, SOS))
            .build()
        c.getSystemService(NotificationManager::class.java).notify(SOS, n)
    }

    fun cancel(c: Context, id: Int) = c.getSystemService(NotificationManager::class.java).cancel(id)
}

/** Yardım çağrısında yönetici telefonda alarm sesi çalar (en fazla 30 sn). */
object Ringer {
    private var r: Ringtone? = null
    private val h = Handler(Looper.getMainLooper())

    fun start(c: Context) {
        h.post {
            stopNow()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            r = RingtoneManager.getRingtone(c.applicationContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
            h.postDelayed({ stopNow() }, 30_000)
        }
    }

    fun stop() = h.post { stopNow() }

    private fun stopNow() {
        h.removeCallbacksAndMessages(null)
        runCatching { r?.stop() }
        r = null
    }
}
