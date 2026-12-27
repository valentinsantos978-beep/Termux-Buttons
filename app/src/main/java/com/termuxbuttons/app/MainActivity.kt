package com.termuxbuttons.app

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.termuxbuttons.app.buttons.ActionButton
import com.termuxbuttons.app.buttons.ButtonsScreen
import com.termuxbuttons.app.buttons.ButtonsStore
import com.termuxbuttons.app.files.FileClipboardState
import com.termuxbuttons.app.files.FileExplorerScreen
import com.termuxbuttons.app.terminal.DistroManager
import com.termuxbuttons.app.terminal.ShellSession
import com.termuxbuttons.app.terminal.TerminalScreen
import com.termuxbuttons.app.ui.theme.TermuxButtonsTheme
import com.termuxbuttons.app.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var session: ShellSession
    private lateinit var buttonsStore: ButtonsStore
    private val fileClipboard = FileClipboardState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        session = ShellSession(applicationContext)
        buttonsStore = ButtonsStore(applicationContext)
        setContent {
            AppRoot(
                session = session,
                buttonsStore = buttonsStore,
                fileClipboard = fileClipboard
            )
        }
    }

    override fun onDestroy() {
        if (::session.isInitialized) session.dispose()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot(
    session: ShellSession,
    buttonsStore: ButtonsStore,
    fileClipboard: FileClipboardState
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("termux_buttons_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var tab by remember { mutableIntStateOf(0) }
    var filesSelectionCount by remember { mutableIntStateOf(0) }
    var dynamicColor by remember { mutableStateOf(prefs.getBoolean("dynamic_color", true)) }
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) } // 0 sistema, 1 claro, 2 escuro
    var filesPathLabel by remember { mutableStateOf("") }
    var showExtraKeys by remember { mutableStateOf(prefs.getBoolean("extra_keys", true)) }
    var useWakelock by remember { mutableStateOf(prefs.getBoolean("wakelock", false)) }
    var fontSizeSp by remember { mutableStateOf(prefs.getFloat("font_sp", 13.5f)) }
    var showSettings by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showReinstallConfirm by remember { mutableStateOf(false) }
    var permTick by remember { mutableIntStateOf(0) }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    // folha de permissoes na primeira abertura
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("permissions_seen", false)) {
            showPermissions = true
        }
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permTick++
        showMessage("Permissões atualizadas")
    }

    fun requestRuntimePermissions() {
        val perms = mutableListOf(*Permissions.runtimePermissions())
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        runtimeLauncher.launch(perms.toTypedArray())
    }

    // wakelock opcional enquanto o shell roda
    if (useWakelock) {
        DisposableEffect(session.running) {
            var wakeLock: PowerManager.WakeLock? = null
            if (session.running) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "TermuxButtons:TerminalSession"
                )?.apply {
                    setReferenceCounted(false)
                    runCatching { acquire(12 * 60 * 60 * 1000L) }
                }
            }
            onDispose {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
            }
        }
    }

    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    val wideScreen = LocalConfiguration.current.screenWidthDp >= 600

    TermuxButtonsTheme(darkTheme = effectiveDark, dynamicColor = dynamicColor) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                when (tab) {
                                    0 -> "Termux Buttons"
                                    1 -> "Arquivos"
                                    else -> "Botões"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                when (tab) {
                                    0 -> "mini-distro Linux • terminal real"
                                    1 -> filesPathLabel.ifBlank { "estilo ZArchiver" }
                                    else -> "comandos em um toque"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Configurações")
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
              if (!wideScreen) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Filled.Terminal, contentDescription = "Terminal") },
                        label = { Text("Terminal") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = {
                            androidx.compose.material3.BadgedBox(
                                badge = {
                                    if (filesSelectionCount > 0) {
                                        Badge { Text(filesSelectionCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = "Arquivos")
                            }
                        },
                        label = { Text("Arquivos") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = {
                            androidx.compose.material3.BadgedBox(
                                badge = {
                                    if (buttonsStore.buttons.isNotEmpty()) {
                                        Badge { Text(buttonsStore.buttons.size.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Apps, contentDescription = "Botões")
                            }
                        },
                        label = { Text("Botões") }
                    )
                }
              }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (wideScreen) {
                    Row(Modifier.fillMaxSize()) {
                        NavigationRail {
                            Spacer(Modifier.height(12.dp))
                            NavigationRailItem(
                                selected = tab == 0,
                                onClick = { tab = 0 },
                                icon = { Icon(Icons.Filled.Terminal, contentDescription = "Terminal") },
                                label = { Text("Terminal") }
                            )
                            NavigationRailItem(
                                selected = tab == 1,
                                onClick = { tab = 1 },
                                icon = {
                                    androidx.compose.material3.BadgedBox(
                                        badge = {
                                            if (filesSelectionCount > 0) {
                                                Badge { Text(filesSelectionCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.Folder, contentDescription = "Arquivos")
                                    }
                                },
                                label = { Text("Arquivos") }
                            )
                            NavigationRailItem(
                                selected = tab == 2,
                                onClick = { tab = 2 },
                                icon = {
                                    androidx.compose.material3.BadgedBox(
                                        badge = {
                                            if (buttonsStore.buttons.isNotEmpty()) {
                                                Badge { Text(buttonsStore.buttons.size.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.Apps, contentDescription = "Botões")
                                    }
                                },
                                label = { Text("Botões") }
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            TabBody(
                                tab = tab,
                                session = session,
                                buttonsStore = buttonsStore,
                                fileClipboard = fileClipboard,
                                fontSizeSp = fontSizeSp,
                                onFontSizeChange = { newSize ->
                                    val clamped = newSize.coerceIn(9f, 26f)
                                    fontSizeSp = clamped
                                    prefs.edit().putFloat("font_sp", clamped).apply()
                                },
                                showExtraKeys = showExtraKeys,
                                onOpenInTerminal = { command ->
                                    tab = 0
                                    session.sendCommand(command)
                                    showMessage("Comando enviado ao terminal")
                                },
                                onRunButton = { button: ActionButton ->
                                    tab = 0
                                    session.sendCommand(button.command, execute = button.addNewline)
                                    showMessage("\"${button.name}\" → terminal")
                                },
                                onSelectionCountChange = { filesSelectionCount = it },
                                onCurrentPathChange = { filesPathLabel = it },
                                showMessage = showMessage
                            )
                        }
                    }
                } else {
                    TabBody(
                        tab = tab,
                        session = session,
                        buttonsStore = buttonsStore,
                        fileClipboard = fileClipboard,
                        fontSizeSp = fontSizeSp,
                        onFontSizeChange = { newSize ->
                            val clamped = newSize.coerceIn(9f, 26f)
                            fontSizeSp = clamped
                            prefs.edit().putFloat("font_sp", clamped).apply()
                        },
                        showExtraKeys = showExtraKeys,
                        onOpenInTerminal = { command ->
                            tab = 0
                            session.sendCommand(command)
                            showMessage("Comando enviado ao terminal")
                        },
                        onRunButton = { button: ActionButton ->
                            tab = 0
                            session.sendCommand(button.command, execute = button.addNewline)
                            showMessage("\"${button.name}\" → terminal")
                        },
                        onSelectionCountChange = { filesSelectionCount = it },
                        onCurrentPathChange = { filesPathLabel = it },
                        showMessage = showMessage
                    )
                }
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Configurações") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("Tema", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Sistema", 1 to "Claro", 2 to "Escuro").forEach { (mode, label) ->
                                val selected = themeMode == mode
                                androidx.compose.material3.Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.weight(1f).clickable {
                                        themeMode = mode
                                        prefs.edit().putInt("theme_mode", mode).apply()
                                    }
                                ) {
                                    Text(
                                        label,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        SettingSwitchRow(
                            title = "Cor dinâmica (Material You)",
                            subtitle = "Usa as cores do papel de parede (Android 12+)",
                            checked = dynamicColor,
                            onCheckedChange = {
                                dynamicColor = it
                                prefs.edit().putBoolean("dynamic_color", it).apply()
                            }
                        )
                        SettingSwitchRow(
                            title = "Teclas extras no terminal",
                            subtitle = "Linha com Esc, setas, Ctrl, |, ~ etc.",
                            checked = showExtraKeys,
                            onCheckedChange = {
                                showExtraKeys = it
                                prefs.edit().putBoolean("extra_keys", it).apply()
                            }
                        )
                        SettingSwitchRow(
                            title = "Manter CPU acordada",
                            subtitle = "WakeLock enquanto o shell roda (gasta bateria)",
                            checked = useWakelock,
                            onCheckedChange = {
                                useWakelock = it
                                prefs.edit().putBoolean("wakelock", it).apply()
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = {
                            showSettings = false
                            permTick++
                            showPermissions = true
                        }) { Text("Permissões do app") }
                        TextButton(onClick = {
                            showSettings = false
                            showReinstallConfirm = true
                        }) { Text("Reinstalar a mini-distro") }
                        TextButton(onClick = {
                            showSettings = false
                            showAbout = true
                        }) { Text("Sobre o Termux Buttons") }
                    }
                },
                confirmButton = {
                    Button(onClick = { showSettings = false }) { Text("Fechar") }
                }
            )
        }

        if (showPermissions) {
            // permTick forca reler os estados a cada concessao
            val mediaGranted = remember(permTick) { Permissions.hasRuntimePermissions(context) }
            val allFilesGranted = remember(permTick) { Permissions.isAllFilesAccessGranted() }
            val notifGranted = remember(permTick) { Permissions.hasNotificationsPermission(context) }
            val batteryOk = remember(permTick) { Permissions.isIgnoringBatteryOptimizations(context) }
            AlertDialog(
                onDismissRequest = {
                    showPermissions = false
                    prefs.edit().putBoolean("permissions_seen", true).apply()
                },
                title = { Text("Permissões") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            "O Termux Buttons precisa destas permissões para funcionar completo. " +
                                "Nada é obrigatório para usar o terminal, mas o explorador de arquivos " +
                                "funciona melhor com acesso total.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        PermRow(
                            granted = mediaGranted,
                            title = "Fotos, vídeos e áudios",
                            desc = "Ler a mídia do aparelho (Android 13+)",
                            actionLabel = "Permitir",
                            onAction = { requestRuntimePermissions() }
                        )
                        PermRow(
                            granted = allFilesGranted,
                            title = "Todos os arquivos",
                            desc = "Acessar /sdcard completo pelo explorador (recomendado)",
                            actionLabel = "Abrir configurações",
                            onAction = { Permissions.openAllFilesSettings(context) }
                        )
                        PermRow(
                            granted = notifGranted,
                            title = "Notificações",
                            desc = "Avisos opcionais do terminal",
                            actionLabel = "Permitir",
                            onAction = { requestRuntimePermissions() }
                        )
                        PermRow(
                            granted = batteryOk,
                            title = "Ignorar otimização de bateria",
                            desc = "Evita o Android matar comandos longos em segundo plano",
                            actionLabel = "Permitir",
                            onAction = { Permissions.openBatterySettings(context) }
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        showPermissions = false
                        prefs.edit().putBoolean("permissions_seen", true).apply()
                        permTick++
                    }) { Text("Continuar") }
                }
            )
        }

        if (showReinstallConfirm) {
            AlertDialog(
                onDismissRequest = { showReinstallConfirm = false },
                title = { Text("Reinstalar a mini-distro?") },
                text = {
                    Text(
                        "O BusyBox e o gerenciador pkg serão reinstalados. " +
                            "Seus arquivos na HOME (${DistroManager.homeDir(context).absolutePath}) são mantidos."
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showReinstallConfirm = false
                        scope.launch {
                            showMessage("Reinstalando a mini-distro...")
                            withContext(Dispatchers.IO) {
                                DistroManager.reinstall(context)
                                session.dispose()
                            }
                            withContext(Dispatchers.IO) { session.start() }
                            showMessage("Mini-distro reinstalada")
                        }
                    }) { Text("Reinstalar") }
                },
                dismissButton = {
                    TextButton(onClick = { showReinstallConfirm = false }) { Text("Cancelar") }
                }
            )
        }

        if (showAbout) {
            AlertDialog(
                onDismissRequest = { showAbout = false },
                title = { Text("Termux Buttons 1.0.0") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            "Um terminal Linux completo no bolso, com explorador de arquivos " +
                                "estilo ZArchiver e botões programáveis que executam comandos " +
                                "sozinhos no terminal.\n\n" +
                                "Base: BusyBox estático (meefik/busybox, GPLv2) — sh + coreutils " +
                                "(ls, cp, mv, vi, wget, tar, grep, sed, awk...). " +
                                "Gerencie extras com `pkg help`.\n\n" +
                                "Feito com Kotlin, Jetpack Compose e Material 3 Expressive. " +
                                "PTY nativo via JNI (forkpty manual com openpty + setsid).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { showAbout = false }) { Text("Fechar") }
                }
            )
        }
    }
}

@Composable
private fun TabBody(
    tab: Int,
    session: ShellSession,
    buttonsStore: ButtonsStore,
    fileClipboard: FileClipboardState,
    fontSizeSp: Float,
    onFontSizeChange: (Float) -> Unit,
    showExtraKeys: Boolean,
    onOpenInTerminal: (String) -> Unit,
    onRunButton: (ActionButton) -> Unit,
    onSelectionCountChange: (Int) -> Unit,
    onCurrentPathChange: (String) -> Unit,
    showMessage: (String) -> Unit
) {
    when (tab) {
        0 -> TerminalScreen(
            session = session,
            fontSizeSp = fontSizeSp,
            onFontSizeChange = onFontSizeChange,
            showExtraKeys = showExtraKeys,
            showMessage = showMessage
        )
        1 -> FileExplorerScreen(
            clipboardState = fileClipboard,
            onOpenInTerminal = onOpenInTerminal,
            onSelectionCountChange = onSelectionCountChange,
            onCurrentPathChange = onCurrentPathChange,
            showMessage = showMessage
        )
        else -> ButtonsScreen(
            store = buttonsStore,
            onRunButton = onRunButton,
            showMessage = showMessage
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermRow(
    granted: Boolean,
    title: String,
    desc: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (granted) "Concedido" else "Não concedido",
            tint = if (granted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
