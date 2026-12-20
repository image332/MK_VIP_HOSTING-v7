package com.mk.vip.hosting
import android.app.*
import android.content.Intent
import android.os.*

class HostService : Service() {
 private var wl: PowerManager.WakeLock? = null
 override fun onBind(i: Intent?): IBinder? = null
 override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
  val ch = "mk"
  if (Build.VERSION.SDK_INT >= 26) (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(ch, "Hosting engine", NotificationManager.IMPORTANCE_LOW))
  val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, ch) else Notification.Builder(this)
  startForeground(1, b.setContentTitle("MK VIP HOSTING").setContentText("Hosting engine is running").setSmallIcon(android.R.drawable.stat_notify_sync).build())
  if (wl == null) { wl = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mk:engine"); wl?.acquire() }
  Engine.run(applicationContext)
  return START_STICKY
 }
}
