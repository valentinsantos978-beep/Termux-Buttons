package com.termuxbuttons.app.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Aba Terminal: view VT real sobre o PTY, teclas extras, instalacao da distro.
 */
@Composable
fun TerminalScreen(
    session: ShellSession,
    fontSizeSp: Float,
    onFontSizeChange: (Float) -> Unit,
    showExtraKeys: Boolean,
    showMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var selectedText by remember { mutableStateOf<String?>(null) }
    var ctrlOn by remember { mutableStateOf(false) }
    var altOn by remember { mutableStateOf(false) }
    var distroReady by remember { mutableStateOf(DistroManager.isInstalled(context)) }
    var installing by remember { mutableStateOf(false) }
    var installMessage by remember { mutableStateOf("") }

    val terminalView = remember {
        TerminalView(context, session.emulator).apply {
            inputListener = { bytes -> session.write(bytes) }
            onTap = { showSoftKeyboard() }
            onSelectionChanged = { selectedText = it }
            onGeometryChanged = { cols, rows -> session.resize(cols, rows) }
            onModifiersCleared = {
                ctrlOn = false
                altOn = false
            }
        }
    }
    // novos bytes vindos do shell invalidam o desenho (thread-safe via post)
    LaunchedEffect(terminalView) {
        session.emulator.onDataChanged = { terminalView.postInvalidate() }
    }

    fun ensureDistroAndStart() {
        if (installing) return
        installing = true
        installMessage = "Preparando a mini-distro..."
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                DistroManager.ensureInstalled(context) { msg -> installMessage = msg }
            }
            distroReady = ok
            installing = false
            if (ok) {
                withContext(Dispatchers.IO) { session.start() }
                showMessage("Mini-distro pronta. Bom terminal!")
            } else {
                showMessage("Nao foi possivel instalar a distro completa; usando o shell do Android.")
                withContext(Dispatchers.IO) { session.start() }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!session.running) ensureDistroAndStart()
        else distroReady = DistroManager.isInstalled(context)
    }

    fun sendWithAltPrefix(text: String) {
        val prefix = if (altOn) "\u001B" else ""
        session.writeText(prefix + text)
        if (altOn) altOn = false
        terminalView.scrollToBottom()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        // ---------------- barra de status ----------------
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (session.running) Color(0xFF22C55E) else Color(0xFFEF4444))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            installing -> "Instalando a mini-distro..."
                            session.running && distroReady -> "Mini-distro ativa • BusyBox sh"
                            session.running -> "Shell do Android ativo"
                            else -> "Sessão encerrada"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = when {
                            installing -> installMessage.ifEmpty { "Aguarde..." }
                            session.running -> "HOME e PREFIX dentro do app • digite pkg help"
                            session.loadError != null -> session.loadError ?: ""
                            else -> "Toque em reiniciar para abrir outro terminal"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (!distroReady && !installing) {
                    TextButton(onClick = { ensureDistroAndStart() }) { Text("Instalar distro") }
                }
                IconButton(onClick = {
                    scope.launch(Dispatchers.IO) { session.restart() }
                    showMessage("Terminal reiniciado")
                }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reiniciar sessão")
                }
                IconButton(onClick = {
                    session.clearScreen()
                    terminalView.scrollToBottom()
                }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Limpar tela")
                }
                IconButton(onClick = {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (clip.isNullOrEmpty()) {
                        showMessage("Area de transferência vazia")
                    } else {
                        terminalView.pasteText(clip)
                        showMessage("Texto colado no terminal")
                    }
                }) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Colar")
                }
                IconButton(onClick = { terminalView.showSoftKeyboard() }) {
                    Icon(Icons.Filled.Keyboard, contentDescription = "Abrir teclado")
                }
            }
        }

        // ---------------- selecao ----------------
        if (!selectedText.isNullOrEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedText!!.replace("\n", " ⏎ "),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(selectedText!!))
                        showMessage("Texto copiado (${selectedText!!.length} caracteres)")
                        terminalView.clearSelection()
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copiar")
                    }
                    IconButton(onClick = { terminalView.clearSelection() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar seleção")
                    }
                }
            }
        }

        // ---------------- teclas extras ----------------
        if (showExtraKeys) {
            Spacer(Modifier.height(8.dp))
            ExtraKeysRow(
                ctrlOn = ctrlOn,
                altOn = altOn,
                onToggleCtrl = { ctrlOn = !ctrlOn },
                onToggleAlt = { altOn = !altOn },
                onSend = { sendWithAltPrefix(it) },
                onSendCtrlC = {
                    session.write(byteArrayOf(0x03))
                    ctrlOn = false; altOn = false
                }
            )
        }

        Spacer(Modifier.height(8.dp))

        // ---------------- terminal ----------------
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Color(TerminalView.COLOR_BG))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge)
        ) {
            AndroidView(
                factory = { terminalView },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.ctrlActive = ctrlOn
                    view.altActive = altOn
                    view.setFontSizeSp(fontSizeSp)
                }
            )

            if (installing) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(installMessage.ifEmpty { "Instalando..." })
                            Text(
                                "Extraindo o BusyBox e montando a mini-distro",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (!session.running) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🔌", style = MaterialTheme.typography.displaySmall)
                            Spacer(Modifier.height(8.dp))
                            Text("Sessão encerrada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (session.exitCode != null) {
                                Text(
                                    "O shell saiu com código ${session.exitCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!session.loadError.isNullOrEmpty()) {
                                Text(
                                    session.loadError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                scope.launch(Dispatchers.IO) { session.restart() }
                            }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Abrir novo terminal")
                            }
                        }
                    }
                }
            }
        }

        // ---------------- rodape: fonte ----------------
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Arraste p/ rolar • segure p/ selecionar • pinça muda a fonte",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onFontSizeChange(fontSizeSp - 1f) }) {
                Text("A-", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { onFontSizeChange(fontSizeSp + 1f) }) {
                Text("A+", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ExtraKeysRow(
    ctrlOn: Boolean,
    altOn: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onSend: (String) -> Unit,
    onSendCtrlC: () -> Unit
) {
    data class Key(val label: String, val action: () -> Unit)

    val keys = listOf(
        Key("esc") { onSend("\u001B") },
        Key("tab") { onSend("\t") },
        Key("↑") { onSend("\u001B[A") },
        Key("↓") { onSend("\u001B[B") },
        Key("→") { onSend("\u001B[C") },
        Key("←") { onSend("\u001B[D") },
        Key("PgUp") { onSend("\u001B[5~") },
        Key("PgDn") { onSend("\u001B[6~") },
        Key("Home") { onSend("\u001B[H") },
        Key("End") { onSend("\u001B[F") },
        Key("|") { onSend("|") },
        Key("/") { onSend("/") },
        Key("~") { onSend("~") },
        Key("-") { onSend("-") },
        Key("_") { onSend("_") },
        Key("$") { onSend("$") },
        Key("*") { onSend("*") },
        Key("&") { onSend("&") },
        Key(";") { onSend(";") },
        Key(":") { onSend(":") },
        Key("'") { onSend("'") },
        Key("\"") { onSend("\"") },
        Key("\\") { onSend("\\") },
        Key("<") { onSend("<") },
        Key(">") { onSend(">") },
        Key("?") { onSend("?") },
        Key("!") { onSend("!") },
        Key("#") { onSend("#") },
        Key("@") { onSend("@") },
        Key("^") { onSend("^") },
        Key("=") { onSend("=") },
        Key("+") { onSend("+") },
        Key(".") { onSend(".") },
        Key(",") { onSend(",") },
        Key("%") { onSend("%") }
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            ToggleKeyChip(label = "Ctrl", selected = ctrlOn, onClick = onToggleCtrl)
        }
        item {
            ToggleKeyChip(label = "Alt", selected = altOn, onClick = onToggleAlt)
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                modifier = Modifier.clickable(onClick = onSendCtrlC)
            ) {
                Text(
                    "Ctrl+C",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        items(keys) { key ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable(onClick = key.action)
            ) {
                Text(
                    key.label,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}


@Composable
private fun ToggleKeyChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
