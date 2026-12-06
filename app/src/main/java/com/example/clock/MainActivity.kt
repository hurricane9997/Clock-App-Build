package com.example.clock

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val Ink = Color(0xFF10131D)
private val Panel = Color(0xFF1A2030)
internal val Muted = Color(0xFF929BAE)
private val White = Color(0xFFF5F7FB)
private val Red = Color(0xFFFF6B6B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                getSharedPreferences("clock_prefs", 0).edit().putString("last_crash", android.util.Log.getStackTraceString(e).take(1800)).commit()
            } catch (_: Throwable) { }
            prev?.uncaughtException(t, e)
        }
        setContent { ClockApp() }
    }
}

private enum class Page(val label: String) { CLOCK("Clock"), ALARM("Alarm"), WORLD("World"), STOPWATCH("Stopwatch"), TIMER("Timer"), SETTINGS("Settings") }

/** Stopwatch state lives here so it keeps running when you switch tabs. */
private class StopwatchState {
    var running by mutableStateOf(false)
    var elapsed by mutableLongStateOf(0L)
    var base by mutableLongStateOf(0L)
    val laps = mutableStateListOf<Long>()
}

@Composable
private fun ClockApp() {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf(Page.CLOCK) }
    var is24 by remember { mutableStateOf(Settings.getBool(ctx, "is24", false)) }
    var showSeconds by remember { mutableStateOf(Settings.getBool(ctx, "seconds", true)) }
    var light by remember { mutableStateOf(Settings.getBool(ctx, "light", false)) }
    var amoled by remember { mutableStateOf(Settings.getBool(ctx, "amoled", false)) }
    var accentIdx by remember { mutableIntStateOf(Settings.getInt(ctx, "accent", 0)) }
    var desk by remember { mutableStateOf(false) }
    val stopwatch = remember { StopwatchState() }
    var crash by remember { mutableStateOf(ctx.getSharedPreferences("clock_prefs", 0).getString("last_crash", null)) }

    val bg by animateColorAsState(
        when { light -> Color(0xFFF2F5F8); amoled -> Color.Black; else -> Ink },
        label = "background"
    )
    val fg = if (light) Color(0xFF172033) else White
    val panel = when { light -> Color.White; amoled -> Color(0xFF0F1115); else -> Panel }
    val accent = Settings.accent(accentIdx, light)

    val colors = if (light) {
        lightColorScheme(primary = accent, background = bg, surface = panel, onSurface = fg, onSurfaceVariant = Muted, surfaceContainerHigh = panel)
    } else {
        darkColorScheme(primary = accent, background = bg, surface = panel, onSurface = fg, onSurfaceVariant = Muted, surfaceContainerHigh = panel)
    }

    MaterialTheme(colorScheme = colors) {
        crash?.let { trace ->
            AlertDialog(
                onDismissRequest = { },
                title = { Text("Last crash (send a screenshot)") },
                text = { Text(trace, fontSize = 9.sp, lineHeight = 11.sp) },
                confirmButton = {
                    TextButton(onClick = { ctx.getSharedPreferences("clock_prefs", 0).edit().remove("last_crash").apply(); crash = null }) { Text("OK") }
                }
            )
        }
        if (desk) {
            DeskClock(is24, accent) { desk = false }
        } else {
            Scaffold(containerColor = bg, bottomBar = {
                NavigationBar(containerColor = panel, contentColor = fg) {
                    val items = listOf(
                        Page.CLOCK to Icons.Default.AccessTime, Page.ALARM to Icons.Default.Alarm, Page.WORLD to Icons.Default.Public,
                        Page.STOPWATCH to Icons.Default.Timer, Page.TIMER to Icons.Default.HourglassBottom, Page.SETTINGS to Icons.Default.Settings
                    )
                    items.forEach { (p, icon) ->
                        NavigationBarItem(
                            selected = page == p, onClick = { page = p }, icon = { Icon(icon, null) },
                            label = { Text(p.label, fontSize = 10.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = accent, indicatorColor = accent.copy(alpha = .15f), unselectedIconColor = Muted,
                                selectedTextColor = accent, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (page) {
                        Page.CLOCK -> ClockScreen(is24, showSeconds, fg, panel, accent,
                            onFormat = { is24 = it; Settings.putBool(ctx, "is24", it) },
                            onSeconds = { showSeconds = it; Settings.putBool(ctx, "seconds", it) },
                            onDesk = { desk = true })
                        Page.ALARM -> AlarmScreen(is24, fg, panel, accent)
                        Page.WORLD -> WorldScreen(is24, fg, panel, accent)
                        Page.STOPWATCH -> StopwatchScreen(stopwatch, fg, panel, accent)
                        Page.TIMER -> TimerScreen(fg, panel, accent)
                        Page.SETTINGS -> SettingsScreen(
                            is24, showSeconds, light, amoled, accentIdx, fg, panel, accent,
                            { is24 = it; Settings.putBool(ctx, "is24", it) },
                            { showSeconds = it; Settings.putBool(ctx, "seconds", it) },
                            { light = it; Settings.putBool(ctx, "light", it) },
                            { amoled = it; Settings.putBool(ctx, "amoled", it) },
                            { accentIdx = it; Settings.putInt(ctx, "accent", it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskClock(is24: Boolean, accent: Color, onExit: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val window = (view.context as? Activity)?.window
        window?.let { w -> val lp = w.attributes; lp.screenBrightness = 0.15f; w.attributes = lp }
        onDispose {
            view.keepScreenOn = false
            window?.let { w -> val lp = w.attributes; lp.screenBrightness = -1f; w.attributes = lp }
        }
    }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    val time = now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.getDefault()))
    val ampm = if (is24) "" else now.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    Box(Modifier.fillMaxSize().background(Color.Black).clickable { onExit() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(time, color = accent.copy(alpha = .85f), fontSize = 92.sp, fontWeight = FontWeight.Light, maxLines = 1)
                if (ampm.isNotEmpty()) Text(" $ampm", color = accent.copy(alpha = .6f), fontSize = 20.sp, modifier = Modifier.padding(bottom = 16.dp))
            }
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())), color = Color(0xFF6B7280), fontSize = 16.sp)
            Spacer(Modifier.height(48.dp))
            Text("Tap anywhere to exit", color = Color(0xFF3A3F4B), fontSize = 11.sp)
        }
    }
}

@Composable
private fun ClockScreen(
    is24: Boolean, seconds: Boolean, fg: Color, panel: Color, accent: Color,
    onFormat: (Boolean) -> Unit, onSeconds: (Boolean) -> Unit, onDesk: () -> Unit
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(250) } }
    val timePattern = if (is24) (if (seconds) "HH:mm:ss" else "HH:mm") else (if (seconds) "h:mm:ss" else "h:mm")
    val time = now.format(DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()))
    val ampm = if (is24) "" else now.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    val greeting = when (now.hour) { in 5..11 -> "MORNING"; in 12..16 -> "AFTERNOON"; in 17..20 -> "EVENING"; else -> "NIGHT" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("GOOD $greeting", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Your time, beautifully.", color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.size(42.dp).clip(CircleShape).background(panel), contentAlignment = Alignment.Center) { Icon(Icons.Default.WbSunny, null, tint = accent) }
        }
        Spacer(Modifier.height(48.dp))
        Text(now.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())).uppercase(), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            Text(time, color = fg, fontSize = if (seconds) 58.sp else 68.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, maxLines = 1)
            if (ampm.isNotEmpty()) Text(" $ampm", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
        }
        Text(now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault())), color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(36.dp))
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
                    Column(Modifier.weight(1f)) { Text("24-hour format", color = fg, fontWeight = FontWeight.Medium); Text("Use 13:00 instead of 1:00 PM", color = Muted, fontSize = 11.sp) }
                    Switch(checked = is24, onCheckedChange = onFormat)
                }
                HorizontalDivider(color = fg.copy(alpha = .08f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { Text("Show seconds", color = fg, fontWeight = FontWeight.Medium); Text("Display a live seconds counter", color = Muted, fontSize = 11.sp) }
                    Switch(checked = seconds, onCheckedChange = onSeconds)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onDesk, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) {
            Icon(Icons.Default.NightsStay, null); Spacer(Modifier.width(8.dp)); Text("Desk mode")
        }
        Spacer(Modifier.height(20.dp))
        Text("CLOCK  •  MADE FOR EVERY MOMENT", color = Muted.copy(alpha = .7f), fontSize = 9.sp, letterSpacing = 1.8.sp)
    }
}

