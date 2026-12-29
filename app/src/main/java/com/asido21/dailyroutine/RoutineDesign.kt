package com.asido21.dailyroutine

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal val LocalRoutineMotion = compositionLocalOf { true }
internal fun Color.isDarkSurface() = luminance() < .35f

@Composable
internal fun accentTint(index: Int): Color {
    val dark = MaterialTheme.colorScheme.background.isDarkSurface()
    val light = listOf(Color(0xFFAD561D), Color(0xFF29745B), Color(0xFF8051B0), Color(0xFFB45166), Color(0xFF3069A6), Color(0xFF927022))
    val night = listOf(Color(0xFFFFBA84), Color(0xFF8DE1B5), Color(0xFFCBB3FF), Color(0xFFFFACC1), Color(0xFF9BCCFF), Color(0xFFF0CE7F))
    return (if (dark) night else light)[index.mod(light.size)]
}

@Composable
internal fun ActivityTile(kind: LogKind, latest: ActivityEntry?, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val index = when (kind) {
        LogKind.WAKE -> 0; LogKind.BRUSH -> 4; LogKind.BREAKFAST -> 2; LogKind.LUNCH -> 1; LogKind.DINNER -> 3; else -> 5
    }
    val tint = accentTint(index)
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 70.dp),
        shape = RoundedCornerShape(18.dp), color = tint.copy(alpha = .11f)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                ActivityGlyph(kind, tint)
            }
            Column(Modifier.weight(1f)) {
                Text(kind.shortLabel, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(latest?.let { activityTime(it) } ?: "Set time", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Text("+", color = tint, style = MaterialTheme.typography.titleMedium)
        }
    }
}
@Composable
private fun ActivityGlyph(kind: LogKind, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24
        val center = Offset(12*u, 12*u)
        when (kind) {
            LogKind.WAKE -> {
                drawCircle(tint, 4.6f*u, center)
                repeat(8) {
                    val a = Math.PI*it/4
                    drawLine(tint, Offset((12+7*kotlin.math.cos(a)).toFloat()*u,(12+7*kotlin.math.sin(a)).toFloat()*u),
                        Offset((12+10*kotlin.math.cos(a)).toFloat()*u,(12+10*kotlin.math.sin(a)).toFloat()*u), 1.8f*u)
                }
            }
            LogKind.BRUSH -> {
                drawRoundRect(tint, Offset(10*u,3*u),Size(4*u,18*u),CornerRadius(2*u))
                repeat(3) { drawLine(tint, Offset(5*u,(4+it*3)*u),Offset(10*u,(4+it*3)*u),2*u) }
            }
            LogKind.SNACK -> {
                drawCircle(tint, 7.5f*u, center)
                // stylized snack with small contrasting seeds
                val spots = listOf(Offset(9*u,8*u),Offset(15*u,10*u),Offset(11*u,16*u))
                spots.forEach { drawCircle(tint.copy(alpha = .55f), 1.2f*u,it) }
            }
            else -> {
                drawArc(tint,0f,180f,true,Offset(3*u,8*u),Size(18*u,12*u))
                drawLine(tint,Offset(3*u,8*u),Offset(21*u,8*u),1.8f*u)
                drawLine(tint,Offset(10*u,3*u),Offset(10*u,6*u),1.5f*u)
                drawLine(tint,Offset(14*u,2*u),Offset(14*u,6*u),1.5f*u)
            }
        }
    }
}

/** A small, original seed-shaped companion. Finite animation, suspended when not visible. */
@Composable
internal fun SeedCompanion(celebrate: Boolean, modifier: Modifier = Modifier) {
    val motion = LocalRoutineMotion.current
    val lift = remember { Animatable(0f) }
    val eye = remember { Animatable(1f) }
    val body = accentTint(0)
    val green = accentTint(1)
    val ink = Color(0xFF39271E)
    LaunchedEffect(celebrate, motion) {
        if (motion) {
            lift.animateTo(-.12f, tween(180)); lift.animateTo(0f, tween(260))
            delay(540)
            eye.animateTo(.12f, tween(90)); eye.animateTo(1f, tween(120))
            if (celebrate) {
                repeat(2) { lift.animateTo(-.15f, tween(160)); lift.animateTo(0f, tween(220)) }
            }
        } else { lift.snapTo(0f); eye.snapTo(1f) }
    }
    Canvas(modifier.size(96.dp).semantics { contentDescription = if (celebrate) "Happy seed companion" else "Seed companion" }) {
        val w = size.width
        val y = lift.value*w
        drawOval(ink.copy(alpha = .10f), Offset(w*.22f,w*.86f),Size(w*.56f,w*.08f))
        drawRoundRect(body, Offset(w*.15f,w*.28f+y),Size(w*.70f,w*.53f), CornerRadius(w*.26f))
        val leaf = Path().apply {
            moveTo(w*.50f,w*.31f+y); quadraticTo(w*.40f,w*.03f+y,w*.72f,w*.10f+y)
            quadraticTo(w*.71f,w*.30f+y,w*.50f,w*.31f+y); close()
        }
        drawPath(leaf, green)
        val height = w*.115f*eye.value
        for (x in listOf(.39f,.61f)) drawRoundRect(ink,Offset(w*x-w*.032f,w*.49f+y-height/2),Size(w*.064f,height),CornerRadius(w*.032f))
        drawArc(ink,15f,150f,false,Offset(w*.43f,w*.55f+y),Size(w*.14f,w*.11f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width=w*.024f,cap=androidx.compose.ui.graphics.StrokeCap.Round))
        drawCircle(Color(0xFFFFDFC8).copy(alpha = .8f), w*.045f, Offset(w*.27f,w*.58f+y))
        drawCircle(Color(0xFFFFDFC8).copy(alpha = .8f), w*.045f, Offset(w*.73f,w*.58f+y))
    }
}

@Composable
internal fun TodayHeading(today: LocalDate, completed: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Today", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(if (completed) "Look what you did!" else "One step at a time.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SeedCompanion(completed)
    }
}

@Composable
internal fun FocusShortcut(timer: FocusTimer, onOpen: () -> Unit) {
    val tint = accentTint(2)
    Surface(onClick = onOpen, color = tint.copy(alpha = .13f), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(tint.copy(alpha=.14f)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(27.dp)) {
                    drawCircle(tint, size.width*.43f, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
                    drawLine(tint, center,Offset(center.x, size.height*.22f),2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(tint, center,Offset(size.width*.73f,center.y),2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(if (timer.phase == "IDLE") "Make time to focus" else "Return to your timer", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(if (timer.phase == "IDLE") "${timer.focusMinutes} min · focus session" else "${timer.subject.ifBlank { "Focus" }} · ${timer.phase.lowercase()}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = tint)
        }
    }
}
