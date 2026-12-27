package com.termuxbuttons.app.terminal

import android.content.Context
import android.os.Build
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

/**
 * Instala e mantem a mini-distro embarcada no APK:
 * BusyBox estatico (de [`assets/busybox/<abi>/busybox`], projeto meefik/busybox,
 * GPLv2 - ver THIRD_PARTY_LICENSES) + symlinks dos applets + `pkg` + perfil.
 *
 * Layout (dentro do diretorio privado do app):
 *   files/usr/     -> PREFIX (bin/busybox, bin/<applets>, lib, etc)
 *   files/home/    -> HOME do usuario
 *   files/tmp/     -> TMPDIR
 */
object DistroManager {

    private const val VERSION = "1"

    fun prefixDir(context: Context): File = File(context.filesDir, "usr")
    fun homeDir(context: Context): File = File(context.filesDir, "home")
    fun tmpDir(context: Context): File = File(context.filesDir, "tmp")
    fun busyboxFile(context: Context): File = File(prefixDir(context), "bin/busybox")
    private fun markerFile(context: Context): File = File(prefixDir(context), ".installed")

    fun isInstalled(context: Context): Boolean {
        val bb = busyboxFile(context)
        return bb.isFile && bb.canExecute() && markerFile(context).isFile &&
            runCatching { markerFile(context).readText().trim() }.getOrDefault("") == VERSION
    }

    private fun statePrefs(context: Context) =
        context.getSharedPreferences("distro_state", Context.MODE_PRIVATE)

    /** Marca o BusyBox como nao executavel neste aparelho (shell cai para /system/bin/sh). */
    fun markBusyboxBroken(context: Context) {
        statePrefs(context).edit()
            .putBoolean("broken", true)
            .putBoolean("verified", false)
            .apply()
    }

    fun isBusyboxBroken(context: Context): Boolean =
        statePrefs(context).getBoolean("broken", false)

    /**
     * Testa de verdade se o binario BusyBox consegue executar neste aparelho
     * (Android 10+ bloqueia execve da pasta do app para targetSdk >= 29 ->
     *  era a causa do erro 127). Resultado fica cacheado nas preferencias.
     * BLOQUEANTE: chamar fora da main thread.
     */
    fun busyboxWorks(context: Context): Boolean {
        val prefs = statePrefs(context)
        if (prefs.getBoolean("broken", false)) return false
        if (prefs.getBoolean("verified", false)) return busyboxFile(context).isFile
        val bb = busyboxFile(context)
        if (!bb.isFile) return false
        return try {
            val proc = ProcessBuilder(bb.absolutePath, "echo", "tb-ok")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            val finished = proc.waitFor(3, TimeUnit.SECONDS)
            if (!finished) proc.destroy()
            val ok = finished && proc.exitValue() == 0 && out.contains("tb-ok")
            prefs.edit()
                .putBoolean("verified", ok)
                .putBoolean("broken", !ok)
                .apply()
            ok
        } catch (_: Exception) {
            // IOException no start(): execve negado neste aparelho/versao
            prefs.edit().putBoolean("broken", true).putBoolean("verified", false).apply()
            false
        }
    }

    private fun assetAbi(): String {
        for (abi in Build.SUPPORTED_ABIS) {
            if (abi in SUPPORTED_ABIS) return abi
        }
        return "arm64-v8a"
    }

