package com.chief.assistant.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.chief.assistant.data.notes.NoteEntity
import com.chief.assistant.debug.DebugScreen
import com.chief.assistant.debug.DebugViewModel
import com.chief.assistant.domain.model.AppError
import com.chief.assistant.focus.FocusState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ── Design tokens ──────────────────────────────────────────────────────────────
val NavyDark    = Color(0xFF050A12)
val NavyMid     = Color(0xFF0A1628)
val BluePrimary = Color(0xFF0EA5E9)
val BlueLight   = Color(0xFF38BDF8)
val TextPrimary = Color(0xFFE0F2FE)
val TextSecond  = Color(0xFF94A3B8)
val GreenOk     = Color(0xFF22C55E)
val RedBlock    = Color(0xFFEF4444)
val AmberWarn   = Color(0xFFF59E0B)

// ── State → color / label ──────────────────────────────────────────────────────
fun AssistantState.pulseColor() = when (this) {
    AssistantState.IDLE       -> BluePrimary
    AssistantState.WAKE       -> BlueLight
    AssistantState.LISTENING  -> GreenOk
    AssistantState.PROCESSING -> AmberWarn
    AssistantState.RESPONDING -> BluePrimary
    AssistantState.CONFIRM    -> AmberWarn
}
fun AssistantState.label() = when (this) {
    AssistantState.IDLE       -> "Say \"Hey Chief\""
    AssistantState.WAKE       -> "Chief here"
    AssistantState.LISTENING  -> "Listening…"
    AssistantState.PROCESSING -> "Processing…"
    AssistantState.RESPONDING -> "Responding…"
    AssistantState.CONFIRM    -> "Waiting for reply…"
}

