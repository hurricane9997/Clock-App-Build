package com.example.clock

import android.os.Bundle
import android.app.TimePickerDialog
import android.content.Intent
import android.provider.AlarmClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Ink = Color(0xFF10131D)
private val Panel = Color(0xFF1A2030)
private val Muted = Color(0xFF929BAE)
private val Mint = Color(0xFF83E3C0)
private val White = Color(0xFFF5F7FB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ClockApp() }
    }
}

private enum class Page(val label: String) { CLOCK("Clock"), ALARM("Alarm"), WORLD("World"), STOPWATCH("Stopwatch"), TIMER("Timer"), SETTINGS("Settings") }

@Composable
private fun ClockApp() {
    var page by remember { mutableStateOf(Page.CLOCK) }
    var is24 by remember { mutableStateOf(false) }
    var showSeconds by remember { mutableStateOf(true) }
    var light by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (light) Color(0xFFF2F5F8) else Ink, label = "background")
    val fg = if (light) Color(0xFF172033) else White
    val panel = if (light) Color.White else Panel
    val accent = if (light) Color(0xFF168C6A) else Mint
    MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = bg, surface = panel, onSurface = fg)) {
        Scaffold(containerColor = bg, bottomBar = {
            NavigationBar(containerColor = panel, contentColor = fg) {
                val items = listOf(Page.CLOCK to Icons.Default.AccessTime, Page.ALARM to Icons.Default.Alarm, Page.WORLD to Icons.Default.Public, Page.STOPWATCH to Icons.Default.Timer, Page.TIMER to Icons.Default.HourglassBottom, Page.SETTINGS to Icons.Default.Settings)
                items.forEach { (p, icon) ->
                    NavigationBarItem(selected = page == p, onClick = { page = p }, icon = { Icon(icon, null) }, label = { Text(p.label, fontSize = 10.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = accent, indicatorColor = accent.copy(alpha = .15f), unselectedIconColor = Muted, selectedTextColor = accent, unselectedTextColor = Muted))
                }
            }
        }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (page) {
                    Page.CLOCK -> ClockScreen(is24, showSeconds, fg, panel, accent, onFormat = { is24 = it }, onSeconds = { showSeconds = it })
                    Page.ALARM -> AlarmScreen(fg, panel, accent)
                    Page.WORLD -> WorldScreen(fg, panel, accent)
                    Page.STOPWATCH -> StopwatchScreen(fg, panel, accent)
                    Page.TIMER -> TimerScreen(fg, panel, accent)
                    Page.SETTINGS -> SettingsScreen(is24, showSeconds, light, fg, panel, accent, { is24 = it }, { showSeconds = it }, { light = it })
                }
            }
        }
    }
}

@Composable
private fun ClockScreen(is24: Boolean, seconds: Boolean, fg: Color, panel: Color, accent: Color, onFormat: (Boolean) -> Unit, onSeconds: (Boolean) -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(250) } }
    val timePattern = if (is24) (if (seconds) "HH:mm:ss" else "HH:mm") else (if (seconds) "h:mm:ss" else "h:mm")
    val time = now.format(DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()))
    val ampm = if (is24) "" else now.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("GOOD ${now.format(DateTimeFormatter.ofPattern("a", Locale.getDefault())).uppercase()} ", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp); Text("Your time, beautifully.", color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            Box(Modifier.size(42.dp).clip(CircleShape).background(panel), contentAlignment = Alignment.Center) { Icon(Icons.Default.WbSunny, null, tint = accent) }
        }
        Spacer(Modifier.height(58.dp))
        Text(now.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())).uppercase(), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            Text(time, color = fg, fontSize = if (seconds) 58.sp else 68.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, maxLines = 1)
            if (ampm.isNotEmpty()) Text(" $ampm", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
        }
        Text(now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault())), color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(44.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoTile("TIME ZONE", java.time.ZoneId.systemDefault().id.substringAfterLast('/').replace('_', ' '), Icons.Default.Language, panel, fg, accent, Modifier.weight(1f))
            InfoTile("UTC OFFSET", now.atZone(java.time.ZoneId.systemDefault()).offset.id, Icons.Default.Public, panel, fg, accent, Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("QUICK DISPLAY", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column { Text("24-hour format", color = fg, fontWeight = FontWeight.Medium); Text("Use 13:00 instead of 1:00 PM", color = Muted, fontSize = 11.sp) }
                    Switch(checked = is24, onCheckedChange = onFormat)
                }
                HorizontalDivider(color = fg.copy(alpha = .08f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column { Text("Show seconds", color = fg, fontWeight = FontWeight.Medium); Text("Display a live seconds counter", color = Muted, fontSize = 11.sp) }
                    Switch(checked = seconds, onCheckedChange = onSeconds)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("CLOCK  •  MADE FOR EVERY MOMENT", color = Muted.copy(alpha = .7f), fontSize = 9.sp, letterSpacing = 1.8.sp)
    }
}

@Composable
private fun InfoTile(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, panel: Color, fg: Color, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) { Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp)); Spacer(Modifier.height(12.dp)); Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp); Text(value, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}