    /**
     * Instalacao completa. BLOQUEANTE: chamar fora da main thread.
     * Retorna true se a mini-distro ficou pronta.
     */
    fun install(context: Context, onProgress: (String) -> Unit = {}): Boolean {
        return try {
            val prefix = prefixDir(context)
            val home = homeDir(context)
            val tmp = tmpDir(context)
            val bin = File(prefix, "bin")
            File(prefix, "lib").mkdirs()
            File(prefix, "etc").mkdirs()
            home.mkdirs()
            tmp.mkdirs()
            bin.mkdirs()

            onProgress("Extraindo BusyBox (${assetAbi()})...")
            val busybox = File(bin, "busybox")
            val tmpBin = File(bin, "busybox.tmp")
            context.assets.open("busybox/${assetAbi()}/busybox").use { input ->
                tmpBin.outputStream().use { out -> input.copyTo(out) }
            }
            tmpBin.setExecutable(true, false)
            tmpBin.setReadable(true, false)
            if (busybox.exists()) busybox.delete()
            if (!tmpBin.renameTo(busybox)) {
                tmpBin.copyTo(busybox, overwrite = true)
                tmpBin.delete()
            }
            busybox.setExecutable(true, false)
            busybox.setReadable(true, false)

            onProgress("Criando links dos comandos do sistema...")
            linkApplets(busybox, bin)

            onProgress("Instalando gerenciador de pacotes (pkg)...")
            writeScriptFromAsset(context, "scripts/pkg.sh", File(bin, "pkg"), context)
            File(bin, "pkg").setExecutable(true, false)

            onProgress("Configurando seu perfil...")
            writeProfile(context)

            markerFile(context).writeText(VERSION)
            statePrefs(context).edit()
                .putBoolean("verified", false)
                .putBoolean("broken", false)
                .apply()
            if (busyboxWorks(context)) {
                onProgress("Mini-distro pronta!")
            } else {
                onProgress("BusyBox nao executou neste aparelho; usando o shell do Android.")
            }
            true
        } catch (t: Throwable) {
            onProgress("Erro ao instalar a mini-distro: ${t.message}")
            false
        }
    }

    /** Garante instalacao; idempotente e barato quando ja instalada. */
    fun ensureInstalled(context: Context, onProgress: (String) -> Unit = {}): Boolean {
        if (isInstalled(context)) {
            // recria perfil/pkg caso o usuario tenha apagado algo
            runCatching {
                if (!File(homeDir(context), ".profile").isFile) writeProfile(context)
                val pkg = File(prefixDir(context), "bin/pkg")
                if (!pkg.isFile) {
                    writeScriptFromAsset(context, "scripts/pkg.sh", pkg, context)
                    pkg.setExecutable(true, false)
                }
            }
            return true
        }
        return install(context, onProgress)
    }

    fun reinstall(context: Context, onProgress: (String) -> Unit = {}): Boolean {
        runCatching { prefixDir(context).deleteRecursively() }
        return install(context, onProgress)
    }

    fun uninstall(context: Context) {
        runCatching { prefixDir(context).deleteRecursively() }
    }

    private fun linkApplets(busybox: File, bin: File) {
        val names = mutableSetOf<String>()
        try {
            val process = ProcessBuilder(busybox.absolutePath, "--list")
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().readLines()
            process.waitFor()
            for (line in out) {
                val name = line.trim()
                if (name.isNotEmpty() && !name.contains('/') && !name.contains(' ') && name != "busybox") {
                    names.add(name)
                }
            }
        } catch (_: Throwable) {
            // usa a lista embutida abaixo
        }
        if (names.isEmpty()) names.addAll(FALLBACK_APPLETS)
        for (name in names) {
            try {
                val link = Paths.get(bin.absolutePath, name)
                if (Files.isSymbolicLink(link) || Files.exists(link)) {
                    Files.deleteIfExists(link)
                }
                Files.createSymbolicLink(link, Paths.get("busybox"))
            } catch (_: Throwable) {
                // applet duplicado/invalido: ignora
            }
        }
    }

    private fun writeScriptFromAsset(context: Context, assetPath: String, dest: File, ctx: Context) {
        val template = context.assets.open(assetPath).bufferedReader().readText()
        val content = template.replace("__PREFIX__", prefixDir(ctx).absolutePath)
        dest.parentFile?.mkdirs()
        dest.writeText(content)
    }

