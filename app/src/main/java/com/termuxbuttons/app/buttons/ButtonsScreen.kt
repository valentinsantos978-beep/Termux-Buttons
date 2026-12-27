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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.util.UUID

/** Catalogo de icones Material disponiveis para os botoes (chave -> vetor). */
val BUTTON_ICONS: List<Pair<String, ImageVector>> = listOf(
    "play" to Icons.Filled.PlayArrow,
    "terminal" to Icons.Filled.Terminal,
    "folder" to Icons.Filled.Folder,
    "folder_open" to Icons.Filled.FolderOpen,
    "home" to Icons.Filled.Home,
    "refresh" to Icons.Filled.Refresh,
    "settings" to Icons.Filled.Settings,
    "search" to Icons.Filled.Search,
    "star" to Icons.Filled.Star,
    "build" to Icons.Filled.Build,
    "download" to Icons.Filled.Download,
    "upload" to Icons.Filled.FileUpload,
    "delete" to Icons.Filled.Delete,
    "clear_all" to Icons.Filled.DeleteSweep,
    "edit" to Icons.Filled.Edit,
    "share" to Icons.Filled.Share,
    "info" to Icons.Filled.Info,
    "warning" to Icons.Filled.Warning,
    "check" to Icons.Filled.CheckCircle,
    "add" to Icons.Filled.Add,
    "apps" to Icons.Filled.Apps,
    "list" to Icons.Filled.List,
    "storage" to Icons.Filled.Storage,
    "code" to Icons.Filled.Code,
    "description" to Icons.Filled.Description,
    "image" to Icons.Filled.Image,
    "movie" to Icons.Filled.Movie,
    "music" to Icons.Filled.MusicNote,
    "archive" to Icons.Filled.Archive,
    "lock" to Icons.Filled.Lock,
    "favorite" to Icons.Filled.Favorite,
    "notifications" to Icons.Filled.Notifications,
    "send" to Icons.Filled.Send,
    "power" to Icons.Filled.PowerSettingsNew,
    "public" to Icons.Filled.Public,
    "android" to Icons.Filled.Android,
    "person" to Icons.Filled.Person,
    "date" to Icons.Filled.DateRange,
    "location" to Icons.Filled.LocationOn,
    "face" to Icons.Filled.Face,
    "thumb" to Icons.Filled.ThumbUp,
    "camera" to Icons.Filled.CameraAlt
)

private val ICON_MAP: Map<String, ImageVector> = BUTTON_ICONS.toMap()

fun iconForKey(key: String): ImageVector = ICON_MAP[key] ?: Icons.Filled.PlayArrow

/**
 * Aba Botoes: atalhos programaveis organizados em pastas.
 * Toque = vai para o Terminal e executa. Segurar = menu do botao/pasta.
 */
