package com.example.clock

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/** days = bitmask, bit 0 = Monday ... bit 6 = Sunday. 0 means "ring once". */
data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String = "Alarm",
    val days: Int = 0,
    val enabled: Boolean = true,
    val skipBefore: Long = 0L,
    val challenge: Boolean = false
)

/** endAt > 0 means running. remainingMs < 0 means "full duration". */
data class TimerItem(
    val id: Int,
    val label: String,
    val totalSec: Int,
    val endAt: Long = 0L,
    val remainingMs: Long = -1L
) {
    fun left(now: Long): Long =
        if (endAt > 0L) maxOf(0L, endAt - now) else if (remainingMs < 0L) totalSec * 1000L else remainingMs
}

object AlarmStore {
    private const val PREFS = "clock_prefs"

    fun load(c: Context): List<AlarmItem> = try {
        val arr = JSONArray(c.getSharedPreferences(PREFS, 0).getString("alarms", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            AlarmItem(
                o.getInt("id"), o.getInt("h"), o.getInt("m"), o.optString("label", "Alarm"),
                o.optInt("days", 0), o.optBoolean("on", true), o.optLong("skip", 0L), o.optBoolean("chal", false)
            )
        }
    } catch (e: Exception) { emptyList() }

    fun save(c: Context, list: List<AlarmItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("h", it.hour).put("m", it.minute).put("label", it.label)
                    .put("days", it.days).put("on", it.enabled).put("skip", it.skipBefore).put("chal", it.challenge)
            )
        }
        c.getSharedPreferences(PREFS, 0).edit().putString("alarms", arr.toString()).apply()
    }

    fun nextId(c: Context): Int = (load(c).maxOfOrNull { it.id } ?: 0) + 1

    fun loadTimers(c: Context): List<TimerItem> = try {
        val arr = JSONArray(c.getSharedPreferences(PREFS, 0).getString("timers", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            TimerItem(o.getInt("id"), o.optString("label", "Timer"), o.getInt("total"), o.optLong("end", 0L), o.optLong("rem", -1L))
        }
    } catch (e: Exception) { emptyList() }

    fun saveTimers(c: Context, list: List<TimerItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("label", it.label).put("total", it.totalSec).put("end", it.endAt).put("rem", it.remainingMs))
        }
        c.getSharedPreferences(PREFS, 0).edit().putString("timers", arr.toString()).apply()
    }

    fun nextTimerId(c: Context): Int = (loadTimers(c).maxOfOrNull { it.id } ?: 0) + 1

    private val defaultZones = listOf("America/New_York", "Europe/London", "Asia/Dubai", "Asia/Tokyo", "Australia/Sydney")

    fun loadZones(c: Context): List<String> {
        val s = c.getSharedPreferences(PREFS, 0).getString("zones", null) ?: return defaultZones
        return s.split(",").filter { it.isNotBlank() }
    }

    fun saveZones(c: Context, zones: List<String>) {
        c.getSharedPreferences(PREFS, 0).edit().putString("zones", zones.joinToString(",")).apply()
    }
}

object AlarmScheduler {
    const val ACTION_FIRE = "com.example.clock.ALARM_FIRE"
    const val ACTION_DISMISS = "com.example.clock.ALARM_DISMISS"
    const val ACTION_SNOOZE = "com.example.clock.ALARM_SNOOZE"
    const val ACTION_TIMER = "com.example.clock.TIMER_FIRE"
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_SNOOZE = "is_snooze"
    const val EXTRA_NOTIF = "notif_id"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun nextTrigger(a: AlarmItem, from: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        val fromMs = from.toInstant().toEpochMilli()
        val base = if (a.skipBefore > fromMs) Instant.ofEpochMilli(a.skipBefore).atZone(from.zone) else from
        for (d in 0..7) {
            val date = base.toLocalDate().plusDays(d.toLong())
            val cand = date.atTime(a.hour, a.minute).atZone(base.zone)
            val dayOk = a.days == 0 || ((a.days and (1 shl (date.dayOfWeek.value - 1))) != 0)
            if (cand.isAfter(base) && dayOk) return cand
        }
        return base.plusDays(1)
    }