@Composable
private fun InfoTile(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, panel: Color, fg: Color, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp)); Spacer(Modifier.height(12.dp))
            Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(value, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

private fun swFmt(ms: Long): String = String.format(Locale.US, "%02d:%02d.%02d", ms / 60000, (ms / 1000) % 60, (ms / 10) % 100)

@Composable
private fun StopwatchScreen(sw: StopwatchState, fg: Color, panel: Color, accent: Color) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(sw.running) { while (sw.running) { sw.elapsed = System.currentTimeMillis() - sw.base; delay(30) } }
    val display = sw.elapsed.coerceAtLeast(0)
    val splits = sw.laps.mapIndexed { i, t -> t - (if (i == 0) 0L else sw.laps[i - 1]) }
    val best = if (splits.size >= 2) splits.indices.minByOrNull { splits[it] } else null
    val worst = if (splits.size >= 2) splits.indices.maxByOrNull { splits[it] } else null
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Stopwatch", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Text("Precision timing, down to the millisecond.", color = Muted, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(40.dp))
        Text(swFmt(display), color = fg, fontSize = 48.sp, fontWeight = FontWeight.Light)
        Text("MINUTES : SECONDS . HUNDREDTHS", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (sw.running) sw.laps.add(sw.elapsed) else { sw.elapsed = 0; sw.laps.clear() }
                },
                enabled = sw.running || sw.elapsed > 0
            ) { Text(if (sw.running) "Lap" else "Reset") }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (sw.running) sw.running = false else { sw.base = System.currentTimeMillis() - sw.elapsed; sw.running = true }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)
            ) { Text(if (sw.running) "Pause" else if (sw.elapsed > 0) "Resume" else "Start") }
        }
        Spacer(Modifier.height(20.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(sw.laps.size) { idx ->
                val i = sw.laps.size - 1 - idx
                val c = when (i) { best -> accent; worst -> Red; else -> fg }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Lap ${i + 1}", color = c)
                    Text(swFmt(splits[i]), color = c)
                    Text(swFmt(sw.laps[i]), color = Muted)
                }
                HorizontalDivider(color = fg.copy(alpha = .06f))
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    is24: Boolean, seconds: Boolean, light: Boolean, amoled: Boolean, accentIdx: Int,
    fg: Color, panel: Color, accent: Color,
    onFormat: (Boolean) -> Unit, onSeconds: (Boolean) -> Unit, onLight: (Boolean) -> Unit, onAmoled: (Boolean) -> Unit, onAccent: (Int) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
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
                HorizontalDivider(color = fg.copy(alpha = .08f))
                SettingRow("AMOLED black", "Pure black background in dark mode", amoled, onAmoled, fg, Muted)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("ACCENT COLOUR", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Settings.accents.forEachIndexed { i, pair ->
                val col = if (light) pair.second else pair.first
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(col)
                        .then(if (i == accentIdx) Modifier.border(3.dp, fg, CircleShape) else Modifier)
                        .clickable { onAccent(i) }
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        Text("ABOUT", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(10.dp))
        Text("Clock 2.0", color = fg, fontWeight = FontWeight.SemiBold)
        Text("Alarms, world clock, timers, stopwatch and desk mode.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, fg: Color, muted: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = fg, fontWeight = FontWeight.Medium); Text(subtitle, color = muted, fontSize = 11.sp) }
        Switch(checked, onChange)
    }
}
