package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.TerminalLine
import com.example.ui.theme.MonoFontFamily

/**
 * Terminal ringkas untuk beranda: judul kecil, area output yang lega, dan satu baris input.
 * Terminal lengkap (perintah cepat, salin, dll.) tetap ada di TerminalScreen.
 */
@Composable
fun HomeTerminal(
    terminalLines: List<TerminalLine>,
    isExecuting: Boolean,
    lastExitCode: Int?,
    isReady: Boolean,
    fontSizeSp: Int,
    onRunCommand: (String) -> Unit,
    onStopExecution: () -> Unit,
    onClearTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(terminalLines.size) {
        if (terminalLines.isNotEmpty()) listState.scrollToItem(terminalLines.lastIndex)
    }

    fun submit() {
        val cmd = input.trim()
        if (cmd.isNotEmpty() && !isExecuting) {
            input = ""
            onRunCommand(cmd)
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Terminal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (lastExitCode != null && !isExecuting) {
                    Text(
                        text = "exit $lastExitCode",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lastExitCode == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
            IconButton(onClick = onClearTerminal, modifier = Modifier.size(32.dp).testTag("clear_terminal_button")) {
                Icon(Icons.Filled.CleaningServices, contentDescription = "Bersihkan terminal", modifier = Modifier.size(18.dp))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        ) {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(terminalLines, key = { it.id }) { line ->
                        val color = when (line.kind) {
                            TerminalLine.Kind.COMMAND -> MaterialTheme.colorScheme.primary
                            TerminalLine.Kind.STDOUT -> MaterialTheme.colorScheme.onBackground
                            TerminalLine.Kind.STDERR -> MaterialTheme.colorScheme.error
                            TerminalLine.Kind.INFO -> MaterialTheme.colorScheme.secondary
                        }
                        Text(
                            text = line.text,
                            style = TextStyle(
                                fontFamily = MonoFontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp + 4).sp,
                                color = color
                            )
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = {
                    Text(
                        if (isReady) "ketik perintah…" else "Aktifkan Shizuku dulu…",
                        style = TextStyle(fontFamily = MonoFontFamily, fontSize = 13.sp)
                    )
                },
                textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 13.sp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier.weight(1f).testTag("terminal_command_input")
            )
            IconButton(
                onClick = { if (isExecuting) onStopExecution() else submit() },
                enabled = isExecuting || input.isNotBlank(),
                modifier = Modifier.testTag(if (isExecuting) "stop_execution_button" else "send_command_button")
            ) {
                Icon(
                    imageVector = if (isExecuting) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (isExecuting) "Hentikan" else "Kirim perintah",
                    tint = if (isExecuting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
