package com.example.clock

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale

private fun fmt(ms: Long): String {
    val s = (ms + 999L) / 1000L
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%02d:%02d", m, sec)
}

private val presets = listOf("1 min" to 60, "5 min" to 300, "10 min" to 600, "15 min" to 900, "30 min" to 1800, "1 hour" to 3600)

@Composable
fun TimerScreen(fg: Color, panel: Color, accent: Color) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val timers = remember { mutableStateListOf<TimerItem>().apply { addAll(AlarmStore.loadTimers(context)) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showNew by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
            n++
            if (n % 8 == 0) {
                val stored = AlarmStore.loadTimers(context)
                if (stored != timers.toList()) { timers.clear(); timers.addAll(stored) }
            }
        }
    }

    fun commit(t: TimerItem) {
        val list = timers.map { if (it.id == t.id) t else it }
        timers.clear()
        timers.addAll(list)
        AlarmStore.saveTimers(context, list)
    }

    fun addTimer(label: String, sec: Int) {
        if (sec <= 0) return
        val t = TimerItem(AlarmStore.nextTimerId(context), label, sec)
        val list = timers.toList() + t
        timers.clear()
        timers.addAll(list)
        AlarmStore.saveTimers(context, list)
    }

    fun start(t: TimerItem) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        val n = System.currentTimeMillis()
        val left = t.left(n).let { if (it <= 0L) t.totalSec * 1000L else it }
        val u = t.copy(endAt = n + left, remainingMs = -1L)
        commit(u)
        AlarmScheduler.scheduleTimer(context, u)
        AlarmNotifier.showRunning(context, u)
    }

    fun pause(t: TimerItem) {
        val u = t.copy(remainingMs = t.left(System.currentTimeMillis()), endAt = 0L)
        commit(u)
        AlarmScheduler.cancelTimer(context, t.id)
        AlarmNotifier.cancelRunning(context, t.id)
    }

    fun reset(t: TimerItem) {
        commit(t.copy(endAt = 0L, remainingMs = -1L))
        AlarmScheduler.cancelTimer(context, t.id)
        AlarmNotifier.cancelRunning(context, t.id)
        AlarmNotifier.stop(context, 900000 + t.id)
    }

    fun remove(t: TimerItem) {
        AlarmScheduler.cancelTimer(context, t.id)
        AlarmNotifier.cancelRunning(context, t.id)
        AlarmNotifier.stop(context, 900000 + t.id)
        val list = timers.filter { it.id != t.id }
        timers.clear()
        timers.addAll(list)
        AlarmStore.saveTimers(context, list)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp)) {
        Text("Timers", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Make every minute count.", color = Muted)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (label, sec) ->
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = .18f))
                        .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); addTimer(label, sec) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text(label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(fg.copy(alpha = .08f))
                    .clickable { showNew = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text("Custom…", color = fg, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(16.dp))
        if (timers.isEmpty()) Text("Tap a preset to add a timer. Timers keep running when you leave the app.", color = Muted, fontSize = 13.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(timers, key = { it.id }) { t ->
                val left = t.left(now)
                val running = t.endAt > 0L
                val done = !running && t.remainingMs == 0L
                val fraction = if (t.totalSec > 0) (left.toFloat() / (t.totalSec * 1000f)).coerceIn(0f, 1f) else 0f
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(fmt(left), color = if (done) accent else fg, fontSize = 38.sp, fontWeight = FontWeight.Light)
                                Text(if (done) "${t.label.ifBlank { "Timer" }} • finished" else t.label.ifBlank { "Timer" }, color = Muted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { remove(t) }) { Icon(Icons.Default.Delete, null, tint = Muted) }
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = accent, trackColor = fg.copy(alpha = .1f))
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); reset(t) }) { Text("Reset") }
                            Button(
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (running) pause(t) else start(t) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)
                            ) { Text(if (running) "Pause" else if (done) "Restart" else "Start") }
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        var name by remember { mutableStateOf("") }
        var mins by remember { mutableStateOf("5") }
        var secs by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("New timer") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, singleLine = true, label = { Text("Name (optional)") })
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = mins, onValueChange = { mins = it.filter { c -> c.isDigit() }.take(3) },
                            modifier = Modifier.weight(1f), singleLine = true, label = { Text("Min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = secs, onValueChange = { secs = it.filter { c -> c.isDigit() }.take(2) },
                            modifier = Modifier.weight(1f), singleLine = true, label = { Text("Sec") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val total = (mins.toIntOrNull() ?: 0) * 60 + (secs.toIntOrNull() ?: 0)
                    addTimer(name.ifBlank { fmt(total * 1000L) }, total)
                    showNew = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("Cancel") } }
        )
    }
}