    private fun fireIntent(c: Context, id: Int, snooze: Boolean): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id).putExtra(EXTRA_SNOOZE, snooze)
        return PendingIntent.getBroadcast(c, if (snooze) id + 100000 else id, i, FLAGS)
    }

    private fun setAt(c: Context, id: Int, millis: Long, snooze: Boolean) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS)
        val fire = fireIntent(c, id, snooze)
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), fire)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, fire)
        }
    }

    fun canExact(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return try { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms() } catch (e: Exception) { false }
    }

    fun schedule(c: Context, a: AlarmItem) {
        if (!a.enabled) { cancel(c, a.id); return }
        setAt(c, a.id, nextTrigger(a).toInstant().toEpochMilli(), false)
    }

    fun cancel(c: Context, id: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(fireIntent(c, id, false))
        am.cancel(fireIntent(c, id, true))
    }

    fun snooze(c: Context, id: Int, minutes: Int = 10) {
        setAt(c, id, System.currentTimeMillis() + minutes * 60_000L, true)
    }

    private fun timerIntent(c: Context, id: Int): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).setAction(ACTION_TIMER).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(c, 500000 + id, i, FLAGS)
    }

    fun scheduleTimer(c: Context, t: TimerItem) {
        if (t.endAt <= 0L) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = timerIntent(c, t.id)
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi)
        }
    }

    fun cancelTimer(c: Context, id: Int) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(timerIntent(c, id))
    }

    fun rescheduleAll(c: Context) {
        AlarmStore.load(c).forEach { schedule(c, it) }
        val now = System.currentTimeMillis()
        val timers = AlarmStore.loadTimers(c)
        val fixed = timers.map { if (it.endAt in 1..now) it.copy(endAt = 0L, remainingMs = 0L) else it }
        AlarmStore.saveTimers(c, fixed)
        fixed.filter { it.endAt > now }.forEach { scheduleTimer(c, it); AlarmNotifier.showRunning(c, it) }
    }
}

