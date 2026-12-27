package com.termuxbuttons.app.terminal

/**
 * Emulador de terminal VT (subset xterm/VT100 suficiente para shells reais:
 * cores 16/256/RGB, cursor, regioes de rolagem, tela alternativa,
 * scrollback, titulos OSC e bracketed paste).
 *
 * Puro Kotlin (sem Android) para poder ser testado fora do device.
 * Todas as mutacoes passam por [lock]; a [TerminalView] desenha sob o mesmo lock.
 */
class TermCell(
    var ch: Int = 0x20,          // codepoint Unicode; -1 = celula de continuacao (char largura 2)
    var fg: Int = -1,            // ARGB ou -1 = cor padrao do tema
    var bg: Int = -1,            // ARGB ou -1 = cor padrao do tema
    var attr: Int = 0
) {
    fun copyFrom(o: TermCell) {
        ch = o.ch; fg = o.fg; bg = o.bg; attr = o.attr
    }

    fun resetCell(bgColor: Int) {
        ch = 0x20; fg = -1; bg = bgColor; attr = 0
    }

    companion object {
        const val BOLD = 1
        const val DIM = 2
        const val ITALIC = 4
        const val UNDERLINE = 8
        const val BLINK = 16
        const val REVERSE = 32
        const val INVISIBLE = 64
        const val STRIKE = 128
        const val CONTINUATION = -1
    }
}

class TermLine(val cells: Array<TermCell>) {
    /** true quando esta linha continua logicamente na proxima (wrap). */
    var wrapped: Boolean = false

    fun copyResized(newCols: Int): TermLine {
        val out = TermLine(Array(newCols) { TermCell() })
        val n = minOf(cells.size, newCols)
        for (i in 0 until n) out.cells[i].copyFrom(cells[i])
        out.wrapped = wrapped
        return out
    }
}

class TerminalEmulator(initialCols: Int = 80, initialRows: Int = 24) {

    val lock = Any()

    var cols: Int = initialCols.coerceAtLeast(10)
        private set
    var rows: Int = initialRows.coerceAtLeast(5)
        private set

    var cursorX: Int = 0
        private set
    var cursorY: Int = 0
        private set

    @Volatile
    var cursorVisible: Boolean = true
        private set

    @Volatile
    var bracketedPaste: Boolean = false
        private set

    /** Meu shell; a view apenas le. */
    var inAltScreen: Boolean = false
        private set

    var title: String = ""
        private set

    var onTitleChanged: ((String) -> Unit)? = null
    var onBell: (() -> Unit)? = null
    var onClipboardText: ((String) -> Unit)? = null
    /** Chamado (na thread de leitura) apos cada [feed]; a view usa para postInvalidate(). */
    var onDataChanged: (() -> Unit)? = null

    fun poke() {
        onDataChanged?.invoke()
    }

    private val history = java.util.ArrayDeque<TermLine>()
    private var screen: Array<TermLine> = makeBuffer(rows, cols)
    private var savedMain: Array<TermLine>? = null

    private var curFg = -1
    private var curBg = -1
    private var curAttr = 0

    private var pendingWrap = false
    private var insertMode = false
    private var wrapMode = true
    private var scrollTop = 0
    private var scrollBottom = rows - 1

    private var savedX = 0
    private var savedY = 0
    private var savedFg = -1
    private var savedBg = -1
    private var savedAttr = 0
    private var savedPendingWrap = false

    private enum class State { GROUND, ESC, CSI, OSC, SKIP_STRING, CHARSET, ESC_INTERMEDIATE, HASH }

    private var state = State.GROUND
    private val csiBuf = StringBuilder()
    private val oscBuf = StringBuilder()
    private var oscEscaped = false
    private var skipEscaped = false
    private var oscOverflow = false

    // Decodificador UTF-8 incremental manual (sobrevive a sequencias partidas entre reads).
    private var utf8Pending = ByteArray(0)

    // ------------------------------------------------------------------ API

    fun clearAll() {
        synchronized(lock) {
            history.clear()
            blankAll(screen)
            cursorX = 0; cursorY = 0; pendingWrap = false
        }
    }

