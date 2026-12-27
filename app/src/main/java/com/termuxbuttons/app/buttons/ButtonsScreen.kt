package com.termuxbuttons.app.buttons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.util.UUID

/**
 * Aba Botoes: atalhos programaveis.
 * Toque = vai para o Terminal e executa o comando do botao.
 * Segurar = menu (editar, duplicar, copiar, excluir).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ButtonsScreen(
    store: ButtonsStore,
    onRunButton: (ActionButton) -> Unit,
    showMessage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<ActionButton?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var confirmRun by remember { mutableStateOf<ActionButton?>(null) }
    var optionsFor by remember { mutableStateOf<ActionButton?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val clipboard = LocalClipboardManager.current

    val filtered = remember(store.buttons, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) store.buttons
        else store.buttons.filter {
            it.name.lowercase().contains(q) || it.command.lowercase().contains(q)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${store.buttons.size} botões",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Toque para executar no terminal • segure para editar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Filled.Search, contentDescription = "Buscar botão")
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Mais opções")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Exportar (copiar JSON)") },
                            onClick = {
                                menuExpanded = false
                                clipboard.setText(AnnotatedString(ButtonsStore.toJson(store.buttons)))
                                showMessage("Botões copiados como JSON (${store.buttons.size} itens)")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Importar do JSON") },
                            onClick = { menuExpanded = false; showImport = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Restaurar botões padrão") },
                            onClick = { menuExpanded = false; confirmReset = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Apagar todos os botões") },
                            onClick = { menuExpanded = false; confirmClearAll = true }
                        )
                    }
                }
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    placeholder = { Text("Buscar por nome ou comando...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge
                )
            }

            if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(if (store.buttons.isEmpty()) "▶" else "🔍", style = MaterialTheme.typography.displayMedium)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (store.buttons.isEmpty()) "Nenhum botão ainda" else "Nada por aqui",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (store.buttons.isEmpty())
                            "Crie seu primeiro botão: ele abre o terminal e executa o comando sozinho."
                        else "Nenhum botão corresponde à busca.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (store.buttons.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { editorTarget = null; showEditor = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Criar botão")
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { button ->
                        ActionButtonCard(
                            button = button,
                            onClick = {
                                if (button.confirmBeforeRun) confirmRun = button
                                else onRunButton(button)
                            },
                            onLongClick = { optionsFor = button },
                            onMenuClick = { optionsFor = button }
                        )
                    }
                    // espaco extra no fim para o FAB nao cobrir o ultimo item
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                        Spacer(Modifier.height(88.dp))
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { editorTarget = null; showEditor = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Novo botão") }
        )
    }

    if (showEditor) {
        ButtonEditorDialog(
            initial = editorTarget,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                val current = store.buttons.toMutableList()
                val idx = current.indexOfFirst { it.id == saved.id }
                if (idx >= 0) current[idx] = saved else current.add(0, saved)
                store.update(current)
                showEditor = false
                showMessage("Botão \"${saved.name}\" salvo")
            }
        )
    }

    confirmRun?.let { btn ->
        AlertDialog(
            onDismissRequest = { confirmRun = null },
            title = { Text("Executar \"${btn.name}\"?") },
            text = {
                Column {
                    Text("O comando abaixo sera executado no terminal:")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = btn.command,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    confirmRun = null
                    onRunButton(btn)
                }) { Text("Executar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRun = null }) { Text("Cancelar") }
            }
        )
    }

    optionsFor?.let { btn ->
        Dialog(onDismissRequest = { optionsFor = null }) {
            Card(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(btn.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        btn.command,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(12.dp))
                    OptionRow(Icons.Filled.PlayArrow, "Executar agora") {
                        optionsFor = null
                        if (btn.confirmBeforeRun) confirmRun = btn else onRunButton(btn)
                    }
                    OptionRow(Icons.Filled.Edit, "Editar") {
                        editorTarget = btn
                        optionsFor = null
                        showEditor = true
                    }
                    OptionRow(Icons.Filled.ContentCopy, "Copiar comando") {
                        clipboard.setText(AnnotatedString(btn.command))
                        optionsFor = null
                        showMessage("Comando copiado")
                    }
                    OptionRow(Icons.Filled.Add, "Duplicar") {
                        val copy = btn.copy(id = UUID.randomUUID().toString(), name = btn.name + " (copia)")
                        val list = store.buttons.toMutableList()
                        val idx = list.indexOfFirst { it.id == btn.id }
                        list.add(if (idx >= 0) idx + 1 else list.size, copy)
                        store.update(list)
                        optionsFor = null
                        showMessage("Botão duplicado")
                    }
                    OptionRow(Icons.Filled.Delete, "Excluir", destructive = true) {
                        store.update(store.buttons.filter { it.id != btn.id })
                        optionsFor = null
                        showMessage("Botão \"${btn.name}\" excluído")
                    }
                }
            }
        }
    }

    if (showImport) {
        var importText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Importar botões") },
            text = {
                Column {
                    Text("Cole o JSON exportado (lista de botões). Eles serao adicionados aos atuais.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        placeholder = { Text("[{\"name\": \"...\", \"command\": \"...\"}]") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        val imported = ButtonsStore.fromJson(importText)
                        if (imported.isEmpty()) {
                            showMessage("Nenhum botão valido encontrado no JSON")
                        } else {
                            val fresh = imported.map { it.copy(id = UUID.randomUUID().toString()) }
                            store.update(store.buttons + fresh)
                            showMessage("${fresh.size} botões importados")
                            showImport = false
                        }
                    } catch (_: Exception) {
                        showMessage("JSON invalido. Confira o texto colado.")
                    }
                }) { Text("Importar") }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) { Text("Cancelar") }
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Restaurar padrões?") },
            text = { Text("Seus botões atuais serao substituidos pelos 10 botoes padrao.") },
            confirmButton = {
                Button(onClick = {
                    store.resetToDefaults()
                    confirmReset = false
                    showMessage("Botões padrão restaurados")
                }) { Text("Restaurar") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Apagar todos os botões?") },
            text = { Text("Esta ação remove todos os ${store.buttons.size} botões. Dá para restaurar pelos padrões depois.") },
            confirmButton = {
                Button(onClick = {
                    store.update(emptyList())
                    confirmClearAll = false
                    showMessage("Todos os botões foram apagados")
                }) { Text("Apagar tudo", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun OptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.size(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ActionButtonCard(
    button: ActionButton,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val accent = Color(button.color)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.16f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(button.icon, style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onMenuClick, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Opções do botão",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                button.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                button.command.replace("\n", " ⏎ "),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (button.confirmBeforeRun) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "pergunta antes de executar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ButtonEditorDialog(
    initial: ActionButton?,
    onDismiss: () -> Unit,
    onSave: (ActionButton) -> Unit
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var command by remember(initial?.id) { mutableStateOf(initial?.command ?: "") }
    var icon by remember(initial?.id) { mutableStateOf(initial?.icon ?: "▶") }
    var color by remember(initial?.id) { mutableStateOf(initial?.color ?: ButtonsStore.PALETTE[0].second) }
    var confirm by remember(initial?.id) { mutableStateOf(initial?.confirmBeforeRun ?: false) }
    var newline by remember(initial?.id) { mutableStateOf(initial?.addNewline ?: true) }

    val valid = name.isNotBlank() && command.isNotBlank()

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (initial == null) "Novo botão" else "Editar botão",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ao tocar, o app vai para o terminal e executa o comando.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do botão") },
                    placeholder = { Text("Ex.: Entrar no /sdcard") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.large
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("Comando") },
                    placeholder = { Text("Ex.: cd /sdcard && ls -la") },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    shape = MaterialTheme.shapes.large
                )
                Spacer(Modifier.height(16.dp))
                Text("Ícone", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ButtonsStore.EMOJI_CHOICES.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { emoji ->
                            val selected = emoji == icon
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .then(
                                        if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { icon = emoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Cor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ButtonsStore.PALETTE.forEach { (label, argb) ->
                        val selected = argb == color
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { color = argb }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Confirmar antes de executar", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Mostra o comando e pede confirmação",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = confirm, onCheckedChange = { confirm = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Adicionar Enter no final", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Executa na hora (sem Enter, só digita no terminal)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = newline, onCheckedChange = { newline = it })
                }
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                ActionButton(
                                    id = initial?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    command = command.trimEnd('\n', '\r'),
                                    icon = icon,
                                    color = color,
                                    confirmBeforeRun = confirm,
                                    addNewline = newline
                                )
                            )
                        },
                        enabled = valid
                    ) { Text("Salvar botão") }
                }
            }
        }
    }
}
