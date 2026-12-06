package com.example.clock

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

private val regionNames = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
private val allZones: List<String> by lazy {
    ZoneId.getAvailableZoneIds().filter { it.contains('/') && it.substringBefore('/') in regionNames }.sorted()
}

private fun cityOf(id: String) = id.substringAfterLast('/').replace('_', ' ')
private fun regionOf(id: String) = id.substringBefore('/')

private fun diffText(secs: Int): String {
    if (secs == 0) return "Same time as you"
    val a = abs(secs)
    val h = a / 3600
    val m = (a % 3600) / 60
    val t = if (m == 0) "${h}h" else "${h}h ${m}m"
    return if (secs > 0) "$t ahead" else "$t behind"
}

@Composable
fun WorldScreen(is24: Boolean, fg: Color, panel: Color, accent: Color) {
    val context = LocalContext.current
    val zones = remember { mutableStateListOf<String>().apply { addAll(AlarmStore.loadZones(context)) } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAdd by remember { mutableStateOf(false) }
    var planMin by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { while (true) { nowMs = System.currentTimeMillis(); delay(1000) } }

    val localZone = ZoneId.systemDefault()
    val local = Instant.ofEpochMilli(nowMs).atZone(localZone)
    val plan: ZonedDateTime? = planMin?.let { local.toLocalDate().atTime(it / 60, it % 60).atZone(localZone) }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp)) {
        Text("World clock", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("A little closer to everywhere.", color = Muted)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { showAdd = true }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Ink)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add city")
            }
            OutlinedButton(onClick = {
                val m = planMin ?: (local.hour * 60 + local.minute)
                TimePickerDialog(context, { _, h, mi -> planMin = h * 60 + mi }, m / 60, m % 60, is24).show()
            }) { Text("Plan meeting") }
            if (planMin != null) TextButton(onClick = { planMin = null }) { Text("Clear", color = accent) }
        }
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ZoneCard("Your location", localZone.id, local, local, plan, is24, fg, panel, accent, null) }
            items(zones, key = { it }) { id ->
                val z = Instant.ofEpochMilli(nowMs).atZone(ZoneId.of(id))
                ZoneCard(cityOf(id), regionOf(id), z, local, plan, is24, fg, panel, accent) { zones.remove(id); AlarmStore.saveZones(context, zones.toList()) }
            }
        }
    }

    if (showAdd) {
        var query by remember { mutableStateOf("") }
        val q = query.trim().replace(' ', '_').lowercase()
        val results = remember(q) { (if (q.isEmpty()) allZones else allZones.filter { it.lowercase().contains(q) }).take(80) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add city") },
            text = {
                Column {
                    OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search city or region") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(results, key = { it }) { id ->
                            val added = id in zones
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (!added) { zones.add(id); AlarmStore.saveZones(context, zones.toList()) }
                                    showAdd = false
                                }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(cityOf(id), fontWeight = FontWeight.Medium)
                                    Text(regionOf(id), fontSize = 11.sp, color = Muted)
                                }
                                if (added) Icon(Icons.Default.Check, null)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAdd = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ZoneCard(
    title: String, subtitle: String, z: ZonedDateTime, local: ZonedDateTime, plan: ZonedDateTime?, is24: Boolean,
    fg: Color, panel: Color, accent: Color, onRemove: (() -> Unit)?
) {
    val dayDiff = ChronoUnit.DAYS.between(local.toLocalDate(), z.toLocalDate())
    val day = when (dayDiff) { 0L -> "Today"; 1L -> "Tomorrow"; -1L -> "Yesterday"; else -> z.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) }
    val diff = diffText(z.offset.totalSeconds - local.offset.totalSeconds)
    val time = z.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.getDefault()))
    val ampm = if (is24) "" else z.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    val isDay = z.hour in 6..17
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (isDay) Icons.Default.WbSunny else Icons.Default.NightsStay, null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                Text("$day  •  $diff", color = Muted, fontSize = 11.sp)
                Text(subtitle, color = Muted.copy(alpha = .7f), fontSize = 10.sp, maxLines = 1)
                if (plan != null) {
                    val pz = plan.withZoneSameInstant(z.zone)
                    val h = pz.hour
                    val verdict = when {
                        h in 9..17 -> "Good time"
                        h in 7..8 || h in 18..21 -> "Okay"
                        else -> "Too early / late"
                    }
                    val vColor = when {
                        h in 9..17 -> Color(0xFF4CD68D)
                        h in 7..8 || h in 18..21 -> Color(0xFFFFC857)
                        else -> Color(0xFFFF6B6B)
                    }
                    val pt = pz.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()))
                    Text("Meeting $pt  •  $verdict", color = vColor, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(time, color = accent, fontSize = 26.sp, fontWeight = FontWeight.Light)
                if (ampm.isNotEmpty()) Text(" $ampm", color = accent, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Default.Close, null, tint = Muted) }
        }
    }
}