    fun resetAll() {
        synchronized(lock) {
            history.clear()
            inAltScreen = false
            savedMain = null
            screen = makeBuffer(rows, cols)
            cursorX = 0; cursorY = 0
            curFg = -1; curBg = -1; curAttr = 0
            pendingWrap = false
            insertMode = false
            wrapMode = true
            cursorVisible = true
            bracketedPaste = false
            scrollTop = 0; scrollBottom = rows - 1
            state = State.GROUND
            csiBuf.setLength(0); oscBuf.setLength(0)
        }
    }

    fun historySize(): Int = synchronized(lock) { history.size }

    fun totalLines(): Int = synchronized(lock) { history.size + rows }

    /** Linha absoluta (0 = mais antiga do scrollback). Chamar sob [lock] ou aceitar race benigna. */
    fun lineAt(index: Int): TermLine? {
        // historico + tela atual; leitura feita pela view sob lock na pratica
        val h = history.size
        return if (index < h) {
            var i = 0
            for (line in history) {
                if (i == index) return line
                i++
            }
            null
        } else {
            val si = index - h
            if (si in screen.indices) screen[si] else null
        }
    }

    /** Texto completo (historico + tela) para copiar/salvar a saida. */
    fun allText(): String = synchronized(lock) {
        val sb = StringBuilder()
        val total = history.size + rows
        for (idx in 0 until total) {
            val line = lineAt(idx) ?: continue
            var end = line.cells.size - 1
            while (end >= 0 && line.cells[end].ch == 0x20) end--
            for (i in 0..end) {
                val ch = line.cells[i].ch
                if (ch > 0) sb.appendCodePoint(ch)
            }
            if (idx < total - 1 && !line.wrapped) sb.append('\n')
        }
        sb.toString()
    }

    fun feed(data: ByteArray, offset: Int = 0, length: Int = data.size) {
        if (length <= 0) return
        val decoded = decodeUtf8(data, offset, length)
        if (decoded.isEmpty()) return
        synchronized(lock) {
            for (cp in decoded) processChar(cp)
        }
    }

    fun resize(newCols: Int, newRows: Int) {
        val nc = newCols.coerceAtLeast(10)
        val nr = newRows.coerceAtLeast(5)
        synchronized(lock) {
            if (nc == cols && nr == rows) return
            val oldCols = cols
            val oldRows = rows
            screen = transformBuffer(screen, oldCols, oldRows, nc, nr, pushToHistory = !inAltScreen)
            savedMain?.let { savedMain = transformBuffer(it, oldCols, oldRows, nc, nr, pushToHistory = false) }
            cols = nc; rows = nr
            cursorX = cursorX.coerceIn(0, nc - 1)
            cursorY = cursorY.coerceIn(0, nr - 1)
            if (scrollBottom > nr - 1 || scrollTop > nr - 1 || scrollTop > scrollBottom) {
                scrollTop = 0; scrollBottom = nr - 1
            }
            pendingWrap = false
        }
    }

    // ------------------------------------------------------------- UTF-8