@Composable
fun ButtonsScreen(
    store: ButtonsStore,
    onRunButton: (ActionButton) -> Unit,
    showMessage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) } // null = Todos
    var editorTarget by remember { mutableStateOf<ActionButton?>(null) }
    var editorFolderHint by remember { mutableStateOf(ButtonsStore.GERAL) }
    var showEditor by remember { mutableStateOf(false) }
    var confirmRun by remember { mutableStateOf<ActionButton?>(null) }
    var optionsFor by remember { mutableStateOf<ActionButton?>(null) }
    var moveFor by remember { mutableStateOf<ActionButton?>(null) }
    var folderOptionsFor by remember { mutableStateOf<String?>(null) }
    var renameFolderFor by remember { mutableStateOf<String?>(null) }
    var deleteFolderFor by remember { mutableStateOf<String?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val clipboard = LocalClipboardManager.current

    val folderNames = remember(store.folders, store.buttons) { store.allFolderNames() }

    val filtered = remember(store.buttons, searchQuery, selectedFolder) {
        val q = searchQuery.trim().lowercase()
        store.buttons.filter { btn ->
            (selectedFolder == null || btn.folder == selectedFolder) &&
                (q.isEmpty() || btn.name.lowercase().contains(q) || btn.command.lowercase().contains(q))
        }
    }

    fun openEditor(target: ActionButton?, folderHint: String) {
        editorTarget = target
        editorFolderHint = target?.folder ?: folderHint
        showEditor = true
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${store.buttons.size} botões • ${folderNames.size} pastas",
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
                            text = { Text("Nova pasta") },
                            onClick = { menuExpanded = false; showCreateFolder = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Exportar (copiar JSON)") },
                            onClick = {
                                menuExpanded = false
                                clipboard.setText(AnnotatedString(ButtonsStore.toJson(store.buttons, store.folders)))
                                showMessage("Botões copiados como JSON (${store.buttons.size} itens, ${store.folders.size} pastas)")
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

            // ---------------- pastas (chips) ----------------
            LazyRow(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FolderChip(
                        label = "Todos",
                        icon = Icons.Filled.Apps,
                        count = store.buttons.size,
                        selected = selectedFolder == null,
                        onClick = { selectedFolder = null },
                        onLongClick = null
                    )
                }
                items(folderNames, key = { "folder-$it" }) { folder ->
                    val count = store.buttons.count { it.folder == folder }
                    FolderChip(
                        label = folder,
                        icon = Icons.Filled.Folder,
                        count = count,
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        onLongClick = { folderOptionsFor = folder }
                    )
                }
                item {
                    NewFolderChip(onClick = { showCreateFolder = true })
                }
            }

            if (selectedFolder != null) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        selectedFolder!!,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${store.buttons.count { it.folder == selectedFolder }} botões",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { folderOptionsFor = selectedFolder }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opções da pasta")
                    }
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        if (store.buttons.isEmpty()) Icons.Filled.Apps
                        else if (searchQuery.isNotBlank()) Icons.Filled.Search
                        else Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            store.buttons.isEmpty() -> "Nenhum botão ainda"
                            searchQuery.isNotBlank() -> "Nada por aqui"
                            selectedFolder != null -> "Pasta vazia"
                            else -> "Nada por aqui"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        when {
                            store.buttons.isEmpty() -> "Crie pastas para organizar e botões que executam comandos no terminal com um toque."
                            searchQuery.isNotBlank() -> "Nenhum botão corresponde à busca."
                            selectedFolder != null -> "Esta pasta ainda não tem botões. Crie um aqui."
                            else -> "Nenhum botão aqui."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openEditor(null, selectedFolder ?: ButtonsStore.GERAL) }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedFolder != null) "Novo botão aqui" else "Criar botão")
                        }
                        if (store.buttons.isEmpty()) {
                            TextButton(onClick = { showCreateFolder = true }) {
                                Icon(Icons.Filled.Folder, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Nova pasta")
                            }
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
                            showFolder = selectedFolder == null,
                            onClick = {
                                if (button.confirmBeforeRun) confirmRun = button
                                else onRunButton(button)
                            },
                            onLongClick = { optionsFor = button },
                            onMenuClick = { optionsFor = button }
                        )
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                        Spacer(Modifier.height(88.dp))
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { openEditor(null, selectedFolder ?: ButtonsStore.GERAL) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Novo botão") }
        )
    }

    // ---------------- dialogs ----------------

    if (showEditor) {
        ButtonEditorDialog(
            initial = editorTarget,
            initialFolder = editorFolderHint,
            folderNames = folderNames,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                var toSave = saved
                val existing = folderNames.firstOrNull { it.equals(toSave.folder, ignoreCase = true) }
                if (existing != null) {
                    toSave = toSave.copy(folder = existing)
                } else {
                    // pasta nova digitada no editor
                    store.addFolder(toSave.folder)
                }
                val current = store.buttons.toMutableList()
                val idx = current.indexOfFirst { it.id == toSave.id }
                if (idx >= 0) current[idx] = toSave else current.add(0, toSave)
                store.update(current)
                showEditor = false
                showMessage("Botão \"${toSave.name}\" salvo na pasta ${toSave.folder}")
            }
        )
    }

    if (showCreateFolder) {
        FolderNameDialog(
            title = "Nova pasta",
            initial = "",
            existingNames = folderNames,
            confirmLabel = "Criar pasta",
            onDismiss = { showCreateFolder = false },
            onConfirm = { name ->
                if (store.addFolder(name)) {
                    showMessage("Pasta \"$name\" criada")
                    selectedFolder = name
                    true
                } else {
                    showMessage("Não consegui criar essa pasta (nome invalido ou duplicado)")
                    false
                }
            }
        )
    }

    renameFolderFor?.let { folder ->
        FolderNameDialog(
            title = "Renomear pasta",
            initial = folder,
            existingNames = folderNames.filter { !it.equals(folder, ignoreCase = true) },
            confirmLabel = "Renomear",
            onDismiss = { renameFolderFor = null },
            onConfirm = { name ->
                if (store.renameFolder(folder, name)) {
                    if (selectedFolder.equals(folder, ignoreCase = true)) selectedFolder = name
                    renameFolderFor = null
                    showMessage("Pasta renomeada para \"$name\"")
                    true
                } else {
                    showMessage("Não consegui renomear (nome invalido ou duplicado)")
                    false
                }
            }
        )
    }

    deleteFolderFor?.let { folder ->
        AlertDialog(
            onDismissRequest = { deleteFolderFor = null },
            title = { Text("Excluir pasta \"$folder\"?") },
            text = {
                Text("A pasta sera apagada e os ${store.buttons.count { it.folder == folder }} botões dela voltam para a pasta Geral. Os botões não são apagados.")
            },
            confirmButton = {
                Button(onClick = {
                    if (store.deleteFolder(folder)) {
                        if (selectedFolder.equals(folder, ignoreCase = true)) selectedFolder = null
                        showMessage("Pasta \"$folder\" excluida; botões movidos para Geral")
                    }
                    deleteFolderFor = null
                }) { Text("Excluir pasta", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderFor = null }) { Text("Cancelar") }
            }
        )
    }

    folderOptionsFor?.let { folder ->
        Dialog(onDismissRequest = { folderOptionsFor = null }) {
            Card(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(folder, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${store.buttons.count { it.folder == folder }} botões nesta pasta",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OptionRow(Icons.Filled.Add, "Novo botão nesta pasta") {
                        folderOptionsFor = null
                        openEditor(null, folder)
                    }
                    OptionRow(Icons.Filled.PlayArrow, "Abrir pasta") {
                        folderOptionsFor = null
                        selectedFolder = folder
                    }
                    if (folder != ButtonsStore.GERAL) {
                        OptionRow(Icons.Filled.Edit, "Renomear pasta") {
                            folderOptionsFor = null
                            renameFolderFor = folder
                        }
                        OptionRow(Icons.Filled.Delete, "Excluir pasta", destructive = true) {
                            folderOptionsFor = null
                            deleteFolderFor = folder
                        }
                    }
                }
            }
        }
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
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Pasta: ${btn.folder}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Color(btn.color)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(iconForKey(btn.icon), contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(btn.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "Pasta: ${btn.folder}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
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
                        optionsFor = null
                        openEditor(btn, btn.folder)
                    }
                    OptionRow(Icons.Filled.Folder, "Mover para outra pasta") {
                        optionsFor = null
                        moveFor = btn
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
                        showMessage("Botão duplicado na pasta ${copy.folder}")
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

    moveFor?.let { btn ->
        AlertDialog(
            onDismissRequest = { moveFor = null },
            title = { Text("Mover \"${btn.name}\" para...") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    folderNames.forEach { folder ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    store.update(
                                        store.buttons.map {
                                            if (it.id == btn.id) it.copy(folder = folder) else it
                                        }
                                    )
                                    moveFor = null
                                    showMessage("\"${btn.name}\" movido para a pasta $folder")
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = btn.folder == folder, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(folder, style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${store.buttons.count { it.folder == folder }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveFor = null }) { Text("Cancelar") }
            }
        )
    }

    if (showImport) {
        var importText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Importar botões") },
            text = {
                Column {
                    Text("Cole o JSON exportado (com pastas). Pasta e botões serao adicionados aos atuais.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        placeholder = { Text("{\"folders\": [...], \"buttons\": [...]}") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        val parsed = ButtonsStore.fromJson(importText)
                        if (parsed.buttons.isEmpty()) {
                            showMessage("Nenhum botão valido encontrado no JSON")
                        } else {
                            for (f in parsed.folders) store.addFolder(f)
                            val fresh = parsed.buttons.map { btn ->
                                val folder = store.allFolderNames()
                                    .firstOrNull { it.equals(btn.folder, ignoreCase = true) }
                                    ?: run {
                                        store.addFolder(btn.folder)
                                        btn.folder
                                    }
                                btn.copy(id = UUID.randomUUID().toString(), folder = folder)
                            }
                            store.update(store.buttons + fresh)
                            showMessage("${fresh.size} botões importados com suas pastas")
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
            text = { Text("Seus botões e pastas atuais serao substituidos pelos padrões (Sistema, Arquivos, Terminal e Rede).") },
            confirmButton = {
                Button(onClick = {
                    store.resetToDefaults()
                    selectedFolder = null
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
            text = { Text("Esta ação remove todos os ${store.buttons.size} botões, mas mantem as pastas. Dá para restaurar pelos padrões depois.") },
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(
    label: String,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(6.dp))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NewFolderChip(onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Nova pasta",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "Nova pasta",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun OptionRow(
    icon: ImageVector,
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
        Spacer(Modifier.width(16.dp))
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
    showFolder: Boolean,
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
                    Icon(
                        iconForKey(button.icon),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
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
                button.command.replace("\n", " / "),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showFolder) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        button.folder,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                }
                if (button.confirmBeforeRun) {
                    Text(
                        "pergunta antes de executar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    initial: String,
    existingNames: List<String>,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean
) {
    var name by remember(title, initial) { mutableStateOf(initial) }
    var errorText by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    "As pastas organizam seus botões. Voce pode criar quantas quiser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = { Text("Nome da pasta") },
                    placeholder = { Text("Ex.: Projetos, Servidor, Jogos") },
                    isError = errorText != null,
                    supportingText = {
                        if (errorText != null) {
                            Text(errorText!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val clean = ButtonsStore.cleanFolderName(name)
                when {
                    clean == null -> errorText = "Nome invalido (use de 1 a 30 letras, sem barra)"
                    existingNames.any { it.equals(clean, ignoreCase = true) } ->
                        errorText = "Ja existe uma pasta com esse nome"
                    onConfirm(clean) -> onDismiss()
                    else -> errorText = "Não consegui salvar essa pasta"
                }
            }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun ButtonEditorDialog(
    initial: ActionButton?,
    initialFolder: String,
    folderNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (ActionButton) -> Unit
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var command by remember(initial?.id) { mutableStateOf(initial?.command ?: "") }
    var icon by remember(initial?.id) { mutableStateOf(initial?.icon?.takeIf { ICON_MAP.containsKey(it) } ?: "play") }
    var color by remember(initial?.id) { mutableStateOf(initial?.color ?: ButtonsStore.PALETTE[0].second) }
    var confirm by remember(initial?.id) { mutableStateOf(initial?.confirmBeforeRun ?: false) }
    var newline by remember(initial?.id) { mutableStateOf(initial?.addNewline ?: true) }
    var folder by remember(initial?.id, initialFolder) {
        mutableStateOf(initial?.folder ?: initialFolder.ifBlank { ButtonsStore.GERAL })
    }
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val valid = name.isNotBlank() && command.isNotBlank()
    val accent = Color(color)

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
                Spacer(Modifier.height(14.dp))

                // pre-visualizacao ao vivo
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(iconForKey(icon), contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                name.ifBlank { "Nome do botão" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                command.replace("\n", " / ").ifBlank { "comando..." },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (showNewFolder && newFolderName.isNotBlank()) ButtonsStore.cleanFolderName(newFolderName) ?: folder
                            else folder,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

                Text("Pasta", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folderNames, key = { "ed-$it" }) { f ->
                        val selected = !showNewFolder && folder == f
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.clickable {
                                folder = f
                                showNewFolder = false
                            }
                        ) {
                            Row(
                                Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    f,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = if (showNewFolder) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.clickable { showNewFolder = !showNewFolder }
                        ) {
                            Row(
                                Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Nova pasta",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Nova pasta", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (showNewFolder) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Nome da nova pasta") },
                        placeholder = { Text("Ex.: Projetos") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(16.dp))

                Text("Ícone", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                BUTTON_ICONS.chunked(6).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        rowItems.forEach { (key, vector) ->
                            val selected = key == icon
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
                                    .clickable { icon = key },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    vector,
                                    contentDescription = key,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Cor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ButtonsStore.PALETTE.forEach { (_, argb) ->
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
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val targetFolder = if (showNewFolder) {
                                ButtonsStore.cleanFolderName(newFolderName) ?: folder
                            } else folder
                            onSave(
                                ActionButton(
                                    id = initial?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    command = command.trimEnd('\n', '\r'),
                                    icon = icon,
                                    color = color,
                                    confirmBeforeRun = confirm,
                                    addNewline = newline,
                                    folder = targetFolder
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
