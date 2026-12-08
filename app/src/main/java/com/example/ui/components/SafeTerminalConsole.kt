package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.shell.SafeShellExecutor

@Composable
fun SafeTerminalConsole(
    executor: SafeShellExecutor,
    modifier: Modifier = Modifier
) {
    val logs by executor.terminalLogs.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    LaunchedEffect(logs) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .background(Color(0xFF0D1117), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .verticalScroll(scrollState)
    ) {
        Text(
            text = logs.ifEmpty { "Ready. Menunggu eksekusi modul..." },
            color = Color(0xFF58A6FF),
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}