@Composable
private fun AlarmScreen(fg: Color, panel: Color, accent: Color) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Alarms", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Text("Wake up to what matters.", color = Muted, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(36.dp))
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Alarm, null, tint = accent, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(14.dp))
                Text("Create an alarm", color = fg, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                Spacer(Modifier.height(6.dp))
                Text("Set the time in your phone's clock app. Your device handles alarm sound, repeat and snooze.", color = Muted, textAlign = TextAlign.Center, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                Button(onClick = {
                    val now = java.time.LocalTime.now()
                    TimePickerDialog(context, { _, hour, minute ->
                        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                            putExtra(AlarmClock.EXTRA_HOUR, hour)
                            putExtra(AlarmClock.EXTRA_MINUTES, minute)
                            putExtra(AlarmClock.EXTRA_MESSAGE, "Clock alarm")
                        }
                        if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
                    }, now.hour, now.minute, false).show()
                }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Set alarm")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Alarms are saved and managed by your device's built-in clock app.", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun WorldScreen(fg: Color, panel: Color, accent: Color) {
    var custom by remember { mutableStateOf("") }
    val zones = remember { mutableStateListOf("America/New_York", "Europe/London", "Asia/Tokyo", "Australia/Sydney") }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { tick++; delay(1000) } }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("World clock", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("A little closer to everywhere.", color = Muted)
        Spacer(Modifier.height(20.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(zones.size) { i ->
                val zone = zones[i]
                val time = remember(tick) { java.time.ZonedDateTime.now(java.time.ZoneId.of(zone)) }
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.fillMaxWidth().padding(17.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(zone.substringAfterLast('/').replace('_', ' '), color = fg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Text("${zone}  •  ${time.format(DateTimeFormatter.ofPattern("EEE, MMM d"))}", color = Muted, fontSize = 10.sp) }
                        Text(time.format(DateTimeFormatter.ofPattern("HH:mm")), color = accent, fontSize = 25.sp, fontWeight = FontWeight.Light)
                    }
                }
            }
            item {
                Spacer(Modifier.height(6.dp)); Text("Add a time zone", color = fg, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = custom, onValueChange = { custom = it }, modifier = Modifier.weight(1f), placeholder = { Text("e.g. Asia/Dubai") }, singleLine = true)
                    IconButton(onClick = { try { java.time.ZoneId.of(custom); if (custom !in zones) zones.add(custom); custom = "" } catch (_: Exception) { } }) { Icon(Icons.Default.AddCircle, null, tint = accent) }
                }
            }
        }
    }
}

