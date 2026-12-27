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
    val icon: String = "▶",
    val color: Int = 0xFF00C48C.toInt(),
    val confirmBeforeRun: Boolean = false,
    val addNewline: Boolean = true
)

/** Persistencia dos botoes em buttons.json (dentro do filesDir). */
class ButtonsStore(context: Context) {

    private val file: File = File(context.filesDir, "buttons.json")

    var buttons by mutableStateOf<List<ActionButton>>(load())
        private set

    private fun load(): List<ActionButton> {
        return try {
            if (!file.isFile) {
                val presets = defaultButtons()
                file.writeText(toJson(presets))
                presets
            } else {
                fromJson(file.readText())
            }
        } catch (_: Exception) {
            defaultButtons()
        }
    }

    fun update(newButtons: List<ActionButton>) {
        buttons = newButtons
        runCatching { file.writeText(toJson(newButtons)) }
    }

    fun resetToDefaults() = update(defaultButtons())

    companion object {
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

        val EMOJI_CHOICES: List<String> = listOf(
            "▶", "⚡", "🚀", "📂", "📁", "📄", "🧹", "ℹ️", "🔄", "🌐",
            "🐍", "💾", "📋", "🔧", "📦", "🎵", "🖼️", "🐧", "💻", "🔐",
            "📥", "📤", "⏰", "🔍", "📝", "🎮", "🤖", "🐙", "☕", "🌍",
            "⚙️", "🔥", "⭐", "🎯", "🧪", "📡", "🛠️", "🔋", "📊", "🎨"
        )

        fun defaultButtons(): List<ActionButton> = listOf(
            ActionButton(
                name = "Ir para /sdcard",
                command = "cd /sdcard",
                icon = "📂",
                color = 0xFF3B82F6.toInt()
            ),
            ActionButton(
                name = "Listar arquivos",
                command = "ls -la",
                icon = "📁",
                color = 0xFF06B6D4.toInt()
            ),
            ActionButton(
                name = "Limpar a tela",
                command = "clear",
                icon = "🧹",
                color = 0xFF8B5CF6.toInt()
            ),
            ActionButton(
                name = "Info do sistema",
                command = "echo \"=== Sistema ===\"; uname -a; df -h; free -m 2>/dev/null || busybox free -m",
                icon = "ℹ️",
                color = 0xFF00C48C.toInt()
            ),
            ActionButton(
                name = "Atualizar a distro",
                command = "pkg update",
                icon = "🔄",
                color = 0xFF84CC16.toInt()
            ),
            ActionButton(
                name = "Meu IP publico",
                command = "wget -qO- https://ifconfig.me; echo",
                icon = "🌐",
                color = 0xFFEC4899.toInt(),
                confirmBeforeRun = true
            ),
            ActionButton(
                name = "Python",
                command = "python3 --version || python --version || echo \"Python nao instalado. Instale com: pkg install <url>\"",
                icon = "🐍",
                color = 0xFFF59E0B.toInt()
            ),
            ActionButton(
                name = "Processos",
                command = "ps aux 2>/dev/null || ps",
                icon = "📋",
                color = 0xFFF97316.toInt()
            ),
            ActionButton(
                name = "Reiniciar o shell",
                command = "exec sh -i",
                icon = "🚀",
                color = 0xFFEF4444.toInt(),
                confirmBeforeRun = true
            ),
            ActionButton(
                name = "Ajuda da distro",
                command = "pkg help",
                icon = "🐧",
                color = 0xFF64748B.toInt()
            )
        )

        fun toJson(buttons: List<ActionButton>): String {
            val arr = JSONArray()
            for (b in buttons) {
                val obj = JSONObject()
                obj.put("id", b.id)
                obj.put("name", b.name)
                obj.put("command", b.command)
                obj.put("icon", b.icon)
                obj.put("color", b.color)
                obj.put("confirm", b.confirmBeforeRun)
                obj.put("newline", b.addNewline)
                arr.put(obj)
            }
            return arr.toString(2)
        }

        fun fromJson(text: String): List<ActionButton> {
            val trimmed = text.trim()
            val arr = JSONArray(trimmed)
            val out = mutableListOf<ActionButton>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name").trim()
                val command = obj.optString("command")
                if (name.isEmpty() || command.isEmpty()) continue
                out.add(
                    ActionButton(
                        id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                        name = name,
                        command = command,
                        icon = obj.optString("icon", "▶").ifEmpty { "▶" },
                        color = obj.optInt("color", 0xFF00C48C.toInt()),
                        confirmBeforeRun = obj.optBoolean("confirm", false),
                        addNewline = obj.optBoolean("newline", true)
                    )
                )
            }
            return out
        }
    }
}