    private fun decodeUtf8(data: ByteArray, offset: Int, length: Int): IntArray {
        val combined: ByteArray = if (utf8Pending.isNotEmpty()) {
            val c = ByteArray(utf8Pending.size + length)
            System.arraycopy(utf8Pending, 0, c, 0, utf8Pending.size)
            System.arraycopy(data, offset, c, utf8Pending.size, length)
            c
        } else {
            data.copyOfRange(offset, offset + length)
        }
        val out = ArrayList<Int>(combined.size)
        var i = 0
        while (i < combined.size) {
            val b0 = combined[i].toInt() and 0xFF
            when {
                b0 < 0x80 -> { out.add(b0); i++ }
                b0 in 0xC2..0xDF -> {
                    if (i + 1 >= combined.size) { utf8Pending = combined.copyOfRange(i, combined.size); return out.toIntArray() }
                    val b1 = combined[i + 1].toInt() and 0xFF
                    if (b1 !in 0x80..0xBF) { out.add(0xFFFD); i++ }
                    else { out.add(((b0 and 0x1F) shl 6) or (b1 and 0x3F)); i += 2 }
                }
                b0 in 0xE0..0xEF -> {
                    if (i + 2 >= combined.size) { utf8Pending = combined.copyOfRange(i, combined.size); return out.toIntArray() }
                    val b1 = combined[i + 1].toInt() and 0xFF
                    val b2 = combined[i + 2].toInt() and 0xFF
                    val cp = ((b0 and 0x0F) shl 12) or ((b1 and 0x3F) shl 6) or (b2 and 0x3F)
                    if (b1 !in 0x80..0xBF || b2 !in 0x80..0xBF || cp < 0x800 || cp in 0xD800..0xDFFF) {
                        out.add(0xFFFD); i++
                    } else { out.add(cp); i += 3 }
                }
                b0 in 0xF0..0xF4 -> {
                    if (i + 3 >= combined.size) { utf8Pending = combined.copyOfRange(i, combined.size); return out.toIntArray() }
                    val b1 = combined[i + 1].toInt() and 0xFF
                    val b2 = combined[i + 2].toInt() and 0xFF
                    val b3 = combined[i + 3].toInt() and 0xFF
                    val cp = ((b0 and 0x07) shl 18) or ((b1 and 0x3F) shl 12) or ((b2 and 0x3F) shl 6) or (b3 and 0x3F)
                    if (b1 !in 0x80..0xBF || b2 !in 0x80..0xBF || b3 !in 0x80..0xBF || cp < 0x10000 || cp > 0x10FFFF) {
                        out.add(0xFFFD); i++
                    } else { out.add(cp); i += 4 }
                }
                else -> { out.add(0xFFFD); i++ }
            }
        }
        utf8Pending = ByteArray(0)
        return out.toIntArray()
    }

    private fun ArrayList<Int>.toIntArray(): IntArray {
        val r = IntArray(size)
        for (i in indices) r[i] = this[i]
        return r
    }

    // ------------------------------------------------------------- parser

    private fun processChar(cp: Int) {
        when (state) {
            State.GROUND -> processGround(cp)
            State.ESC -> processEsc(cp)
            State.CSI -> processCsi(cp)
            State.OSC -> processOsc(cp)
            State.SKIP_STRING -> {
                if (skipEscaped) {
                    skipEscaped = false
                    if (cp == 0x5C) state = State.GROUND
                    // ESC seguido de outra coisa: continua descartando a string
                } else if (cp == 0x1B) {
                    skipEscaped = true
                } else if (cp == 0x18 || cp == 0x1A) {
                    state = State.GROUND
                }
            }
            State.CHARSET -> state = State.GROUND // consome 1 char de designacao de charset
            State.ESC_INTERMEDIATE -> state = State.GROUND
            State.HASH -> {
                if (cp == '8'.code) {
                    // DECALN: tela toda com 'E'
                    for (line in screen) for (cell in line.cells) {
                        cell.ch = 'E'.code; cell.fg = curFg; cell.bg = curBg; cell.attr = curAttr
                    }
                }
                state = State.GROUND
            }
        }
    }

    private fun processGround(cp: Int) {
        when (cp) {
            0x1B -> state = State.ESC
            0x0D -> { cursorX = 0; pendingWrap = false }
            0x0A, 0x0B, 0x0C -> { pendingWrap = false; lineFeed() }
            0x08 -> {
                if (pendingWrap) pendingWrap = false
                if (cursorX > 0) cursorX--
            }
            0x09 -> {
                pendingWrap = false
                cursorX = minOf(((cursorX / 8) + 1) * 8, cols - 1)
            }
            0x07 -> onBell?.invoke()
            0x0E, 0x0F -> Unit // lock shift: ignorado (UTF-8 sempre)
            else -> {
                if (cp >= 0x20 && cp != 0x7F) putChar(cp)
            }
        }
    }

    private fun processEsc(cp: Int) {
        state = State.GROUND
        when (cp) {
            '['.code -> { csiBuf.setLength(0); state = State.CSI }
            ']'.code -> { oscBuf.setLength(0); oscEscaped = false; oscOverflow = false; state = State.OSC }
            'P'.code, 'X'.code, '^'.code, '_'.code -> { skipEscaped = false; state = State.SKIP_STRING }
            '('.code, ')'.code, '*'.code, '+'.code -> state = State.CHARSET
            '#'.code -> state = State.HASH
            ' '.code -> state = State.ESC_INTERMEDIATE
            '7'.code -> saveCursor()
            '8'.code -> restoreCursor()
            'D'.code -> { pendingWrap = false; lineFeed() }
            'E'.code -> { pendingWrap = false; cursorX = 0; lineFeed() }
            'M'.code -> { pendingWrap = false; reverseIndex() }
            'H'.code -> Unit
            'c'.code -> resetAll()
            else -> Unit // =, >, F, l, etc.: ignorados
        }
    }