@Composable
private fun StopwatchScreen(fg: Color, panel: Color, accent: Color) {
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var base by remember { mutableLongStateOf(0L) }
    val laps = remember { mutableStateListOf<Long>() }
    LaunchedEffect(running) { while (running) { elapsed = System.currentTimeMillis() - base; delay(30) } }
    val display = elapsed.coerceAtLeast(0)
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Stopwatch", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Text("Precision timing, down to the millisecond.", color = Muted, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(90.dp))
        Text(String.format(Locale.US, "%02d:%02d.%02d", display / 60000, (display / 1000) % 60, (display / 10) % 100), color = fg, fontSize = 48.sp, fontWeight = FontWeight.Light)
        Text("MINUTES : SECONDS . HUNDREDTHS", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            OutlinedButton(onClick = { if (running) { laps.add(elapsed) } else { elapsed = 0; laps.clear() } }, enabled = running || elapsed > 0) { Text(if (running) "Lap" else "Reset") }
            Button(onClick = { if (running) running = false else { base = System.currentTimeMillis() - elapsed; running = true } }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) { Text(if (running) "Pause" else if (elapsed > 0) "Resume" else "Start") }
        }
        Spacer(Modifier.height(28.dp))
        LazyColumn(Modifier.fillMaxWidth()) { items(laps.size) { i -> Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text("Lap ${i + 1}", color = fg); Text(String.format(Locale.US, "%02d:%02d.%02d", laps[i] / 60000, (laps[i] / 1000) % 60, (laps[i] / 10) % 100), color = accent) } } }
    }
}

@Composable
private fun TimerScreen(fg: Color, panel: Color, accent: Color) {
    var minutes by remember { mutableStateOf("5") }
    var seconds by remember { mutableStateOf("00") }
    var remaining by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) { while (running && remaining > 0) { delay(1000); remaining-- }; if (remaining == 0) running = false }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Countdown timer", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Text("Make every minute count.", color = Muted, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(80.dp))
        if (!running && remaining == 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, modifier = Modifier.width(110.dp), label = { Text("Minutes") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Text(" : ", color = fg, fontSize = 28.sp)
                OutlinedTextField(seconds, { seconds = it.filter(Char::isDigit).take(2) }, modifier = Modifier.width(100.dp), label = { Text("Seconds") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
        } else {
            Text(String.format(Locale.US, "%02d:%02d", remaining / 60, remaining % 60), color = if (remaining == 0) accent else fg, fontSize = 64.sp, fontWeight = FontWeight.Light)
        }
        Spacer(Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { running = false; remaining = 0 }) { Text("Reset") }
            Button(onClick = { if (running) running = false else { if (remaining == 0) remaining = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0); if (remaining > 0) running = true } }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) { Text(if (running) "Pause" else "Start timer") }
        }
        if (remaining == 0 && !running && minutes.toIntOrNull() == 0 && seconds.toIntOrNull() == 0) Text("Timer complete", color = accent, modifier = Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun SettingsScreen(is24: Boolean, seconds: Boolean, light: Boolean, fg: Color, panel: Color, accent: Color, onFormat: (Boolean) -> Unit, onSeconds: (Boolean) -> Unit, onLight: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("Settings", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Make Clock feel like yours.", color = Muted)
        Spacer(Modifier.height(24.dp))
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp)) {
                SettingRow("24-hour time", "Switch between 12h and 24h", is24, onFormat, fg, Muted)
                HorizontalDivider(color = fg.copy(alpha = .08f))
                SettingRow("Show seconds", "Show seconds on the main clock", seconds, onSeconds, fg, Muted)
                HorizontalDivider(color = fg.copy(alpha = .08f))
                SettingRow("Light appearance", "Use a bright, clean theme", light, onLight, fg, Muted)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("ABOUT", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(10.dp))
        Text("Clock 1.0.0", color = fg, fontWeight = FontWeight.SemiBold)
        Text("A modern time companion.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, fg: Color, muted: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = fg, fontWeight = FontWeight.Medium); Text(subtitle, color = muted, fontSize = 11.sp) }
        Switch(checked, onChange)
    }
}
