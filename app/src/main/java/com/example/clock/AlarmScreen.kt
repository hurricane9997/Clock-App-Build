package com.example.clock

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

private fun ringsIn(a: AlarmItem): String {
    val mins = Duration.between(ZonedDateTime.now(), AlarmScheduler.nextTrigger(a)).toMinutes()
    if (mins < 1) return "Rings in less than a minute"
    val d = mins / 1440
    val h = (mins % 1440) / 60
    val m = mins % 60
    return buildString {
        append("Rings in ")
        if (d > 0) append("${d}d ")
        if (h > 0) append("${h}h ")
        append("${m}m")
    }
}

@Composable
fun AlarmScreen(is24: Boolean, fg: Color, panel: Color, accent: Color) {
    val context = LocalContext.current
    val alarms = remember { mutableStateListOf<AlarmItem>().apply { addAll(AlarmStore.load(context)) } }
    var editing by remember { mutableStateOf<AlarmItem?>(null) }
    var draft by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var wantPicker by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { wantPicker = true }

    // Pick up changes made while ringing (one-time alarms switch themselves off) and refresh "rings in".
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            delay(2000)
            val stored = AlarmStore.load(context)
            if (stored != alarms.toList()) { alarms.clear(); alarms.addAll(stored) }
            n++
            if (n % 15 == 0) tick++
        }
    }

    fun commit(a: AlarmItem) {
        val list = (alarms.filter { it.id != a.id } + a).sortedBy { it.hour * 60 + it.minute }
        alarms.clear()
        alarms.addAll(list)
        AlarmStore.save(context, list)
        try {
            AlarmScheduler.schedule(context, a)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not schedule alarm: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun delete(a: AlarmItem) {
        alarms.removeAll { it.id == a.id }
        AlarmScheduler.cancel(context, a.id)
        AlarmStore.save(context, alarms.toList())
    }

    fun pickTime(h: Int, m: Int, onDone: (Int, Int) -> Unit) {
        TimePickerDialog(context, { _, hour, minute -> onDone(hour, minute) }, h, m, is24).show()
    }

    fun openPicker() {
        if (!AlarmScheduler.canExact(context)) {
            try {
                Toast.makeText(context, "Allow \"Alarms & reminders\" for Clock, then come back", Toast.LENGTH_LONG).show()
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        android.net.Uri.parse("package:" + context.packageName)
                    )
                )
            } catch (_: Exception) { }
        }
        val now = LocalTime.now()
        pickTime(now.hour, now.minute) { h, m ->
            val a = AlarmItem(AlarmStore.nextId(context), h, m)
            commit(a)
            Toast.makeText(context, ringsIn(a), Toast.LENGTH_SHORT).show()
        }
    }

    fun addAlarm() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else wantPicker = true
    }

    LaunchedEffect(wantPicker) {
        if (wantPicker) { wantPicker = false; openPicker() }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp)) {
        Text("Alarms", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Wake up to what matters.", color = Muted)
        Spacer(Modifier.height(16.dp))
        Button(onClick = { addAlarm() }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Add alarm")
        }
        Spacer(Modifier.height(16.dp))
        if (alarms.isEmpty()) {
            Text("No alarms yet. Tap \"Add alarm\" to create one.", color = Muted, fontSize = 13.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(alarms, key = { it.id }) { a ->
                AlarmCard(
                    a, is24, tick, fg, panel, accent,
                    onChange = { commit(it) },
                    onDelete = { delete(a) },
                    onPickTime = { pickTime(a.hour, a.minute) { h, m -> commit(a.copy(hour = h, minute = m, enabled = true)) } },
                    onEditLabel = { draft = a.label; editing = a }
                )
            }
        }
    }

    editing?.let { a ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Alarm label") },
            text = { OutlinedTextField(value = draft, onValueChange = { draft = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { commit(a.copy(label = draft)); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AlarmCard(
    a: AlarmItem, is24: Boolean, tick: Int, fg: Color, panel: Color, accent: Color,
    onChange: (AlarmItem) -> Unit, onDelete: () -> Unit, onPickTime: () -> Unit, onEditLabel: () -> Unit
) {
    val timeText = LocalTime.of(a.hour, a.minute).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()))
    val rings = remember(a, tick) { ringsIn(a) }
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(timeText, color = if (a.enabled) fg else Muted, fontSize = 34.sp, fontWeight = FontWeight.Light, modifier = Modifier.clickable(onClick = onPickTime))
                    Text(a.label.ifBlank { "Alarm" }, color = Muted, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onEditLabel))
                }
                Switch(checked = a.enabled, onCheckedChange = { onChange(a.copy(enabled = it)) })
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, null, tint = Muted) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dayLetters.forEachIndexed { i, letter ->
                    val on = (a.days and (1 shl i)) != 0
                    Box(
                        Modifier.size(32.dp).clip(CircleShape)
                            .background(if (on) accent else fg.copy(alpha = .08f))
                            .clickable { onChange(a.copy(days = a.days xor (1 shl i))) },
                        contentAlignment = Alignment.Center
                    ) { Text(letter, color = if (on) Ink else Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (a.challenge) accent.copy(alpha = .2f) else fg.copy(alpha = .06f))
                        .clickable { onChange(a.copy(challenge = !a.challenge)) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("Maths to dismiss", color = if (a.challenge) accent else Muted, fontSize = 11.sp) }
                if (a.days != 0 && a.enabled) {
                    val skipped = a.skipBefore > System.currentTimeMillis()
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (skipped) accent.copy(alpha = .2f) else fg.copy(alpha = .06f))
                            .clickable {
                                onChange(a.copy(skipBefore = if (skipped) 0L else AlarmScheduler.nextTrigger(a).toInstant().toEpochMilli() + 1000L))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text(if (skipped) "Undo skip" else "Skip next", color = if (skipped) accent else Muted, fontSize = 11.sp) }
                }
            }
            val sub = when {
                !a.enabled -> "Off"
                a.days == 0 -> "$rings  •  once"
                a.days == 127 -> "$rings  •  every day"
                else -> rings
            }
            Text(sub, color = if (a.enabled) accent else Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