    private fun processCsi(cp: Int) {
        when {
            cp in 0x40..0x7E -> {
                state = State.GROUND
                dispatchCsi(csiBuf.toString(), cp.toChar())
                csiBuf.setLength(0)
            }
            cp in 0x20..0x3F -> {
                if (csiBuf.length < 256) csiBuf.append(cp.toChar())
            }
            cp < 0x20 -> processGround(cp) // controles dentro de CSI executam e voltam ao CSI
            else -> Unit
        }
        if (state == State.GROUND && cp < 0x20 && cp != 0x1B) {
            // processGround pode ter mudado para ESC se cp==ESC; demais casos continuam no CSI
            if (cp != 0x1B) state = State.CSI
        }
    }

    private fun processOsc(cp: Int) {
        if (oscEscaped) {
            oscEscaped = false
            if (cp == 0x5C) {
                state = State.GROUND
                if (!oscOverflow) handleOsc(oscBuf.toString())
                oscBuf.setLength(0)
                return
            }
            // ESC dentro do OSC iniciado outra sequencia: aborta e reprocessa como ESC
            state = State.ESC
            oscBuf.setLength(0)
            processEsc(cp)
            return
        }
        when (cp) {
            0x07 -> {
                state = State.GROUND
                if (!oscOverflow) handleOsc(oscBuf.toString())
                oscBuf.setLength(0)
            }
            0x1B -> oscEscaped = true
            0x18, 0x1A -> { state = State.GROUND; oscBuf.setLength(0) }
            else -> {
                if (oscBuf.length < 8192) oscBuf.appendCodePoint(cp) else oscOverflow = true
            }
        }
    }

    private fun handleOsc(payload: String) {
        val semi = payload.indexOf(';')
        val codeStr = if (semi >= 0) payload.substring(0, semi) else payload
        val rest = if (semi >= 0) payload.substring(semi + 1) else ""
        when (codeStr.toIntOrNull()) {
            0, 1, 2 -> {
                val t = rest.substringBefore(';')
                title = t
                onTitleChanged?.invoke(t)
            }
            52 -> {
                // clipboard: "c;base64" / ";base64" / "s;..."
                val parts = rest.split(';')
                val b64 = parts.lastOrNull() ?: ""
                if (b64.isNotEmpty() && b64 != "?") {
                    try {
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        onClipboardText?.invoke(String(bytes, Charsets.UTF_8))
                    } catch (_: Exception) {
                        // base64 invalido: ignora
                    }
                }
            }
            else -> Unit // 8 hyperlink, 4, etc.: ignorados
        }
    }

    // ------------------------------------------------------------- CSI

