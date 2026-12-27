package com.termuxbuttons.app.buttons

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ActionButton(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val command: String,
    /** Chave do icone Material (ver BUTTON_ICONS em ButtonsScreen). */
    val icon: String = "play",
    val color: Int = 0xFF00C48C.toInt(),
    val confirmBeforeRun: Boolean = false,
    val addNewline: Boolean = true,
    /** Pasta (grupo) deste botao. "Geral" e a pasta padrao. */
    val folder: String = ButtonsStore.GERAL
)

data class ParsedImport(
    val buttons: List<ActionButton>,
    val folders: List<String>
)

/**
 * Persistencia dos botoes e das pastas em buttons.json.
 * Formato v2: {"folders": [...], "buttons": [...]}.
 * O formato v1 (array puro, sem pastas) continua sendo lido e migrado.
 */
class ButtonsStore(context: Context) {

    private val file: File = File(context.filesDir, "buttons.json")

    private val initial: Pair<List<ActionButton>, List<String>> = loadInitial()

    var buttons by mutableStateOf<List<ActionButton>>(initial.first)
        private set

    /** Pastas salvas (sem contar a "Geral", sempre presente). */
    var folders by mutableStateOf<List<String>>(initial.second)
        private set

    private fun loadInitial(): Pair<List<ActionButton>, List<String>> {
        return try {
            if (!file.isFile) {
                val presets = defaultButtons()
                val folders = DEFAULT_FOLDERS
                file.writeText(toJson(presets, folders))
                Pair(presets, folders)
            } else {
                val parsed = fromJson(file.readText())
                // normaliza: pastas dos botoes entram na lista se faltarem
                val merged = (parsed.folders + parsed.buttons.map { it.folder })
                    .filter { it.isNotBlank() && it != GERAL }
                    .distinctBy { it.lowercase() }
                val normalized = parsed.buttons.map { btn ->
                    if (btn.folder == GERAL || merged.any { it.equals(btn.folder, ignoreCase = true) }) btn
                    else btn.copy(folder = GERAL)
                }
                Pair(normalized, merged)
            }
        } catch (_: Exception) {
            Pair(defaultButtons(), DEFAULT_FOLDERS)
        }
    }

    fun allFolderNames(): List<String> = listOf(GERAL) + folders

    fun update(newButtons: List<ActionButton>) {
        buttons = newButtons
        save()
    }

    fun addFolder(name: String): Boolean {
        val clean = cleanFolderName(name) ?: return false
        if (clean.equals(GERAL, ignoreCase = true)) return false
        if (folders.any { it.equals(clean, ignoreCase = true) }) return false
        folders = folders + clean
        save()
        return true
    }

    fun renameFolder(oldName: String, newName: String): Boolean {
        if (oldName == GERAL) return false
        val clean = cleanFolderName(newName) ?: return false
        if (folders.none { it.equals(oldName, ignoreCase = true) }) return false
        if (clean.equals(GERAL, ignoreCase = true)) return false
        if (folders.any { it.equals(clean, ignoreCase = true) && !it.equals(oldName, ignoreCase = true) }) return false
        folders = folders.map { if (it.equals(oldName, ignoreCase = true)) clean else it }
        buttons = buttons.map { if (it.folder.equals(oldName, ignoreCase = true)) it.copy(folder = clean) else it }
        save()
        return true
    }

    fun deleteFolder(name: String): Boolean {
        if (name == GERAL) return false
        folders = folders.filter { !it.equals(name, ignoreCase = true) }
        buttons = buttons.map {
            if (it.folder.equals(name, ignoreCase = true)) it.copy(folder = GERAL) else it
        }
        save()
        return true
    }

    fun resetToDefaults() {
        folders = DEFAULT_FOLDERS
        buttons = defaultButtons()
        save()
    }

    private fun save() {
        runCatching { file.writeText(toJson(buttons, folders)) }
    }