    private fun writeProfile(context: Context) {
        val home = homeDir(context)
        home.mkdirs()
        runCatching {
            val template = context.assets.open("scripts/profile.sh").bufferedReader().readText()
            val content = template.replace("__PREFIX__", prefixDir(context).absolutePath)
            File(home, ".profile").writeText(content)
        }
        // mantem um marcador de boas-vindas
        val readme = File(home, "LEIA-ME.txt")
        if (!readme.exists()) {
            readme.writeText(
                """
                Bem-vindo ao Termux Buttons!
                =============================

                Voce esta numa mini-distro Linux (BusyBox) dentro do Android.
                - PREFIX (sistema): ${prefixDir(context).absolutePath}
                - HOME (seus arquivos): ${home.absolutePath}

                Comandos uteis: ls, cd, cp, mv, rm, mkdir, cat, vi, grep, sed, awk,
                tar, unzip, wget, httpd, ps, df, top, clear...

                Gerenciador de pacotes:
                  pkg help
                  pkg install <url-de-binario> [nome]
                  pkg update

                Dica: crie botoes na aba Botoes para automatizar comandos!
                """.trimIndent()
            )
        }
    }

    /** Comando (argv + env) para abrir o shell interativo da mini-distro. */
    fun shellCommand(context: Context): Pair<Array<String>, Array<String>> {
        val prefix = prefixDir(context)
        val home = homeDir(context)
        tmpDir(context).mkdirs()
        home.mkdirs()
        val busybox = busyboxFile(context)
        val useBusybox = busybox.isFile && busybox.canExecute() && !isBusyboxBroken(context)
        val argv = if (useBusybox) {
            arrayOf(busybox.absolutePath, "sh", "-i")
        } else {
            arrayOf("/system/bin/sh", "-i")
        }
        val path = "${prefix.absolutePath}/bin:/system/bin:/system/xbin"
        val env = arrayOf(
            "HOME=${home.absolutePath}",
            "PREFIX=${prefix.absolutePath}",
            "PATH=$path",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "LC_ALL=C.UTF-8",
            "ENV=${File(home, ".profile").absolutePath}",
            "SHELL=${if (useBusybox) busybox.absolutePath else "/system/bin/sh"}",
            "TMPDIR=${tmpDir(context).absolutePath}",
            "LD_LIBRARY_PATH=${prefix.absolutePath}/lib",
            "USER=user",
            "LOGNAME=user",
            "HOSTNAME=termux-buttons",
            "COLORTERM=truecolor"
        )
        return Pair(argv, env)
    }

    fun usingBusybox(context: Context): Boolean {
        val bb = busyboxFile(context)
        return bb.isFile && bb.canExecute() && !isBusyboxBroken(context)
    }

    private val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    private val FALLBACK_APPLETS = listOf(
        "sh", "ash", "ls", "cp", "mv", "rm", "mkdir", "rmdir", "cat", "echo", "printf",
        "grep", "sed", "awk", "vi", "more", "less", "head", "tail", "wc", "sort", "uniq",
        "find", "xargs", "tar", "gzip", "gunzip", "unzip", "wget", "ps", "df", "du", "free",
        "top", "kill", "chmod", "chown", "ln", "touch", "pwd", "cd", "clear", "env", "uname",
        "date", "sleep", "tee", "tr", "cut", "base64", "md5sum", "sha256sum", "hexdump",
        "od", "strings", "basename", "dirname", "realpath", "readlink", "seq", "yes", "true",
        "false", "test", "expr", "id", "whoami", "hostname", "ifconfig", "netstat", "ping",
        "traceroute", "nslookup", "httpd", "ftpget", "ftpput", "telnet", "nc", "watch",
        "dmesg", "mount", "umount", "mkfifo", "timeout", "nice", "nohup", "setsid",
        "install", "mktemp", "od", "patch", "diff", "cmp", "split", "dd", "gzip", "zcat"
    )
}
