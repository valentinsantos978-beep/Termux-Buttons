package com.termuxbuttons.app.terminal

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Dono da sessao de terminal: PTY + thread de leitura -> [TerminalEmulator].
 * A aba Botoes e o Explorador usam [sendCommand] para despejar comandos aqui.
 */
class ShellSession(private val appContext: Context) {

    val emulator = TerminalEmulator()

    init {
        // OSC 52: programas no terminal podem escrever na area de transferencia
        emulator.onClipboardText = { text ->
            runCatching {
                val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("terminal", text))
            }
        }
    }

    var running by mutableStateOf(false)
        private set

    var exitCode by mutableStateOf<Int?>(null)
        private set

    var loadError by mutableStateOf<String?>(null)
        private set

    var startedAtMillis by mutableStateOf(0L)
        private set

    var shellLabel by mutableStateOf("shell do Android")
        private set

    @Volatile
    private var lastUsedBusybox: Boolean = false

    @Volatile
    private var fd: Int = -1

    @Volatile
    private var generation: Int = 0

    @Volatile
    private var lastCols = 80

    @Volatile
    private var lastRows = 24

    private val writeLock = Any()

    val isUsingBusybox: Boolean
        get() = DistroManager.usingBusybox(appContext)

    @Synchronized
    fun start(cols: Int = lastCols, rows: Int = lastRows): Boolean {
        if (running) {
            resize(cols, rows)
            return true
        }
        lastCols = cols.coerceAtLeast(10)
        lastRows = rows.coerceAtLeast(5)

        if (!NativePty.loaded) {
            loadError = NativePty.loadError ?: "libpty.so nao carregou"
            emulator.feed(
                ("\r\n[Termux Buttons] ERRO: $loadError\r\n").toByteArray(Charsets.UTF_8)
            )
            return false
        }
        loadError = null

        // instalacao rapida se necessario (barato quando ja instalada)
        runCatching { DistroManager.ensureInstalled(appContext) }

        val (argv, env) = DistroManager.shellCommand(appContext)
        lastUsedBusybox = argv[0].endsWith("busybox")
        shellLabel = if (lastUsedBusybox) "BusyBox sh" else "/system/bin/sh"
        val startTs = System.currentTimeMillis()
        startedAtMillis = startTs
        val cwd = DistroManager.homeDir(appContext).absolutePath

        val newFd = NativePty.nativeCreate(lastCols, lastRows, argv, env, cwd)
        if (newFd < 0) {
            loadError = "Nao foi possivel abrir o PTY (nativeCreate retornou -1)"
            emulator.feed(("\r\n[Termux Buttons] ERRO: $loadError\r\n").toByteArray(Charsets.UTF_8))
            return false
        }

        val gen: Int
        synchronized(writeLock) {
            fd = newFd
            generation++
            gen = generation
        }
        running = true
        exitCode = null

        val thread = Thread({
            val buf = ByteArray(8192)
            try {
                while (true) {
                    val n = NativePty.nativeRead(newFd, buf)
                    if (n > 0) {
                        emulator.feed(buf, 0, n)
                    } else {
                        break
                    }
                }
            } catch (_: Throwable) {
                // fd fechado durante restart: sai do loop
            }
            val code = runCatching { NativePty.nativeWait(newFd) }.getOrDefault(-1)
            runCatching { NativePty.nativeClose(newFd) }
            synchronized(writeLock) {
                if (generation == gen) {
                    fd = -1
                    running = false
                    exitCode = code
                }
            }
            // Morte rapida com 127 usando BusyBox = execve negado pela ROM.
            // Marca o binario como quebrado e reinicia com /system/bin/sh.
            val elapsed = System.currentTimeMillis() - startTs
            if (generation == gen && lastUsedBusybox && code == 127 && elapsed < 4000) {
                DistroManager.markBusyboxBroken(appContext)
                emulator.feed(
                    ("\r\n[Termux Buttons] O BusyBox nao executou neste aparelho (erro 127).\r\n" +
                        "[Termux Buttons] Reiniciando com o shell do Android...\r\n").toByteArray(Charsets.UTF_8)
                )
                Thread({
                    Thread.sleep(400)
                    restart()
                }, "pty-fallback").start()
            }
        }, "pty-reader-$gen")
        thread.isDaemon = true
        thread.start()
        return true
    }

    fun write(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        synchronized(writeLock) {
            val current = fd
            if (current < 0 || !NativePty.loaded) return
            runCatching { NativePty.nativeWrite(current, bytes) }
        }
    }

    fun writeText(text: String) {
        write(text.toByteArray(Charsets.UTF_8))
    }

    /**
     * Executa um comando vindo de fora (botao/explorador):
     * garante a sessao viva, manda o comando e, se [execute], um Enter.
     */
    fun sendCommand(command: String, execute: Boolean = true) {
        if (!running) {
            start(lastCols, lastRows)
        }
        val text = if (execute && !command.endsWith("\n")) command + "\n" else command
        writeText(text)
    }

    fun resize(cols: Int, rows: Int) {
        lastCols = cols.coerceAtLeast(10)
        lastRows = rows.coerceAtLeast(5)
        synchronized(writeLock) {
            val current = fd
            if (current >= 0 && NativePty.loaded) {
                runCatching { NativePty.nativeResize(current, lastCols, lastRows) }
            }
        }
    }

    fun restart() {
        closeInternal()
        start(lastCols, lastRows)
    }

    private fun closeInternal() {
        val oldFd: Int
        synchronized(writeLock) {
            oldFd = fd
            fd = -1
            generation++
            running = false
        }
        if (oldFd >= 0 && NativePty.loaded) {
            runCatching { NativePty.nativeClose(oldFd) }
        }
    }

    fun clearScreen() {
        synchronized(emulator.lock) {
            emulator.clearAll()
        }
    }

    fun dispose() {
        closeInternal()
    }
}
