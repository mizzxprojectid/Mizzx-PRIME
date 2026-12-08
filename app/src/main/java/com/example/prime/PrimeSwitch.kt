package com.example.prime

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.neonGlow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tombol "MODE PRIME": cukup ketuk untuk mengaktifkan (tanpa geser).
 * [onActivated] dipanggil sekali setelah animasi singkat, lalu tombol kembali normal.
 */
@Composable
fun PrimeSwitch(modifier: Modifier = Modifier, label: String = "Launch", onActivated: () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentOnActivated by rememberUpdatedState(onActivated)
    var on by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed || on) 0.97f else 1f, label = "primeScale")

    fun activate() {
        if (on) return
        on = true
        SoundFx.play("prime")
        scope.launch {
            delay(250)
            currentOnActivated()
            delay(600)
            on = false
        }
    }

    Box(
        modifier = modifier.fillMaxWidth().height(58.dp)
            .scale(scale)
            .neonGlow(
                color = Red,
                radius = if (on) 24.dp else 12.dp,
                alpha = if (on) 0.60f else 0.28f,
                shape = CircleShape
            )
            .clip(CircleShape)
            .background(
                if (on) Brush.linearGradient(listOf(Color(0xFFFF5A72), Color(0xFFE0203F)))
                else Brush.verticalGradient(listOf(Color(0xFF261319), Color(0xFF140A0D)))
            )
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(Color(0xFFFF7A8E), Red, Color(0xFF8A1428))),
                CircleShape
            )
            .clickable(interactionSource = interaction, indication = null) { activate() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label.uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 15.sp,
            letterSpacing = 3.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(if (on) 0.7f else 0.95f)
        )
    }
}
