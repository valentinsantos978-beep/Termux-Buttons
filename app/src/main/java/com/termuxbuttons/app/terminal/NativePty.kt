package com.termuxbuttons.app.terminal

/**
 * Ponte para a biblioteca nativa `libpty.so` (ver cpp/pty.cpp).
 * Os metodos @JvmStatic geram os simbolos JNI esperados pela lib.
 */
class NativePty {
    companion object {
        @Volatile
        var loaded: Boolean = false
            private set

        @Volatile
        var loadError: String? = null
            private set

        init {
            try {
                System.loadLibrary("pty")
                loaded = true
            } catch (t: Throwable) {
                loadError = "Falha ao carregar libpty.so: ${t.message}"
                loaded = false
            }
        }

        /** Cria o PTY e executa argv (ex.: [busybox, "sh", "-i"]). Retorna o fd master ou -1. */
        @JvmStatic
        external fun nativeCreate(
            cols: Int,
            rows: Int,
            argv: Array<String>,
            envp: Array<String>,
            cwd: String
        ): Int

        @JvmStatic
        external fun nativeWrite(fd: Int, data: ByteArray): Int

        /** Le ate encher o buffer (bloqueante). Retorna bytes lidos, 0 = EOF, <0 = erro. */
        @JvmStatic
        external fun nativeRead(fd: Int, buffer: ByteArray): Int

        @JvmStatic
        external fun nativeResize(fd: Int, cols: Int, rows: Int)

        /** Espera o filho terminar e devolve o codigo de saida (128+sinal se morto por sinal). */
        @JvmStatic
        external fun nativeWait(fd: Int): Int

        /** Mata a sessao (SIGHUP/SIGTERM/SIGKILL) e fecha o fd. */
        @JvmStatic
        external fun nativeClose(fd: Int)
    }
}