    private fun dispatchCsi(raw: String, final: Char) {
        val isPrivate = raw.startsWith("?")
        val body = raw.trimStart('?', '>', '=', '!', ' ').trimEnd(' ')
        val parts: List<Int> = if (body.isEmpty()) {
            emptyList()
        } else {
            body.split(';', ':').map { s -> if (s.isEmpty()) -1 else (s.toIntOrNull() ?: -1) }
        }
        fun p(index: Int, def: Int): Int {
            val v = parts.getOrElse(index) { -1 }
            return if (v < 0) def else v
        }
        fun count() = p(0, 1).coerceAtLeast(0)

        pendingWrap = false

        when (final) {
            '@' -> { if (!isPrivate) insertBlankChars(count()) }
            'A' -> cursorY = (cursorY - count()).coerceAtLeast(0)
            'B' -> cursorY = (cursorY + count()).coerceAtMost(rows - 1)
            'C' -> cursorX = (cursorX + count()).coerceAtMost(cols - 1)
            'D' -> cursorX = (cursorX - count()).coerceAtLeast(0)
            'E' -> { cursorY = (cursorY + count()).coerceAtMost(rows - 1); cursorX = 0 }
            'F' -> { cursorY = (cursorY - count()).coerceAtLeast(0); cursorX = 0 }
            'G', '`' -> cursorX = (count() - 1).coerceIn(0, cols - 1)
            'H', 'f' -> {
                cursorY = (p(0, 1) - 1).coerceIn(0, rows - 1)
                cursorX = (p(1, 1) - 1).coerceIn(0, cols - 1)
            }
            'I' -> cursorX = minOf(cursorX + count() * 8, cols - 1)
            'J' -> eraseInDisplay(p(0, 0))
            'K' -> eraseInLine(p(0, 0))
            'L' -> insertLines(count())
            'M' -> deleteLines(count())
            'P' -> deleteChars(count())
            'S' -> scrollUpRegion(scrollTop, scrollBottom, count())
            'T' -> scrollDownRegion(scrollTop, scrollBottom, count())
            'X' -> eraseChars(count())
            'Z' -> cursorX = maxOf(0, cursorX - count() * 8)
            'a' -> cursorX = (cursorX + count()).coerceAtMost(cols - 1)
            'b' -> repeatLastChar(count())
            'd' -> cursorY = (p(0, 1) - 1).coerceIn(0, rows - 1)
            'e' -> cursorY = (cursorY + count()).coerceAtMost(rows - 1)
            'h' -> setModes(parts, enable = true, isPrivate)
            'l' -> setModes(parts, enable = false, isPrivate)
            'm' -> if (!isPrivate) setSgr(parts)
            'r' -> {
                val top = (p(0, 1) - 1).coerceIn(0, rows - 1)
                val bottom = (p(1, rows) - 1).coerceIn(0, rows - 1)
                if (top < bottom) { scrollTop = top; scrollBottom = bottom }
                else { scrollTop = 0; scrollBottom = rows - 1 }
                cursorX = 0; cursorY = 0
            }
            's' -> saveCursor()
            'u' -> restoreCursor()
            else -> Unit // demais (n, q, t, x...): ignorados
        }
    }

    private fun setModes(parts: List<Int>, enable: Boolean, isPrivate: Boolean) {
        for (mode in parts) {
            if (mode < 0) continue
            if (!isPrivate) {
                if (mode == 4) insertMode = enable
                if (mode == 20) Unit // newline mode: LF ja rola; tty cuida do resto
                continue
            }
            when (mode) {
                25 -> cursorVisible = enable
                7 -> wrapMode = enable
                2004 -> bracketedPaste = enable
                1049 -> {
                    if (enable && !inAltScreen) {
                        saveCursor()
                        savedMain = screen
                        screen = makeBuffer(rows, cols)
                        inAltScreen = true
                    } else if (!enable && inAltScreen) {
                        savedMain?.let { screen = it }
                        savedMain = null
                        inAltScreen = false
                        restoreCursor()
                    }
                }
                1047, 47 -> {
                    if (enable && !inAltScreen) {
                        savedMain = screen
                        screen = makeBuffer(rows, cols)
                        inAltScreen = true
                    } else if (!enable && inAltScreen) {
                        savedMain?.let { screen = it }
                        savedMain = null
                        inAltScreen = false
                    }
                }
                1048 -> if (enable) saveCursor() else restoreCursor()
                6 -> Unit // origin mode nao suportado (absoluto sempre)
                else -> Unit // mouse (1000/1002/1003/1006/1015), foco (1004) etc.: ignorados
            }
        }
    }