object AlarmNotifier {
    private const val CHANNEL = "alarm_ring_v1"
    private const val CHANNEL_TIMER = "timer_running_v1"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannel(c: Context) {
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ch = NotificationChannel(CHANNEL, "Alarms and timers", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Alarm and timer ringing"
        ch.setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        ch.enableVibration(true)
        ch.vibrationPattern = longArrayOf(0, 700, 400, 700)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm(c).createNotificationChannel(ch)
    }

    private fun ensureTimerChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL_TIMER, "Running timers", NotificationManager.IMPORTANCE_LOW)
        ch.description = "Shows a countdown while a timer runs"
        nm(c).createNotificationChannel(ch)
    }

    fun ring(c: Context, a: AlarmItem) {
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c, a.id,
            Intent(c, RingActivity::class.java).putExtra(AlarmScheduler.EXTRA_ID, a.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            FLAGS
        )
        val dismiss = PendingIntent.getBroadcast(c, a.id + 200000, Intent(c, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_DISMISS).putExtra(AlarmScheduler.EXTRA_ID, a.id), FLAGS)
        val snooze = PendingIntent.getBroadcast(c, a.id + 300000, Intent(c, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_SNOOZE).putExtra(AlarmScheduler.EXTRA_ID, a.id), FLAGS)
        val time = LocalTime.of(a.hour, a.minute).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
        val b = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(a.label.ifBlank { "Alarm" })
            .setContentText(if (a.challenge) "$time  •  solve the maths to dismiss" else time)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(120_000)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .addAction(0, "Snooze 10 min", snooze)
        if (!a.challenge) b.addAction(0, "Dismiss", dismiss)
        val n = b.build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        try { nm(c).notify(a.id, n) } catch (_: SecurityException) { }
    }

    fun ringTimer(c: Context, t: TimerItem) {
        ensureChannel(c)
        val nid = 900000 + t.id
        val open = PendingIntent.getActivity(c, nid, Intent(c, MainActivity::class.java), FLAGS)
        val dismiss = PendingIntent.getBroadcast(
            c, nid,
            Intent(c, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_DISMISS).putExtra(AlarmScheduler.EXTRA_ID, t.id).putExtra(AlarmScheduler.EXTRA_NOTIF, nid),
            FLAGS
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer finished")
            .setContentText(t.label.ifBlank { "Timer" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(120_000)
            .setContentIntent(open)
            .addAction(0, "Dismiss", dismiss)
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        try { nm(c).notify(nid, n) } catch (_: SecurityException) { }
    }

    fun showRunning(c: Context, t: TimerItem) {
        if (t.endAt <= 0L) return
        ensureTimerChannel(c)
        val open = PendingIntent.getActivity(c, 800000 + t.id, Intent(c, MainActivity::class.java), FLAGS)
        val n = NotificationCompat.Builder(c, CHANNEL_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(t.label.ifBlank { "Timer" })
            .setContentText("Timer running")
            .setWhen(t.endAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        try { nm(c).notify(800000 + t.id, n) } catch (_: SecurityException) { }
    }

    fun cancelRunning(c: Context, id: Int) { nm(c).cancel(800000 + id) }

    fun stop(c: Context, notifId: Int) { nm(c).cancel(notifId) }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        when (i.action) {
            AlarmScheduler.ACTION_FIRE -> {
                val all = AlarmStore.load(c)
                val a = all.find { it.id == id } ?: return
                if (!i.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)) {
                    if (a.days == 0) AlarmStore.save(c, all.map { if (it.id == id) it.copy(enabled = false) else it })
                    else AlarmScheduler.schedule(c, a)
                }
                AlarmNotifier.ring(c, a)
            }
            AlarmScheduler.ACTION_TIMER -> {
                val all = AlarmStore.loadTimers(c)
                val t = all.find { it.id == id } ?: return
                if (t.endAt == 0L) return
                AlarmStore.saveTimers(c, all.map { if (it.id == id) it.copy(endAt = 0L, remainingMs = 0L) else it })
                AlarmNotifier.cancelRunning(c, id)
                AlarmNotifier.ringTimer(c, t)
            }
            AlarmScheduler.ACTION_DISMISS -> AlarmNotifier.stop(c, i.getIntExtra(AlarmScheduler.EXTRA_NOTIF, id))
            AlarmScheduler.ACTION_SNOOZE -> { AlarmNotifier.stop(c, id); AlarmScheduler.snooze(c, id) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { AlarmScheduler.rescheduleAll(c) }
}

class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val a = AlarmStore.load(this).find { it.id == id }
        val time = if (a != null) LocalTime.of(a.hour, a.minute).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())) else ""
        val label = a?.label?.ifBlank { "Alarm" } ?: "Alarm"
        val challenge = a?.challenge == true
        setContent {
            val x = remember { Random.nextInt(12, 40) }
            val y = remember { Random.nextInt(3, 9) }
            var answer by remember { mutableStateOf("") }
            val solved = !challenge || answer.trim() == (x * y).toString()
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF83E3C0))) {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF10131D)).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(label.uppercase(), color = Color(0xFF83E3C0), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(time, color = Color(0xFFF5F7FB), fontSize = 64.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.height(32.dp))
                    if (challenge) {
                        Text("Solve to dismiss:  $x × $y = ?", color = Color(0xFFF5F7FB), fontSize = 20.sp)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = answer,
                            onValueChange = { answer = it.filter { ch -> ch.isDigit() }.take(4) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            label = { Text("Answer") }
                        )
                        Spacer(Modifier.height(24.dp))
                    } else {
                        Spacer(Modifier.height(24.dp))
                    }
                    Button(
                        onClick = { AlarmNotifier.stop(this@RingActivity, id); finish() },
                        enabled = solved,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF83E3C0), contentColor = Color(0xFF10131D))
                    ) { Text("Dismiss", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { AlarmNotifier.stop(this@RingActivity, id); AlarmScheduler.snooze(this@RingActivity, id); finish() },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) { Text("Snooze 10 min", fontSize = 16.sp, color = Color(0xFFF5F7FB)) }
                }
            }
        }
    }
}
