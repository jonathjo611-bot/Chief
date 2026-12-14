package com.chief.assistant.onboarding

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel

private val NavyDark    = Color(0xFF050A12)
private val NavyMid     = Color(0xFF0A1628)
private val BluePrimary = Color(0xFF0EA5E9)
private val TextPrimary = Color(0xFFE0F2FE)
private val TextSecond  = Color(0xFF94A3B8)
private val GreenOk     = Color(0xFF22C55E)
private val AmberWarn   = Color(0xFFF59E0B)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refresh() }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refresh() }

    LaunchedEffect(state.isComplete) {
        if (state.isComplete) onComplete()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDark)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(32.dp))

        // ── Header ─────────────────────────────────────────────────────────
        Text("Setting up Chief", fontSize = 24.sp, fontWeight = FontWeight.Bold,
            color = TextPrimary, textAlign = TextAlign.Center)
        Text("A few permissions are needed", fontSize = 14.sp,
            color = TextSecond, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))

        Spacer(Modifier.height(28.dp))

        // ── Progress dots ──────────────────────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.steps.forEachIndexed { i, step ->
                val color by animateColorAsState(
                    targetValue = when {
                        step.isGranted                    -> GreenOk
                        i == state.currentIndex           -> BluePrimary
                        else                              -> TextSecond.copy(alpha = 0.3f)
                    },
                    animationSpec = tween(300), label = "dot$i"
                )
                Box(
                    modifier = Modifier
                        .size(if (i == state.currentIndex) 10.dp else 7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }

        Spacer(Modifier.height(32.dp))

        // ── Step card (animated) ───────────────────────────────────────────
        val steps = state.steps
        val idx   = state.currentIndex.coerceAtMost(steps.lastIndex)

        AnimatedContent(
            targetState = idx,
            transitionSpec = {
                (slideInHorizontally { it } + fadeIn()) togetherWith
                (slideOutHorizontally { -it } + fadeOut())
            },
            label = "stepCard"
        ) { stepIdx ->
            if (stepIdx < steps.size) {
                StepCard(
                    step          = steps[stepIdx],
                    stepNumber    = stepIdx + 1,
                    totalSteps    = steps.size,
                    onGrant       = { step ->
                        when (step.id) {
                            "microphone", "contacts", "phone" ->
                                permLauncher.launch(
                                    arrayOf(
                                        android.Manifest.permission.RECORD_AUDIO,
                                        android.Manifest.permission.READ_CONTACTS,
                                        android.Manifest.permission.CALL_PHONE
                                    )
                                )
                            else ->
                                settingsLauncher.launch(viewModel.getIntentForStep(step))
                        }
                    },
                    onSkip        = { viewModel.skipOptional() }
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // ── Step list summary ──────────────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = NavyMid,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                steps.forEach { step ->
                    Row(
                        Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (step.isGranted) Icons.Default.Check else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (step.isGranted) GreenOk else TextSecond.copy(0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            step.title,
                            color = if (step.isGranted) TextPrimary else TextSecond.copy(0.5f),
                            fontSize = 13.sp
                        )
                        if (step.isOptional) {
                            Spacer(Modifier.weight(1f))
                            Text("optional", color = TextSecond.copy(0.4f), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StepCard(
    step: OnboardingStep,
    stepNumber: Int,
    totalSteps: Int,
    onGrant: (OnboardingStep) -> Unit,
    onSkip: () -> Unit
) {
    Surface(
        shape  = RoundedCornerShape(24.dp),
        color  = NavyMid,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (step.isGranted) GreenOk.copy(0.4f) else BluePrimary.copy(0.25f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Step $stepNumber of $totalSteps",
                color = TextSecond, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))

            // Big icon
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        if (step.isGranted) GreenOk.copy(0.15f) else BluePrimary.copy(0.12f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (step.isGranted) Icons.Default.Check else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (step.isGranted) GreenOk else BluePrimary,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(step.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(step.description, fontSize = 15.sp, color = TextSecond, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))

            // "Why" callout
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0EA5E9).copy(alpha = 0.07f)
            ) {
                Text(
                    "Why? ${step.why}",
                    modifier = Modifier.padding(12.dp),
                    color = TextSecond,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            Spacer(Modifier.height(20.dp))

            if (!step.isGranted) {
                Button(
                    onClick  = { onGrant(step) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape    = RoundedCornerShape(14.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Text(step.buttonLabel, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
                if (step.isOptional) {
                    TextButton(onClick = onSkip, modifier = Modifier.padding(top = 4.dp)) {
                        Text("Skip for now", color = TextSecond, fontSize = 13.sp)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GreenOk.copy(0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GreenOk.copy(0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "✓ Granted",
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = GreenOk,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