    private fun setSgr(partsIn: List<Int>) {
        val parts = if (partsIn.isEmpty()) listOf(0) else partsIn
        var i = 0
        while (i < parts.size) {
            val code = if (parts[i] < 0) 0 else parts[i]
            when (code) {
                0 -> { curFg = -1; curBg = -1; curAttr = 0 }
                1 -> curAttr = curAttr or TermCell.BOLD
                2 -> curAttr = curAttr or TermCell.DIM
                3 -> curAttr = curAttr or TermCell.ITALIC
                4 -> curAttr = curAttr or TermCell.UNDERLINE
                5 -> curAttr = curAttr or TermCell.BLINK
                7 -> curAttr = curAttr or TermCell.REVERSE
                8 -> curAttr = curAttr or TermCell.INVISIBLE
                9 -> curAttr = curAttr or TermCell.STRIKE
                22 -> curAttr = curAttr and (TermCell.BOLD or TermCell.DIM).inv()
                23 -> curAttr = curAttr and TermCell.ITALIC.inv()
                24 -> curAttr = curAttr and TermCell.UNDERLINE.inv()
                25 -> curAttr = curAttr and TermCell.BLINK.inv()
                27 -> curAttr = curAttr and TermCell.REVERSE.inv()
                28 -> curAttr = curAttr and TermCell.INVISIBLE.inv()
                29 -> curAttr = curAttr and TermCell.STRIKE.inv()
                in 30..37 -> curFg = ANSI16[code - 30]
                38 -> {
                    val (color, consumed) = parseExtendedColor(parts, i)
                    if (color != Int.MIN_VALUE) curFg = color
                    i += consumed
                }
                39 -> curFg = -1
                in 40..47 -> curBg = ANSI16[code - 40]
                48 -> {
                    val (color, consumed) = parseExtendedColor(parts, i)
                    if (color != Int.MIN_VALUE) curBg = color
                    i += consumed
                }
                49 -> curBg = -1
                in 90..97 -> curFg = ANSI16[code - 90 + 8]
                in 100..107 -> curBg = ANSI16[code - 100 + 8]
                58 -> {
                    val (_, consumed) = parseExtendedColor(parts, i)
                    i += consumed
                }
                else -> Unit
            }
            i++
        }
    }

    /** Retorna (cor ARGB ou Int.MIN_VALUE, quantos parametros extras consumiu alem do 38/48/58). */
    private fun parseExtendedColor(parts: List<Int>, i: Int): Pair<Int, Int> {
        val kind = parts.getOrElse(i + 1) { -1 }
        return when (kind) {
            5 -> {
                val n = parts.getOrElse(i + 2) { -1 }
                if (n in 0..255) Pair(color256(n), 2) else Pair(Int.MIN_VALUE, 2)
            }
            2 -> {
                val r = parts.getOrElse(i + 2) { -1 }
                val g = parts.getOrElse(i + 3) { -1 }
                val b = parts.getOrElse(i + 4) { -1 }
                if (r in 0..255 && g in 0..255 && b in 0..255) {
                    Pair((0xFF shl 24) or (r shl 16) or (g shl 8) or b, 4)
                } else Pair(Int.MIN_VALUE, 4)
            }
            else -> Pair(Int.MIN_VALUE, 0)
        }
    }