@Composable
fun ChiefApp(
    uiState: UiState,
    focusState: FocusState,
    notes: List<NoteEntity>,
    blockedApps: Set<String>,
    onStopFocus: () -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onAddBlockedApp: (String) -> Unit,
    onRemoveBlockedApp: (String) -> Unit,
    onDismissError: () -> Unit,
    debugViewModel: DebugViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDebug   by remember { mutableStateOf(false) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = NavyDark,
            surface    = NavyMid,
            primary    = BluePrimary,
            onPrimary  = TextPrimary
        )
    ) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = NavyDark,
                bottomBar = {
                    NavigationBar(containerColor = NavyMid.copy(0.97f), tonalElevation = 0.dp) {
                        listOf("Assistant", "Focus", "Notes", "Settings").forEachIndexed { i, label ->
                            val icon = when (i) {
                                0 -> Icons.Default.Mic
                                1 -> Icons.Default.Timer
                                2 -> Icons.Default.Edit
                                else -> Icons.Default.Settings
                            }
                            NavigationBarItem(
                                selected = selectedTab == i,
                                onClick  = { selectedTab = i },
                                icon     = {
                                    Icon(icon, label,
                                        tint = if (selectedTab == i) BluePrimary else TextSecond)
                                },
                                label = {
                                    Text(label, fontSize = 10.sp,
                                        color = if (selectedTab == i) BluePrimary else TextSecond)
                                }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    when (selectedTab) {
                        0 -> AssistantScreen(uiState, onLongPressDebug = { showDebug = true })
                        1 -> FocusScreen(focusState, blockedApps, onStopFocus,
                                onAddBlockedApp, onRemoveBlockedApp)
                        2 -> NotesScreen(notes, onDeleteNote)
                        3 -> SettingsScreen()
                    }
                }
            }

            // ── Error banner (slides down from top) ─────────────────────────
            AnimatedVisibility(
                visible = uiState.showErrorBanner && uiState.lastError != null,
                enter   = slideInVertically() + fadeIn(),
                exit    = slideOutVertically() + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    color  = RedBlock.copy(0.15f),
                    border = BorderStroke(1.dp, RedBlock.copy(0.4f)),
                    shape  = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(uiState.lastError?.toUserMessage() ?: "",
                            color = Color(0xFFFCA5A5), fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissError, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, "Dismiss", tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Debug overlay
        if (showDebug) {
            AlertDialog(
                onDismissRequest = { showDebug = false },
                containerColor = NavyDark,
                modifier = Modifier.fillMaxSize().padding(8.dp),
                title = { Text("Debug", color = TextPrimary) },
                text  = { Box(Modifier.fillMaxWidth().height(500.dp)) { DebugScreen(debugViewModel) } },
                confirmButton = {
                    TextButton(onClick = { showDebug = false }) { Text("Close", color = BluePrimary) }
                }
            )
        }
    }
}

// ── AssistantScreen ────────────────────────────────────────────────────────────
@Composable
fun AssistantScreen(uiState: UiState, onLongPressDebug: () -> Unit = {}) {
    val state = uiState.assistantState
    val color = state.pulseColor()

    val transition = rememberInfiniteTransition(label = "orb")
    val scale by transition.animateFloat(
        initialValue = 1f, targetValue = if (state != AssistantState.IDLE) 1.13f else 1.04f,
        animationSpec = infiniteRepeatable(
            tween(if (state == AssistantState.LISTENING) 450 else 1800, easing = LinearEasing),
            RepeatMode.Reverse
        ), label = "scale"
    )

    Column(
        Modifier.fillMaxSize().background(NavyDark).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Orb with ripples when active
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            if (state != AssistantState.IDLE) {
                repeat(3) { i ->
                    val alpha by rememberInfiniteTransition(label = "r$i").animateFloat(
                        0.28f - i * 0.08f, 0f,
                        infiniteRepeatable(tween(1100 + i * 280, LinearEasing), RepeatMode.Restart),
                        label = "ra$i"
                    )
                    Box(Modifier.size((96 + i * 26).dp).clip(CircleShape)
                        .border(1.5.dp, color.copy(alpha), CircleShape))
                }
            }

            if (state == AssistantState.LISTENING) {
                // Waveform bars
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.size(90.dp)) {
                    repeat(10) { i ->
                        val h by rememberInfiniteTransition(label = "b$i").animateFloat(
                            6f, 30f,
                            infiniteRepeatable(tween(340 + i * 38, LinearEasing), RepeatMode.Reverse),
                            label = "bh$i"
                        )
                        Box(Modifier.width(5.dp).height(h.dp).clip(RoundedCornerShape(3.dp))
                            .background(GreenOk))
                    }
                }
            } else {
                Box(
                    Modifier.size(92.dp).scale(scale).clip(CircleShape)
                        .combinedClickable(onClick = {}, onLongClick = onLongPressDebug)
                        .background(Brush.radialGradient(listOf(color, color.copy(0.55f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("C", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(36.dp))

        AnimatedContent(state.label(),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
            label = "stateLabel") { label ->
            Text(label, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                color = TextPrimary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(10.dp))
        AnimatedContent(uiState.statusMessage,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(180)) },
            label = "status") { msg ->
            Text(msg, fontSize = 14.sp, color = TextSecond, textAlign = TextAlign.Center)
        }

        if (state == AssistantState.PROCESSING) {
            Spacer(Modifier.height(22.dp))
            LinearProgressIndicator(
                Modifier.width(150.dp).clip(RoundedCornerShape(4.dp)),
                color = BluePrimary, trackColor = NavyMid
            )
        }

        Spacer(Modifier.height(40.dp))

        // Command cheat sheet
        Surface(shape = RoundedCornerShape(16.dp), color = NavyMid,
            border = BorderStroke(0.5.dp, TextSecond.copy(0.12f)),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Quick commands", color = TextSecond, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "📞" to "\"Call John\"",
                    "🎯" to "\"Focus for 1 hour\"",
                    "⛔" to "\"Stop focus mode\"",
                    "📝" to "\"Remember to buy milk\"",
                    "🗒️" to "\"What did I note?\""
                ).forEach { (icon, cmd) ->
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(icon, fontSize = 14.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(cmd, color = TextPrimary.copy(0.7f), fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Hold \"C\" for debug panel", color = TextSecond.copy(0.25f), fontSize = 10.sp)
    }
}

// ── FocusScreen ────────────────────────────────────────────────────────────────
@Composable
fun FocusScreen(
    state: FocusState,
    blockedApps: Set<String>,
    onStop: () -> Unit,
    onAddApp: (String) -> Unit,
    onRemoveApp: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var newAppPkg     by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().background(NavyDark)
            .verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Text("Focus Mode", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("Say \"Focus for 1 hour\" to start", fontSize = 13.sp, color = TextSecond,
            modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(20.dp))

        // Status card
        Surface(
            shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
            color = if (state.isActive) GreenOk.copy(0.1f) else NavyMid,
            border = BorderStroke(1.dp, if (state.isActive) GreenOk.copy(0.4f) else TextSecond.copy(0.15f))
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(if (state.isActive) GreenOk else TextSecond.copy(0.4f)))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.isActive) "ACTIVE" else "INACTIVE",
                        color = if (state.isActive) GreenOk else TextSecond,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                if (state.isActive && state.durationMinutes != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("${state.durationMinutes}min session",
                        color = TextSecond, fontSize = 13.sp)
                }
            }
        }

        if (state.isActive) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onStop, modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RedBlock)) {
                Text("Stop Focus Mode", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Blocked Apps", color = TextSecond, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Add, "Add app", tint = BluePrimary, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))

        blockedApps.toList().sorted().forEach { pkg ->
            val name = pkg.substringAfterLast(".").replaceFirstChar { it.uppercase() }
            Surface(
                shape = RoundedCornerShape(12.dp), color = NavyMid,
                border = BorderStroke(0.5.dp, TextSecond.copy(0.12f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(RedBlock.copy(0.7f)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TextPrimary, fontSize = 13.sp)
                        Text(pkg, color = TextSecond, fontSize = 10.sp)
                    }
                    IconButton(onClick = { onRemoveApp(pkg) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, "Remove", tint = TextSecond.copy(0.5f),
                            modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = NavyMid,
            title = { Text("Add app to block", color = TextPrimary) },
            text  = {
                Column {
                    Text("Enter the app's package name:", color = TextSecond, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newAppPkg, onValueChange = { newAppPkg = it },
                        placeholder = { Text("com.example.app", color = TextSecond, fontSize = 13.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary, unfocusedBorderColor = TextSecond.copy(0.3f),
                            focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newAppPkg.isNotBlank()) { onAddApp(newAppPkg.trim()); newAppPkg = "" }
                    showAddDialog = false
                }) { Text("Add", color = BluePrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = TextSecond) }
            }
        )
    }
}

// ── NotesScreen ────────────────────────────────────────────────────────────────
@Composable
fun NotesScreen(notes: List<NoteEntity>, onDelete: (NoteEntity) -> Unit) {
    val sdf = SimpleDateFormat("MMM d · h:mm a", Locale.US)
    Column(Modifier.fillMaxSize().background(NavyDark).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("Notes", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("Say \"Remember…\" to add · \"What did I note?\" to read",
            color = TextSecond, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No notes yet", color = TextSecond, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Say \"Remember to buy milk\"", color = TextSecond.copy(0.5f), fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(notes, key = { it.id }) { note ->
                    Surface(
                        shape = RoundedCornerShape(14.dp), color = NavyMid,
                        border = BorderStroke(0.5.dp, TextSecond.copy(0.12f))
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(note.content, color = TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(sdf.format(Date(note.createdAtMs)),
                                    color = TextSecond, fontSize = 11.sp)
                            }
                            IconButton(onClick = { onDelete(note) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Delete, "Delete", tint = TextSecond.copy(0.4f),
                                    modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── SettingsScreen ─────────────────────────────────────────────────────────────
@Composable
fun SettingsScreen() {
    Column(
        Modifier.fillMaxSize().background(NavyDark)
            .verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(20.dp))

        SectionHeader("About")
        InfoCard("Chief v2.0", "Privacy-first on-device voice assistant. No data leaves your phone.")
        InfoCard("Wake word", "\"Hey Chief\" — offline detection via Vosk")
        InfoCard("Speech", "Android system STT — used only for commands, never stored")

        Spacer(Modifier.height(20.dp))
        SectionHeader("Architecture")
        InfoCard("Command system",
            "Speech → CommandParser → Command → CommandHandler → ActionExecutor → Response")

        Spacer(Modifier.height(20.dp))
        SectionHeader("Privacy")
        InfoCard("Audio", "Wake word: fully offline (Vosk). Commands: Android STT, never stored.")
        InfoCard("Contacts", "Read on demand. Never cached or uploaded.")
        InfoCard("Notes", "Stored in private app SQLite. Never transmitted.")
        InfoCard("Analytics", "None. Zero telemetry.")

        Spacer(Modifier.height(20.dp))
        Text("Hold the Chief orb (C) on the main screen to open the debug panel.",
            color = TextSecond.copy(0.4f), fontSize = 11.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title.uppercase(), color = TextSecond, fontSize = 11.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun InfoCard(title: String, description: String) {
    Surface(
        shape = RoundedCornerShape(12.dp), color = NavyMid,
        border = BorderStroke(0.5.dp, TextSecond.copy(0.1f)),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(description, color = TextSecond, fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(top = 2.dp))
        }
    }
}
