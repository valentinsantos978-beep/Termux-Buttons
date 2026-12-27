package com.termuxbuttons.app.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.termuxbuttons.app.terminal.DistroManager
import com.termuxbuttons.app.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Area de transferencia de arquivos (copiar/recortar) compartilhada entre telas. */
class FileClipboardState {
    var files by mutableStateOf<List<File>>(emptyList())
        private set
    var cut by mutableStateOf(false)
        private set

    val isNotEmpty: Boolean get() = files.isNotEmpty()

    fun set(newFiles: List<File>, cut: Boolean) {
        files = newFiles
        this.cut = cut
    }

    fun clear() {
        files = emptyList()
        cut = false
    }
}

private enum class PasteMode { OVERWRITE, AUTO_RENAME }

private data class PendingPaste(
    val files: List<File>,
    val cut: Boolean,
    val dest: File,
    val conflicts: List<File>
)

private fun defaultStartDir(context: Context): File {
    val sdcard = File("/sdcard")
    return if (sdcard.canRead()) sdcard else DistroManager.homeDir(context)
}

/**
 * Explorador de arquivos estilo ZArchiver: navega, seleciona varios,
 * copia/recorta/cola, renomeia, apaga, compacta/extrai, compartilha
 * e manda qualquer caminho direto para o terminal.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileExplorerScreen(
    clipboardState: FileClipboardState,
    onOpenInTerminal: (command: String) -> Unit,
    onSelectionCountChange: (Int) -> Unit,
    onCurrentPathChange: (String) -> Unit,
    showMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemClipboard = LocalClipboardManager.current
    val prefs = remember { context.getSharedPreferences("explorer", Context.MODE_PRIVATE) }

    var currentDir by remember {
        mutableStateOf(
            prefs.getString("last_path", null)?.let { File(it) }?.takeIf { it.isDirectory }
                ?: defaultStartDir(context)
        )
    }
    var historyStack by remember { mutableStateOf<List<File>>(emptyList()) }
    var showHidden by remember {
        mutableStateOf(prefs.getBoolean("show_hidden", false))
    }
    var sortMode by remember {
        mutableStateOf(
            runCatching { FileOps.SortMode.valueOf(prefs.getString("sort", "NAME") ?: "NAME") }
                .getOrDefault(FileOps.SortMode.NAME)
        )
    }
    var gridMode by remember { mutableStateOf(prefs.getBoolean("grid", false)) }

    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    var listing by remember { mutableStateOf<List<FileOps.Item>>(emptyList()) }
    var readable by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableStateOf(0) }

    var menuForItem by remember { mutableStateOf<File?>(null) }
    var toolbarMenuOpen by remember { mutableStateOf(false) }
    var sortDialogOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var deleteTargets by remember { mutableStateOf<List<File>?>(null) }
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var newFileOpen by remember { mutableStateOf(false) }
    var pendingPaste by remember { mutableStateOf<PendingPaste?>(null) }

    // operacao em andamento
    var opRunning by remember { mutableStateOf(false) }
    var opLabel by remember { mutableStateOf("") }
    var opDone by remember { mutableStateOf(0L) }
    var opTotal by remember { mutableStateOf(-1L) }
    var opCancelFlag by remember { mutableStateOf(false) }

    LaunchedEffect(currentDir) {
        prefs.edit().putString("last_path", currentDir.absolutePath).apply()
        onCurrentPathChange(currentDir.absolutePath)
    }
    LaunchedEffect(showHidden, sortMode, gridMode) {
        prefs.edit()
            .putBoolean("show_hidden", showHidden)
            .putString("sort", sortMode.name)
            .putBoolean("grid", gridMode)
            .apply()
    }

    LaunchedEffect(currentDir, showHidden, sortMode, refreshTrigger) {
        val result = withContext(Dispatchers.IO) {
            val files = currentDir.listFiles()
            Pair(files != null, if (files == null) emptyList() else FileOps.list(currentDir, showHidden, sortMode))
        }
        readable = result.first
        listing = result.second
    }

    // ao voltar de Configuracoes (permissao concedida), recarrega
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTrigger++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(selected.size) { onSelectionCountChange(selected.size) }

    fun navigateTo(dir: File) {
        if (dir.absolutePath == currentDir.absolutePath) return
        historyStack = historyStack + currentDir
        currentDir = dir
        selected = emptySet()
        searchActive = false
        searchQuery = ""
    }

    fun refresh() { refreshTrigger++ }

    // ------------------------------------------------------------ operacoes IO

    fun startOp(
        label: String,
        total: Long,
        work: (onProgress: (Long) -> Unit, isCancelled: () -> Boolean) -> Unit,
        successMessage: () -> String
    ) {
        if (opRunning) {
            showMessage("Ja existe uma operacao em andamento")
            return
        }
        opCancelFlag = false
        opDone = 0L
        opTotal = total
        opLabel = label
        opRunning = true
        scope.launch {
            var error: String? = null
            var cancelled = false
            try {
                withContext(Dispatchers.IO) {
                    work(
                        { delta -> opDone += delta },
                        { opCancelFlag }
                    )
                }
            } catch (_: FileOps.CancelledException) {
                cancelled = true
            } catch (e: Exception) {
                error = e.message ?: "erro desconhecido"
            }
            opRunning = false
            refresh()
            when {
                cancelled -> showMessage("Operacao cancelada")
                error != null -> showMessage("Erro: $error")
                else -> showMessage(successMessage())
            }
        }
    }

    fun selectedFiles(): List<File> =
        listing.filter { it.file.absolutePath in selected }.map { it.file }

    fun copyPathsToClipboard(files: List<File>) {
        val text = files.joinToString("\n") { it.absolutePath }
        systemClipboard.setText(AnnotatedString(text))
        showMessage(
            if (files.size == 1) "Caminho copiado: ${files[0].absolutePath}"
            else "${files.size} caminhos copiados"
        )
    }

    fun shareFiles(files: List<File>) {
        try {
            val uris = ArrayList(files.map {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
            })
            val intent = if (files.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = FileOps.mimeFor(files[0])
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Compartilhar"))
        } catch (_: ActivityNotFoundException) {
            showMessage("Nenhum aplicativo para compartilhar")
        } catch (e: Exception) {
            showMessage("Nao deu para compartilhar: ${e.message}")
        }
    }

    fun openFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, FileOps.mimeFor(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Abrir com"))
        } catch (_: ActivityNotFoundException) {
            showMessage("Nenhum aplicativo consegue abrir \"${file.name}\"")
        } catch (e: Exception) {
            showMessage("Nao deu para abrir: ${e.message}")
        }
    }

    fun openInTerminal(file: File) {
        val cmd = if (file.isDirectory) {
            "cd -- ${FileOps.shellQuote(file.absolutePath)}"
        } else {
            "vi -- ${FileOps.shellQuote(file.absolutePath)}"
        }
        onOpenInTerminal(cmd)
    }

    fun toggleSelection(item: FileOps.Item) {
        val path = item.file.absolutePath
        selected = if (path in selected) selected - path else selected + path
    }

    fun handleItemTap(item: FileOps.Item) {
        val path = item.file.absolutePath
        if (selected.isNotEmpty()) {
            toggleSelection(item)
        } else if (item.isDir) {
            navigateTo(item.file)
        } else {
            openFile(item.file)
        }
    }

    fun executePaste(files: List<File>, cut: Boolean, dest: File, mode: PasteMode) {
        val total = files.sumOf { if (it.isDirectory) -1L else it.length() }
        val knownTotal = if (files.any { it.isDirectory }) -1L else total
        startOp(
            label = if (cut) "Movendo itens..." else "Colando itens...",
            total = knownTotal,
            work = { onProgress, isCancelled ->
                for (src in files) {
                    if (isCancelled()) throw FileOps.CancelledException()
                    if (!src.exists()) continue
                    val dst = when (mode) {
                        PasteMode.OVERWRITE -> {
                            val target = File(dest, src.name)
                            if (target.exists() && target.canonicalPath != src.canonicalPath) {
                                FileOps.deleteRecursively(target, isCancelled)
                            }
                            target
                        }
                        PasteMode.AUTO_RENAME -> {
                            val target = File(dest, src.name)
                            if (target.exists() && target.canonicalPath != src.canonicalPath) {
                                FileOps.uniqueIn(dest, src.name, src.isDirectory)
                            } else target
                        }
                    }
                    if (dst.canonicalPath == src.canonicalPath) continue
                    if (src.isDirectory && dst.canonicalPath.startsWith(src.canonicalPath + File.separator)) {
                        throw IllegalStateException("Nao da para colar uma pasta dentro dela mesma")
                    }
                    if (cut) {
                        FileOps.moveRecursively(src, dst, onProgress, isCancelled)
                    } else {
                        FileOps.copyRecursively(src, dst, onProgress, isCancelled)
                    }
                }
            },
            successMessage = {
                if (cut) {
                    clipboardState.clear()
                    selected = emptySet()
                    "${files.size} item(ns) movido(s) para ${dest.absolutePath}"
                } else {
                    selected = emptySet()
                    "${files.size} item(ns) colado(s) em ${dest.absolutePath}"
                }
            }
        )
    }

    fun requestPaste(dest: File = currentDir) {
        val files = clipboardState.files.filter { it.exists() }
        if (files.isEmpty()) {
            showMessage("Nada para colar (itens nao existem mais)")
            clipboardState.clear()
            return
        }
        val conflicts = files.filter {
            val target = File(dest, it.name)
            target.exists() && target.canonicalPath != it.canonicalPath
        }
        if (conflicts.isEmpty()) {
            executePaste(files, clipboardState.cut, dest, PasteMode.AUTO_RENAME)
        } else {
            pendingPaste = PendingPaste(files, clipboardState.cut, dest, conflicts)
        }
    }

    fun zipFiles(sources: List<File>) {
        val baseName = if (sources.size == 1) "${sources[0].name}.zip" else "arquivo.zip"
        val zipFile = FileOps.uniqueIn(currentDir, baseName, isDir = false)
        val total = sources.sumOf { if (it.isDirectory) -1L else it.length() }
        val known = if (sources.any { it.isDirectory }) -1L else total
        startOp(
            label = "Compactando para ${zipFile.name}...",
            total = known,
            work = { onProgress, isCancelled ->
                FileOps.zipTo(sources, zipFile, onProgress, isCancelled)
            },
            successMessage = { "Criado: ${zipFile.absolutePath}" }
        )
    }

    fun extractFile(file: File) {
        val lower = file.name.lowercase(Locale.ROOT)
        val base = when {
            lower.endsWith(".tar.gz") -> file.name.dropLast(7)
            lower.endsWith(".zip") -> file.name.dropLast(4)
            lower.endsWith(".tgz") -> file.name.dropLast(4)
            lower.endsWith(".tar") -> file.name.dropLast(4)
            else -> file.name
        }.ifEmpty { "extraido" }
        val dest = FileOps.uniqueIn(currentDir, base, isDir = true)
        startOp(
            label = "Extraindo ${file.name}...",
            total = file.length(),
            work = { onProgress, isCancelled ->
                FileOps.extractArchive(file, dest, onProgress, isCancelled)
            },
            successMessage = { "Extraido para ${dest.absolutePath}" }
        )
    }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val path = Permissions.treeUriToPath(uri)
            if (path != null) {
                val dir = File(path)
                if (dir.isDirectory) {
                    navigateTo(dir)
                    showMessage("Pasta aberta: $path")
                } else {
                    showMessage("Nao consegui acessar $path (conceda acesso total a arquivos)")
                }
            } else {
                showMessage("Nao consegui identificar o caminho dessa pasta")
            }
        }
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) {
            showMessage("Permissao concedida")
        } else {
            showMessage("Permissao parcial. Libere o acesso total a arquivos se precisar de /sdcard.")
        }
        refresh()
    }

    BackHandler {
        when {
            opRunning -> opCancelFlag = true
            selected.isNotEmpty() -> selected = emptySet()
            searchActive -> { searchActive = false; searchQuery = "" }
            historyStack.isNotEmpty() -> {
                currentDir = historyStack.last()
                historyStack = historyStack.dropLast(1)
                selected = emptySet()
            }
            currentDir.parentFile != null -> {
                currentDir = currentDir.parentFile!!
                selected = emptySet()
            }
            else -> (context as? android.app.Activity)?.finish()
        }
    }

    val filtered = remember(listing, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) listing else listing.filter { it.name.lowercase().contains(q) }
    }

    val ancestors = remember(currentDir) {
        val chain = mutableListOf<File>()
        var cur: File? = currentDir
        while (cur != null) {
            chain.add(0, cur)
            cur = cur.parentFile
        }
        chain
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        // ---------------- acessos rapidos ----------------
        QuickRootsRow(currentDir) { navigateTo(it) }

        Spacer(Modifier.height(8.dp))
        StorageStrip()
        Spacer(Modifier.height(8.dp))

        // ---------------- caminho (breadcrumbs) + ferramentas ----------------
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { currentDir.parentFile?.let { navigateTo(it) } },
                    enabled = currentDir.parentFile != null
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Pasta acima")
                }
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(ancestors.size) { idx ->
                        val seg = ancestors[idx]
                        val label = if (seg.path == File.separator) "/" else seg.name.ifEmpty { "/" }
                        val isCurrent = idx == ancestors.lastIndex
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent,
                            modifier = Modifier.clickable {
                                if (!isCurrent) navigateTo(seg)
                            }
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                        if (idx < ancestors.lastIndex) {
                            Text(
                                "›",
                                modifier = Modifier.padding(top = 7.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(onClick = { refresh() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Atualizar")
                }
                IconButton(onClick = {
                    searchActive = !searchActive
                    if (!searchActive) searchQuery = ""
                }) {
                    Icon(Icons.Filled.Search, contentDescription = "Buscar nesta pasta")
                }
                IconButton(onClick = { gridMode = !gridMode }) {
                    Icon(
                        if (gridMode) Icons.Filled.List else Icons.Filled.GridView,
                        contentDescription = if (gridMode) "Ver como lista" else "Ver como grade"
                    )
                }
                IconButton(onClick = { sortDialogOpen = true }) {
                    Icon(Icons.Filled.Sort, contentDescription = "Ordenar")
                }
                Box {
                    IconButton(onClick = { toolbarMenuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Mais ações")
                    }
                    DropdownMenu(expanded = toolbarMenuOpen, onDismissRequest = { toolbarMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Nova pasta") },
                            onClick = { toolbarMenuOpen = false; newFolderOpen = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Novo arquivo") },
                            onClick = { toolbarMenuOpen = false; newFileOpen = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Colar aqui") },
                            enabled = clipboardState.isNotEmpty,
                            onClick = { toolbarMenuOpen = false; requestPaste() }
                        )
                        DropdownMenuItem(
                            text = { Text("Selecionar tudo") },
                            onClick = {
                                toolbarMenuOpen = false
                                selected = listing.map { it.file.absolutePath }.toSet()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (showHidden) "Ocultar arquivos ocultos" else "Mostrar arquivos ocultos") },
                            onClick = { toolbarMenuOpen = false; showHidden = !showHidden }
                        )
                        DropdownMenuItem(
                            text = { Text("Escolher pasta (SAF)") },
                            onClick = { toolbarMenuOpen = false; safLauncher.launch(null) }
                        )
                        DropdownMenuItem(
                            text = { Text("Copiar caminho desta pasta") },
                            onClick = {
                                toolbarMenuOpen = false
                                copyPathsToClipboard(listOf(currentDir))
                            }
                        )
                    }
                }
            }
        }

        if (searchActive) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar somente nesta pasta...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge
            )
        }

        // ---------------- barra de acoes de selecao ----------------
        if (selected.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SelectionActionBar(
                count = selected.size,
                canPaste = clipboardState.isNotEmpty,
                onCopy = {
                    clipboardState.set(selectedFiles(), cut = false)
                    showMessage("${selected.size} item(ns) copiado(s) — use Colar")
                    selected = emptySet()
                },
                onCut = {
                    clipboardState.set(selectedFiles(), cut = true)
                    showMessage("${selected.size} item(ns) recortado(s) — use Colar")
                    selected = emptySet()
                },
                onPaste = { requestPaste() },
                onRename = {
                    val files = selectedFiles()
                    if (files.size == 1) renameTarget = files[0]
                },
                onShare = { shareFiles(selectedFiles()) },
                onCopyPath = { copyPathsToClipboard(selectedFiles()) },
                onTerminal = {
                    val files = selectedFiles()
                    if (files.size == 1) openInTerminal(files[0])
                },
                onZip = { zipFiles(selectedFiles()) },
                onProperties = {
                    val files = selectedFiles()
                    if (files.size == 1) propertiesTarget = files[0]
                    else showMessage("Selecione um unico item para propriedades")
                },
                onDelete = { deleteTargets = selectedFiles() },
                onSelectAll = { selected = listing.map { it.file.absolutePath }.toSet() },
                onClear = { selected = emptySet() }
            )
        } else if (clipboardState.isNotEmpty) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${clipboardState.files.size} item(ns) • ${if (clipboardState.cut) "Recortar" else "Copiar"}: " +
                            clipboardState.files.joinToString(", ") { it.name },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { requestPaste() }) { Text("Colar aqui") }
                    IconButton(onClick = { clipboardState.clear() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancelar")
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ---------------- conteudo ----------------
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !readable -> {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Sem acesso a esta pasta",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "O Android 11+ bloqueia pastas fora do app sem permissão.\n${currentDir.absolutePath}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= 30 && !Permissions.isAllFilesAccessGranted()) {
                                Permissions.openAllFilesSettings(context)
                            } else {
                                runtimePermLauncher.launch(Permissions.runtimePermissions())
                            }
                        }) { Text("Conceder acesso a arquivos") }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { safLauncher.launch(null) }) {
                            Text("Escolher pasta pelo seletor do sistema")
                        }
                        TextButton(onClick = { navigateTo(DistroManager.homeDir(context)) }) {
                            Text("Abrir a pasta HOME do app")
                        }
                    }
                }
                filtered.isEmpty() -> {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            if (searchQuery.isNotEmpty()) Icons.Filled.Search else Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (searchQuery.isNotEmpty()) "Nada encontrado" else "Pasta vazia",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (searchQuery.isNotEmpty()) "Nenhum item com \"$searchQuery\" aqui."
                            else "Crie uma pasta ou arquivo pelo menu ⋮",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                gridMode -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.file.absolutePath }) { item ->
                            FileGridItem(
                                item = item,
                                selectedMode = selected.isNotEmpty(),
                                isSelected = item.file.absolutePath in selected,
                                onClick = { handleItemTap(item) },
                                onLongClick = { toggleSelection(item) },
                                onMenu = { menuForItem = item.file }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filtered, key = { it.file.absolutePath }) { item ->
                            FileListRow(
                                item = item,
                                selectedMode = selected.isNotEmpty(),
                                isSelected = item.file.absolutePath in selected,
                                onClick = { handleItemTap(item) },
                                onLongClick = { toggleSelection(item) },
                                onMenu = { menuForItem = item.file }
                            )
                        }
                    }
                }
            }
        }

        // menu de contexto do item (ancorado na lista: caixa simples no fim da tela)
        menuForItem?.let { target ->
            val item = listing.firstOrNull { it.file.absolutePath == target.absolutePath }
            if (item != null) {
                ItemMenuDialog(
                    item = item,
                    canPasteHere = clipboardState.isNotEmpty,
                    onDismiss = { menuForItem = null },
                    onOpen = {
                        menuForItem = null
                        if (item.isDir) navigateTo(item.file) else openFile(item.file)
                    },
                    onTerminal = { menuForItem = null; openInTerminal(item.file) },
                    onCopyPath = { menuForItem = null; copyPathsToClipboard(listOf(item.file)) },
                    onCopyName = {
                        menuForItem = null
                        systemClipboard.setText(AnnotatedString(item.name))
                        showMessage("Nome copiado")
                    },
                    onCopy = {
                        menuForItem = null
                        clipboardState.set(listOf(item.file), cut = false)
                        showMessage("\"${item.name}\" copiado — use Colar")
                    },
                    onCut = {
                        menuForItem = null
                        clipboardState.set(listOf(item.file), cut = true)
                        showMessage("\"${item.name}\" recortado — use Colar")
                    },
                    onPasteHere = {
                        menuForItem = null
                        requestPaste(item.file)
                    },
                    onRename = { menuForItem = null; renameTarget = item.file },
                    onShare = { menuForItem = null; shareFiles(listOf(item.file)) },
                    onZip = { menuForItem = null; zipFiles(listOf(item.file)) },
                    onExtract = { menuForItem = null; extractFile(item.file) },
                    onProperties = { menuForItem = null; propertiesTarget = item.file },
                    onDelete = { menuForItem = null; deleteTargets = listOf(item.file) }
                )
            } else {
                LaunchedEffect(target) { menuForItem = null }
            }
        }
    }

    // ------------------------------------------------------------ dialogs

    if (sortDialogOpen) {
        AlertDialog(
            onDismissRequest = { sortDialogOpen = false },
            title = { Text("Ordenar por") },
            text = {
                Column {
                    FileOps.SortMode.entries.forEach { mode ->
                        Row(
                            Modifier.fillMaxWidth().clickable { sortMode = mode }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sortMode == mode, onClick = { sortMode = mode })
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Mostrar arquivos ocultos")
                            Text(
                                "Itens que começam com .",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = showHidden,
                            onCheckedChange = { showHidden = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { sortDialogOpen = false }) { Text("OK") }
            }
        )
    }

    if (newFolderOpen) {
        NameInputDialog(
            title = "Nova pasta",
            label = "Nome da pasta",
            confirmLabel = "Criar pasta",
            errorFor = { name ->
                when {
                    name.isBlank() -> "Digite um nome"
                    name.contains('/') -> "O nome não pode conter /"
                    File(currentDir, name.trim()).exists() -> "Ja existe algo com esse nome"
                    else -> null
                }
            },
            onDismiss = { newFolderOpen = false },
            onConfirm = { name ->
                newFolderOpen = false
                val dir = File(currentDir, name.trim())
                val ok = dir.mkdirs()
                if (ok) {
                    showMessage("Pasta criada: ${dir.absolutePath}")
                    refresh()
                } else {
                    showMessage("Nao consegui criar a pasta (sem permissão?)")
                }
            }
        )
    }

    if (newFileOpen) {
        NameInputDialog(
            title = "Novo arquivo",
            label = "Nome do arquivo",
            confirmLabel = "Criar arquivo",
            errorFor = { name ->
                when {
                    name.isBlank() -> "Digite um nome"
                    name.contains('/') -> "O nome não pode conter /"
                    File(currentDir, name.trim()).exists() -> "Ja existe algo com esse nome"
                    else -> null
                }
            },
            onDismiss = { newFileOpen = false },
            onConfirm = { name ->
                newFileOpen = false
                val file = File(currentDir, name.trim())
                try {
                    file.createNewFile()
                    showMessage("Arquivo criado: ${file.absolutePath}")
                    refresh()
                } catch (e: Exception) {
                    showMessage("Erro ao criar arquivo: ${e.message}")
                }
            }
        )
    }

    renameTarget?.let { target ->
        NameInputDialog(
            title = "Renomear",
            label = "Novo nome",
            initial = target.name,
            confirmLabel = "Renomear",
            errorFor = { name ->
                when {
                    name.isBlank() -> "Digite um nome"
                    name.contains('/') -> "O nome não pode conter /"
                    name.trim() == target.name -> "Use um nome diferente"
                    File(target.parentFile ?: currentDir, name.trim()).exists() -> "Ja existe algo com esse nome"
                    else -> null
                }
            },
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                scope.launch {
                    var error: String? = null
                    withContext(Dispatchers.IO) {
                        try {
                            val dest = File(target.parentFile ?: currentDir, name.trim())
                            if (!target.renameTo(dest)) {
                                FileOps.moveRecursively(target, dest)
                            }
                        } catch (e: Exception) {
                            error = e.message
                        }
                    }
                    refresh()
                    if (error == null) {
                        showMessage("Renomeado")
                        copyPathsToClipboard(listOf(File(target.parentFile ?: currentDir, name.trim())))
                    } else {
                        showMessage("Erro ao renomear: $error")
                    }
                }
            }
        )
    }

    deleteTargets?.let { targets ->
        val totalSizeLabel = remember(targets) {
            targets.joinToString(", ") { it.name }
        }
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            title = { Text(if (targets.size == 1) "Excluir item?" else "Excluir ${targets.size} itens?") },
            text = {
                Text(
                    if (targets.size == 1) "\"${targets[0].name}\" sera apagado para sempre."
                    else "Os itens abaixo serao apagados para sempre:\n$totalSizeLabel",
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                Button(onClick = {
                    val toDelete = targets
                    deleteTargets = null
                    startOp(
                        label = "Excluindo...",
                        total = -1L,
                        work = { _, isCancelled ->
                            toDelete.forEach { f ->
                                if (f.exists()) FileOps.deleteRecursively(f, isCancelled)
                            }
                        },
                        successMessage = { "Excluido(s): ${toDelete.size} item(ns)" }
                    )
                    selected = emptySet()
                }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text("Cancelar") }
            }
        )
    }

    propertiesTarget?.let { target ->
        PropertiesDialog(file = target, onDismiss = { propertiesTarget = null })
    }

    pendingPaste?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingPaste = null },
            title = { Text("Ja existe na pasta") },
            text = {
                Text(
                    "Estes itens ja existem em ${pending.dest.absolutePath}:\n" +
                        pending.conflicts.joinToString("\n") { "• ${it.name}" } +
                        "\n\nO que fazer?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    val p = pending
                    pendingPaste = null
                    executePaste(p.files, p.cut, p.dest, PasteMode.OVERWRITE)
                }) { Text("Sobrescrever tudo") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val p = pending
                        pendingPaste = null
                        executePaste(p.files, p.cut, p.dest, PasteMode.AUTO_RENAME)
                    }) { Text("Renomear com (1), (2)...") }
                    TextButton(onClick = { pendingPaste = null }) { Text("Cancelar") }
                }
            }
        )
    }

    if (opRunning) {
        AlertDialog(
            onDismissRequest = { /* use o Cancelar */ },
            title = { Text(opLabel) },
            text = {
                Column {
                    if (opTotal > 0) {
                        val fraction = if (opTotal > 0) {
                            (opDone.toFloat() / opTotal.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("${FileOps.formatSize(opDone)} de ${FileOps.formatSize(opTotal)}")
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("Trabalhando com os arquivos...")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { opCancelFlag = true }) {
                    Text("Cancelar", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

}

// =====================================================================
// Componentes visuais
// =====================================================================

@Composable
private fun QuickRootsRow(currentDir: File, onNavigate: (File) -> Unit) {
    val context = LocalContext.current
    val roots = remember(context) {
        val list = mutableListOf<Triple<String, File, ImageVector>>()
        list.add(Triple("HOME", DistroManager.homeDir(context), Icons.Filled.Home))
        list.add(Triple("Interno", File("/sdcard"), Icons.Filled.Smartphone))
        list.add(Triple("Downloads", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), Icons.Filled.Download))
        list.add(Triple("Documentos", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), Icons.Filled.Description))
        list.add(Triple("Imagens", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), Icons.Filled.Image))
        list.add(Triple("Videos", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), Icons.Filled.Movie))
        list.add(Triple("Audio", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), Icons.Filled.MusicNote))
        context.getExternalFilesDir(null)?.let { list.add(Triple("App", it, Icons.Filled.Folder)) }
        list.filter { it.second.exists() }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(roots.size) { idx ->
            val (label, dir, icon) = roots[idx]
            val isCurrent = dir.absolutePath == currentDir.absolutePath
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.clickable { onNavigate(dir) }
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageStrip() {
    val context = LocalContext.current
    val stats = remember(context) {
        runCatching {
            val dir = File("/sdcard").takeIf { it.exists() } ?: context.filesDir
            val stat = android.os.StatFs(dir.absolutePath)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            Triple(total, avail, if (total > 0) 1f - avail.toFloat() / total.toFloat() else 0f)
        }.getOrNull()
    } ?: return
    val (total, avail, usedFraction) = stats
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Smartphone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Armazenamento: ${FileOps.formatSize(avail)} livres de ${FileOps.formatSize(total)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Spacer(Modifier.height(5.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { usedFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraLarge)
                )
            }
        }
    }
}

private data class KindIcon(val icon: ImageVector, val color: Color)

private fun kindIcon(item: FileOps.Item): KindIcon {
    if (item.isDir) return KindIcon(Icons.Filled.Folder, Color(0xFFF59E0B))
    return when (item.ext) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic" -> KindIcon(Icons.Filled.Image, Color(0xFF8B5CF6))
        "mp4", "mkv", "avi", "mov", "webm", "3gp" -> KindIcon(Icons.Filled.Movie, Color(0xFFEF4444))
        "mp3", "wav", "ogg", "flac", "m4a", "aac" -> KindIcon(Icons.Filled.MusicNote, Color(0xFFEC4899))
        "zip", "rar", "7z", "tar", "gz", "tgz" -> KindIcon(Icons.Filled.Archive, Color(0xFFF97316))
        "apk" -> KindIcon(Icons.Filled.Android, Color(0xFF22C55E))
        "pdf" -> KindIcon(Icons.Filled.PictureAsPdf, Color(0xFFDC2626))
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods" -> KindIcon(Icons.Filled.Description, Color(0xFF3B82F6))
        "txt", "md", "log", "json", "xml", "html", "htm", "csv", "sh", "py", "js", "ts",
        "java", "kt", "kts", "c", "h", "cpp", "css", "yml", "yaml", "ini", "conf" ->
            KindIcon(Icons.Filled.Code, Color(0xFF06B6D4))
        else -> if (item.file.canExecute()) KindIcon(Icons.Filled.Build, Color(0xFF64748B))
        else KindIcon(Icons.Filled.InsertDriveFile, Color(0xFF94A3B8))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    item: FileOps.Item,
    selectedMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit
) {
    val kind = kindIcon(item)
    val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectedMode) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else Color.Transparent
                    )
                    .then(
                        if (isSelected) Modifier
                        else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Selecionado",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        } else {
            kindIconBox(kind)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (item.isDir) {
                    "${item.childCount} itens • ${FileOps.formatDate(item.modified)}"
                } else {
                    "${FileOps.formatSize(item.size)} • ${FileOps.formatDate(item.modified)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (!selectedMode) {
            IconButton(onClick = onMenu) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "Opções de ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FileGridItem(
    item: FileOps.Item,
    selectedMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit
) {
    val kind = kindIcon(item)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            Modifier.padding(12.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.align(Alignment.Center)) { kindIconBox(kind) }
                if (selectedMode) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                            .then(
                                if (isSelected) Modifier
                                else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                } else {
                    IconButton(onClick = onMenu, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opções")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                item.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (item.isDir) FileOps.formatDate(item.modified) else FileOps.formatSize(item.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun kindIconBox(kind: KindIcon) {
    Box(
        Modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(kind.color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            kind.icon,
            contentDescription = null,
            tint = kind.color,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun SelectionActionBar(
    count: Int,
    canPaste: Boolean,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onCopyPath: () -> Unit,
    onTerminal: () -> Unit,
    onZip: () -> Unit,
    onProperties: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$count selecionado(s)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = "Limpar seleção")
                }
            }
            LazyRow(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item { ActionPill(Icons.Filled.CheckCircle, "Tudo", onSelectAll) }
                item { ActionPill(Icons.Filled.ContentCopy, "Copiar", onCopy) }
                item { ActionPill(Icons.Filled.ContentCut, "Recortar", onCut) }
                item { ActionPill(Icons.Filled.ContentPaste, "Colar", onPaste, enabled = canPaste) }
                item { ActionPill(Icons.Filled.Edit, "Renomear", onRename, enabled = count == 1) }
                item { ActionPill(Icons.Filled.Share, "Compartilhar", onShare) }
                item { ActionPill(Icons.Filled.Link, "Caminho", onCopyPath) }
                item { ActionPill(Icons.Filled.Terminal, "Terminal", onTerminal, enabled = count == 1) }
                item { ActionPill(Icons.Filled.Archive, "Compactar", onZip) }
                item { ActionPill(Icons.Filled.Info, "Propriedades", onProperties, enabled = count == 1) }
                item { ActionPill(Icons.Filled.Delete, "Excluir", onDelete, destructive = true) }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        Modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun ItemMenuDialog(
    item: FileOps.Item,
    canPasteHere: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onTerminal: () -> Unit,
    onCopyPath: () -> Unit,
    onCopyName: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPasteHere: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onZip: () -> Unit,
    onExtract: () -> Unit,
    onProperties: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(
                    if (item.isDir) "Pasta • ${FileOps.formatDate(item.modified)}"
                    else "${FileOps.formatSize(item.size)} • ${FileOps.formatDate(item.modified)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                androidx.compose.foundation.rememberScrollState().let { scroll ->
                    Column(Modifier.verticalScroll(scroll)) {
                        MenuRow("Abrir", onOpen)
                        MenuRow("Abrir no terminal", onTerminal)
                        MenuRow("Copiar caminho", onCopyPath)
                        MenuRow("Copiar nome", onCopyName)
                        MenuRow("Copiar", onCopy)
                        MenuRow("Recortar", onCut)
                        if (item.isDir) {
                            MenuRow("Colar aqui", onPasteHere, enabled = canPasteHere)
                        }
                        MenuRow("Renomear", onRename)
                        MenuRow("Compartilhar", onShare)
                        MenuRow("Compactar em .zip", onZip)
                        if (!item.isDir && FileOps.isArchive(item.file)) {
                            MenuRow("Extrair aqui", onExtract)
                        }
                        MenuRow("Propriedades", onProperties)
                        MenuRow("Excluir", onDelete, destructive = true)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        label,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 12.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = color
    )
}

@Composable
private fun NameInputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirmLabel: String,
    errorFor: (String) -> String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(title, initial) { mutableStateOf(initial) }
    val error = errorFor(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                isError = error != null && text.isNotEmpty(),
                supportingText = {
                    if (error != null) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, enabled = error == null) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun PropertiesDialog(file: File, onDismiss: () -> Unit) {
    var totalSize by remember(file) { mutableStateOf<String?>(null) }
    LaunchedEffect(file) {
        withContext(Dispatchers.IO) {
            val size = if (file.isDirectory) FileOps.treeSize(file) else file.length()
            totalSize = FileOps.formatSize(size)
        }
    }
    val perms = remember(file) {
        try {
            val mode = android.system.Os.stat(file.absolutePath).st_mode
            val rwx = StringBuilder()
            rwx.append(if (mode and 0x100 != 0) "r" else "-")
            rwx.append(if (mode and 0x80 != 0) "w" else "-")
            rwx.append(if (mode and 0x40 != 0) "x" else "-")
            rwx.toString()
        } catch (_: Exception) {
            val sb = StringBuilder()
            sb.append(if (file.canRead()) "r" else "-")
            sb.append(if (file.canWrite()) "w" else "-")
            sb.append(if (file.canExecute()) "x" else "-")
            sb.toString()
        }
    }
    val childrenLine = remember(file) {
        if (file.isDirectory) {
            runCatching { file.listFiles()?.size ?: 0 }.getOrDefault(0).toString()
        } else "-"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.name.ifEmpty { file.absolutePath }) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                PropRow("Caminho", file.absolutePath)
                PropRow("Tipo", if (file.isDirectory) "Pasta" else FileOps.mimeFor(file))
                PropRow("Tamanho total", totalSize ?: "calculando…")
                if (file.isDirectory) PropRow("Itens (direto)", childrenLine)
                PropRow("Modificado", FileOps.formatDate(file.lastModified()))
                PropRow("Permissões (dono)", perms)
                PropRow("Pode ler / escrever", "${file.canRead()} / ${file.canWrite()}")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
private fun PropRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(150.dp)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