    companion object {
        const val GERAL = "Geral"

        val DEFAULT_FOLDERS: List<String> = listOf("Sistema", "Arquivos", "Terminal", "Rede")

        val PALETTE: List<Pair<String, Int>> = listOf(
            "Verde" to 0xFF00C48C.toInt(),
            "Lima" to 0xFF84CC16.toInt(),
            "Azul" to 0xFF3B82F6.toInt(),
            "Ciano" to 0xFF06B6D4.toInt(),
            "Roxo" to 0xFF8B5CF6.toInt(),
            "Rosa" to 0xFFEC4899.toInt(),
            "Vermelho" to 0xFFEF4444.toInt(),
            "Laranja" to 0xFFF97316.toInt(),
            "Ambar" to 0xFFF59E0B.toInt(),
            "Cinza" to 0xFF64748B.toInt()
        )

        fun cleanFolderName(name: String): String? {
            val clean = name.trim().replace("/", "-").replace("\\", "-")
            if (clean.isEmpty() || clean.length > 30) return null
            return clean
        }

        fun defaultButtons(): List<ActionButton> = listOf(
            ActionButton(
                name = "Ir para /sdcard",
                command = "cd /sdcard",
                icon = "folder",
                color = 0xFF3B82F6.toInt(),
                folder = "Arquivos"
            ),
            ActionButton(
                name = "Listar arquivos",
                command = "ls -la",
                icon = "list",
                color = 0xFF06B6D4.toInt(),
                folder = "Arquivos"
            ),
            ActionButton(
                name = "Limpar a tela",
                command = "clear",
                icon = "clear_all",
                color = 0xFF8B5CF6.toInt(),
                folder = "Terminal"
            ),
            ActionButton(
                name = "Info do sistema",
                command = "echo \"=== Sistema ===\"; uname -a; df -h; free -m 2>/dev/null || busybox free -m",
                icon = "info",
                color = 0xFF00C48C.toInt(),
                folder = "Sistema"
            ),
            ActionButton(
                name = "Atualizar a distro",
                command = "pkg update",
                icon = "refresh",
                color = 0xFF84CC16.toInt(),
                folder = "Sistema"
            ),
            ActionButton(
                name = "Meu IP publico",
                command = "wget -qO- https://ifconfig.me; echo",
                icon = "public",
                color = 0xFFEC4899.toInt(),
                confirmBeforeRun = true,
                folder = "Rede"
            ),
            ActionButton(
                name = "Python",
                command = "python3 --version || python --version || echo \"Python nao instalado. Instale com: pkg install <url>\"",
                icon = "code",
                color = 0xFFF59E0B.toInt(),
                folder = "Terminal"
            ),
            ActionButton(
                name = "Processos",
                command = "ps aux 2>/dev/null || ps",
                icon = "list",
                color = 0xFFF97316.toInt(),
                folder = "Sistema"
            ),
            ActionButton(
                name = "Reiniciar o shell",
                command = "exec sh -i",
                icon = "power",
                color = 0xFFEF4444.toInt(),
                confirmBeforeRun = true,
                folder = "Sistema"
            ),
            ActionButton(
                name = "Ajuda da distro",
                command = "pkg help",
                icon = "apps",
                color = 0xFF64748B.toInt(),
                folder = "Sistema"
            )
        )

        fun toJson(buttons: List<ActionButton>, folders: List<String>): String {
            val obj = JSONObject()
            val folderArr = JSONArray()
            for (f in folders) folderArr.put(f)
            obj.put("folders", folderArr)
            val arr = JSONArray()
            for (b in buttons) {
                val item = JSONObject()
                item.put("id", b.id)
                item.put("name", b.name)
                item.put("command", b.command)
                item.put("icon", b.icon)
                item.put("color", b.color)
                item.put("confirm", b.confirmBeforeRun)
                item.put("newline", b.addNewline)
                item.put("folder", b.folder)
                arr.put(item)
            }
            obj.put("buttons", arr)
            return obj.toString(2)
        }

        fun fromJson(text: String): ParsedImport {
            val trimmed = text.trim()
            val buttonArr: JSONArray
            val folderList = mutableListOf<String>()
            if (trimmed.startsWith("[")) {
                // formato v1: array puro de botoes
                buttonArr = JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                buttonArr = root.optJSONArray("buttons") ?: JSONArray()
                val foldersArr = root.optJSONArray("folders")
                if (foldersArr != null) {
                    for (i in 0 until foldersArr.length()) {
                        val f = foldersArr.optString(i).trim()
                        if (f.isNotEmpty()) folderList.add(f)
                    }
                }
            }
            val out = mutableListOf<ActionButton>()
            for (i in 0 until buttonArr.length()) {
                val item = buttonArr.getJSONObject(i)
                val name = item.optString("name").trim()
                val command = item.optString("command")
                if (name.isEmpty() || command.isEmpty()) continue
                val folder = item.optString("folder", GERAL).trim().ifEmpty { GERAL }
                out.add(
                    ActionButton(
                        id = item.optString("id").ifEmpty { UUID.randomUUID().toString() },
                        name = name,
                        command = command,
                        // v1 guardava emoji no campo icon; chaves desconhecidas
                        // viram "play" na UI (fallback), entao mantem-se o valor.
                        icon = item.optString("icon", "play").ifEmpty { "play" },
                        color = item.optInt("color", 0xFF00C48C.toInt()),
                        confirmBeforeRun = item.optBoolean("confirm", false),
                        addNewline = item.optBoolean("newline", true),
                        folder = folder
                    )
                )
                if (folder != GERAL && folderList.none { it.equals(folder, ignoreCase = true) }) {
                    folderList.add(folder)
                }
            }
            return ParsedImport(out, folderList)
        }
    }
}