    private fun color256(n: Int): Int {
        if (n < 16) return ANSI16[n]
        if (n < 232) {
            val v = n - 16
            val levels = intArrayOf(0, 95, 135, 175, 215, 255)
            val r = levels[(v / 36) % 6]
            val g = levels[(v / 6) % 6]
            val b = levels[v % 6]
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val gray = 8 + 10 * (n - 232)
        return (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
    }

    // ------------------------------------------------------------- operacoes de tela

    private fun putChar(cp: Int) {
        val w = charWidth(cp)
        if (w == 0) return
        if (pendingWrap) {
            pendingWrap = false
            screen[cursorY].wrapped = true
            cursorX = 0
            lineFeed()
        }
        if (w == 2 && cursorX >= cols - 1) {
            // nao cabe o char largo: escreve espaco e quebra de linha
            val cell = screen[cursorY].cells[cols - 1]
            cell.ch = 0x20; cell.fg = curFg; cell.bg = curBg; cell.attr = curAttr
            screen[cursorY].wrapped = true
            cursorX = 0
            lineFeed()
        }
        val line = screen[cursorY]
        if (insertMode) insertBlankCells(line, cursorX, w)
        val cell = line.cells[cursorX]
        cell.ch = cp; cell.fg = curFg; cell.bg = curBg; cell.attr = curAttr
        if (w == 2) {
            val cont = line.cells[cursorX + 1]
            cont.ch = TermCell.CONTINUATION; cont.fg = curFg; cont.bg = curBg; cont.attr = curAttr
        }
        val nx = cursorX + w
        if (nx >= cols) {
            if (wrapMode) {
                pendingWrap = true
                cursorX = cols - 1
            } else {
                cursorX = cols - w
            }
        } else {
            cursorX = nx
        }
    }

    private fun repeatLastChar(n: Int) {
        if (n <= 0) return
        // ultimo char nao-espaco a esquerda do cursor
        var srcX = cursorX - 1
        if (pendingWrap) srcX = cols - 1
        if (srcX < 0) return
        val src = screen[cursorY].cells[srcX]
        if (src.ch == TermCell.CONTINUATION) srcX--
        if (srcX < 0) return
        val cp = screen[cursorY].cells[srcX].ch
        if (cp == 0x20) return
        repeat(n) { putChar(cp) }
    }

    private fun lineFeed() {
        if (cursorY == scrollBottom) {
            scrollUpRegion(scrollTop, scrollBottom, 1)
        } else if (cursorY < rows - 1) {
            cursorY++
        }
    }

    private fun reverseIndex() {
        if (cursorY == scrollTop) {
            scrollDownRegion(scrollTop, scrollBottom, 1)
        } else if (cursorY > 0) {
            cursorY--
        }
    }

    private fun scrollUpRegion(top: Int, bottom: Int, nIn: Int) {
        var n = nIn
        val count = bottom - top + 1
        if (n > count) n = count
        repeat(n) {
            if (!inAltScreen && top == 0) {
                history.addLast(screen[0])
                while (history.size > MAX_HISTORY) history.removeFirst()
            }
            System.arraycopy(screen, top + 1, screen, top, bottom - top)
            screen[bottom] = makeLine(cols)
        }
    }

    private fun scrollDownRegion(top: Int, bottom: Int, nIn: Int) {
        var n = nIn
        val count = bottom - top + 1
        if (n > count) n = count
        repeat(n) {
            System.arraycopy(screen, top, screen, top + 1, bottom - top)
            screen[top] = makeLine(cols)
        }
    }

    private fun insertLines(nIn: Int) {
        if (cursorY < scrollTop || cursorY > scrollBottom) return
        val available = scrollBottom - cursorY + 1
        val n = minOf(nIn, available)
        repeat(n) {
            System.arraycopy(screen, cursorY, screen, cursorY + 1, scrollBottom - cursorY)
            screen[cursorY] = makeLine(cols)
        }
    }

    private fun deleteLines(nIn: Int) {
        if (cursorY < scrollTop || cursorY > scrollBottom) return
        val available = scrollBottom - cursorY + 1
        val n = minOf(nIn, available)
        repeat(n) {
            System.arraycopy(screen, cursorY + 1, screen, cursorY, scrollBottom - cursorY)
            screen[scrollBottom] = makeLine(cols)
        }
    }

    private fun insertBlankChars(n: Int) {
        val line = screen[cursorY]
        insertBlankCells(line, cursorX, minOf(n, cols - cursorX))
    }

    private fun insertBlankCells(line: TermLine, at: Int, n: Int) {
        if (n <= 0 || at >= cols) return
        val cells = line.cells
        val move = minOf(cols - at - n, cols - at)
        if (move > 0) System.arraycopy(cells, at, cells, at + n, move)
        for (i in at until minOf(at + n, cols)) cells[i].resetCell(curBg)
    }

    private fun deleteChars(n: Int) {
        val line = screen[cursorY]
        val cells = line.cells
        val count = minOf(n, cols - cursorX)
        if (count <= 0) return
        val move = cols - cursorX - count
        if (move > 0) System.arraycopy(cells, cursorX + count, cells, cursorX, move)
        for (i in cols - count until cols) cells[i].resetCell(curBg)
    }

    private fun eraseChars(n: Int) {
        val line = screen[cursorY]
        val end = minOf(cursorX + n, cols)
        for (i in cursorX until end) line.cells[i].resetCell(curBg)
    }

    private fun eraseInLine(mode: Int) {
        val line = screen[cursorY]
        when (mode) {
            0 -> for (i in cursorX until cols) line.cells[i].resetCell(curBg)
            1 -> for (i in 0..cursorX) line.cells[i].resetCell(curBg)
            else -> for (i in 0 until cols) line.cells[i].resetCell(curBg)
        }
    }

    private fun eraseInDisplay(mode: Int) {
        when (mode) {
            0 -> {
                eraseInLine(0)
                for (y in cursorY + 1 until rows) blankAllLine(screen[y])
            }
            1 -> {
                eraseInLine(1)
                for (y in 0 until cursorY) blankAllLine(screen[y])
            }
            2 -> for (y in 0 until rows) blankAllLine(screen[y])
            3 -> {
                for (y in 0 until rows) blankAllLine(screen[y])
                history.clear()
            }
            else -> Unit
        }
    }

    private fun saveCursor() {
        savedX = cursorX; savedY = cursorY
        savedFg = curFg; savedBg = curBg; savedAttr = curAttr
        savedPendingWrap = pendingWrap
    }

    private fun restoreCursor() {
        cursorX = savedX.coerceIn(0, cols - 1)
        cursorY = savedY.coerceIn(0, rows - 1)
        curFg = savedFg; curBg = savedBg; curAttr = savedAttr
        pendingWrap = savedPendingWrap
    }

    // ------------------------------------------------------------- helpers

    private fun makeLine(lineCols: Int) = TermLine(Array(lineCols) { TermCell() })

    private fun makeBuffer(r: Int, c: Int): Array<TermLine> = Array(r) { makeLine(c) }

    private fun blankAllLine(line: TermLine) {
        for (cell in line.cells) cell.resetCell(-1)
        line.wrapped = false
    }

    private fun blankAll(buf: Array<TermLine>) {
        for (line in buf) blankAllLine(line)
    }

    private fun transformBuffer(
        old: Array<TermLine>,
        oldCols: Int,
        oldRows: Int,
        newCols: Int,
        newRows: Int,
        pushToHistory: Boolean
    ): Array<TermLine> {
        val out = makeBuffer(newRows, newCols)
        val srcStart = if (newRows < oldRows) oldRows - newRows else 0
        val dstStart = if (newRows > oldRows) newRows - oldRows else 0
        if (pushToHistory && newRows < oldRows) {
            for (i in 0 until srcStart) {
                history.addLast(old[i].copyResized(newCols))
                while (history.size > MAX_HISTORY) history.removeFirst()
            }
        }
        val copyCount = minOf(oldRows - srcStart, newRows - dstStart)
        for (i in 0 until copyCount) {
            out[dstStart + i] = old[srcStart + i].copyResized(newCols)
        }
        return out
    }

    companion object {
        const val MAX_HISTORY = 4000

        val ANSI16: IntArray = intArrayOf(
            0xFF000000.toInt(), 0xFFCD0000.toInt(), 0xFF00CD00.toInt(), 0xFFCDCD00.toInt(),
            0xFF0000EE.toInt(), 0xFFCD00CD.toInt(), 0xFF00CDCD.toInt(), 0xFFE5E5E5.toInt(),
            0xFF7F7F7F.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFFFFFF00.toInt(),
            0xFF5C5CFF.toInt(), 0xFFFF00FF.toInt(), 0xFF00FFFF.toInt(), 0xFFFFFFFF.toInt()
        )

        fun charWidth(cp: Int): Int {
            if (cp == 0) return 0
            if (cp in 0x0300..0x036F || cp in 0xFE00..0xFE0F || cp == 0x200D || cp == 0x200B) return 0
            if (cp < 0x1100) return 1
            return if (
                cp in 0x1100..0x115F ||
                cp in 0x2329..0x232A ||
                cp in 0x2E80..0x303E ||
                cp in 0x3041..0x33FF ||
                cp in 0x3400..0x4DBF ||
                cp in 0x4E00..0x9FFF ||
                cp in 0xA000..0xA4CF ||
                cp in 0xAC00..0xD7A3 ||
                cp in 0xF900..0xFAFF ||
                cp in 0xFE10..0xFE19 ||
                cp in 0xFE30..0xFE6F ||
                cp in 0xFF00..0xFF60 ||
                cp in 0xFFE0..0xFFE6 ||
                cp in 0x1F300..0x1F64F ||
                cp in 0x1F680..0x1F6FF ||
                cp in 0x1F900..0x1F9FF ||
                cp in 0x1FA70..0x1FAFF ||
                cp in 0x20000..0x2FFFD ||
                cp in 0x30000..0x3FFFD
            ) 2 else 1
        }
    }
}
