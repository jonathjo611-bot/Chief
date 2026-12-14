package com.chief.assistant.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NavyDark    = Color(0xFF050A12)
private val NavyMid     = Color(0xFF0A1628)
private val BluePrimary = Color(0xFF0EA5E9)
private val GreenOk     = Color(0xFF22C55E)
private val RedErr      = Color(0xFFEF4444)
private val TextPrimary = Color(0xFFE0F2FE)
private val TextSecond  = Color(0xFF94A3B8)
private val AmberWarn   = Color(0xFFF59E0B)

/**
 * DebugScreen — internal diagnostic panel.
 *
 * Shows: current state, last command, last result, note count,
 * focus status, wake count, error count, and a rolling 50-entry log.
 *
 * Visible only in debug builds or when a hidden toggle is activated.
 */
@Composable
fun DebugScreen(viewModel: DebugViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    Column(
        Modifier.fillMaxSize().background(NavyDark).padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Debug Panel", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            TextButton(onClick = viewModel::clearLog) {
                Text("Clear", color = TextSecond, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Metric cards ────────────────────────────────────────────────────
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("State", state.currentState, BluePrimary, Modifier.weight(1f))
            MetricCard("Wake", state.wakeCount.toString(), GreenOk, Modifier.weight(1f))
            MetricCard("Errors", state.errorCount.toString(),
                if (state.errorCount > 0) RedErr else TextSecond, Modifier.weight(1f))
        }

        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Notes", state.noteCount.toString(), AmberWarn, Modifier.weight(1f))
            MetricCard("Focus", if (state.focusActive) "ON" else "OFF",
                if (state.focusActive) GreenOk else TextSecond, Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))

        // ── Last command / result ────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(12.dp), color = NavyMid, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                LabelValue("Last command", state.lastCommand)
                Spacer(Modifier.height(4.dp))
                LabelValue("Last result", state.lastResult)
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Rolling log ──────────────────────────────────────────────────────
        Text("Log (latest first)", color = TextSecond, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF020509),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            LazyColumn(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(state.log) { entry ->
                    val tagColor = when {
                        entry.tag.contains("ERROR", true) -> RedErr
                        entry.tag.contains("WAKE",  true) -> GreenOk
                        else                              -> TextSecond.copy(0.6f)
                    }
                    Row {
                        Text(sdf.format(Date(entry.timestampMs)),
                            color = TextSecond.copy(0.4f), fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace, modifier = Modifier.width(90.dp))
                        Text("[${entry.tag}]",
                            color = tagColor, fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace, modifier = Modifier.width(80.dp))
                        Text(entry.message,
                            color = TextPrimary.copy(0.8f), fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = NavyMid, modifier = modifier) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(label, color = TextSecond, fontSize = 10.sp)
        }
    }
}

@Composable
private fun LabelValue(label: String, value: String) {
    Row {
        Text("$label: ", color = TextSecond, fontSize = 12.sp)
        Text(value, color = TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}
