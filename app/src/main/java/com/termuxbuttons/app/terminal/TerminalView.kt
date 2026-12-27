package com.termuxbuttons.app.terminal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * View que desenha o [TerminalEmulator] e captura teclado/IME/gestos.
 * Pitch: toque = teclado, arrastar = rolar historico, pinch = fonte,
 * pressionar e arrastar = selecionar texto (copiado via callback).
 */
class TerminalView(context: Context, val emulator: TerminalEmulator) : android.view.View(context) {

    var inputListener: ((ByteArray) -> Unit)? = null
    var onTap: (() -> Unit)? = null
    var onSelectionChanged: ((String?) -> Unit)? = null
    var onGeometryChanged: ((cols: Int, rows: Int) -> Unit)? = null
    var onModifiersCleared: (() -> Unit)? = null
    var onFontSizePinched: ((Float) -> Unit)? = null

    @Volatile
    var ctrlActive: Boolean = false

    @Volatile
    var altActive: Boolean = false

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        color = COLOR_FG
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    var fontSizeSp: Float = 13.5f
        private set

    private var charWidthPx: Float = 1f
    private var charHeightPx: Float = 2f

    /** Linhas acima do fundo (0 = colado no fim, comportamento "live"). */
    @Volatile
    private var scrollOffsetLines: Int = 0

    private var scrollAccumPx: Float = 0f

    // selecao em coordenadas absolutas de linha (historico + tela)
    private var selStartLine = -1
    private var selStartCol = 0
    private var selEndLine = -1
    private var selEndCol = 0
    private var selectionActive = false

    @Volatile
    private var lastFirstVisible: Int = 0

    private var cursorBlinkOn = true
    private val blinkHandler = Handler(Looper.getMainLooper())
    private val blinkRunnable = object : Runnable {
        override fun run() {
            cursorBlinkOn = !cursorBlinkOn
            invalidate()
            blinkHandler.postDelayed(this, 600L)
        }
    }

    private var velocityTracker: VelocityTracker? = null
    private var flingVelocityY: Float = 0f
    private val flingRunnable = object : Runnable {
        override fun run() {
            if (abs(flingVelocityY) < 60f) return
            val dy = flingVelocityY * 0.016f
            applyScrollPx(-dy)
            flingVelocityY *= 0.92f
            blinkHandler.postDelayed(this, 16L)
        }
    }

    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var moved = false
    private var longPressed = false

    private val longPressRunnable = Runnable {
        longPressed = true
        beginSelectionAt(downX, downY)
    }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) = longPressRunnable.run()
    })

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val newSize = (fontSizeSp * detector.scaleFactor).coerceIn(9f, 26f)
            setFontSizeSp(newSize)
            onFontSizePinched?.invoke(newSize)
            return true
        }
    })

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(COLOR_BG)
        computeCharMetrics()
        gestureDetector.setOnDoubleTapListener(null)
    }

    // ------------------------------------------------------------ configuracao

    fun setFontSizeSp(sp: Float) {
        val clamped = sp.coerceIn(9f, 26f)
        if (clamped == fontSizeSp) return
        fontSizeSp = clamped
        computeCharMetrics()
        requestLayout()
        invalidate()
    }

    private fun computeCharMetrics() {
        val scaledDensity = resources.displayMetrics.scaledDensity
        textPaint.textSize = fontSizeSp * scaledDensity
        val ten = textPaint.measureText("0000000000")
        charWidthPx = if (ten > 0f) ten / 10f else textPaint.textSize * 0.6f
        val fm = textPaint.fontMetrics
        charHeightPx = (fm.descent - fm.ascent) + fm.leading.coerceAtLeast(0f)
        if (charHeightPx <= 0f) charHeightPx = textPaint.textSize * 1.3f
    }

    fun showSoftKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideSoftKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }

    fun scrollToBottom() {
        scrollOffsetLines = 0
        scrollAccumPx = 0f
        invalidate()
    }

    fun clearSelection() {
        selectionActive = false
        selStartLine = -1; selEndLine = -1
        onSelectionChanged?.invoke(null)
        invalidate()
    }

    fun pasteText(text: String) {
        if (text.isEmpty()) return
        val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
        var toSend = normalized
        if (emulator.bracketedPaste) {
            toSend = "\u001B[200~$normalized\u001B[201~"
        }
        sendBytes(toSend.toByteArray(Charsets.UTF_8))
        scrollToBottom()
    }

    fun sendBytes(bytes: ByteArray) {
        inputListener?.invoke(bytes)
    }

    fun sendText(text: String) {
        sendBytes(text.toByteArray(Charsets.UTF_8))
    }

    // ------------------------------------------------------------ dimensoes

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0 || charWidthPx <= 0f || charHeightPx <= 0f) return
        val newCols = (w / charWidthPx).toInt().coerceAtLeast(10)
        val newRows = (h / charHeightPx).toInt().coerceAtLeast(5)
        if (newCols != emulator.cols || newRows != emulator.rows) {
            emulator.resize(newCols, newRows)
            onGeometryChanged?.invoke(newCols, newRows)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        blinkHandler.postDelayed(blinkRunnable, 600L)
    }

    override fun onDetachedFromWindow() {
        blinkHandler.removeCallbacks(blinkRunnable)
        blinkHandler.removeCallbacks(flingRunnable)
        blinkHandler.removeCallbacks(longPressRunnable)
        super.onDetachedFromWindow()
    }

    // ------------------------------------------------------------ desenho

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (charWidthPx <= 0f || charHeightPx <= 0f) return
        val fm = textPaint.fontMetrics
        synchronized(emulator.lock) {
            val hist = emulator.historySize()
            val total = hist + emulator.rows
            val visibleRows = minOf(emulator.rows, (height / charHeightPx).toInt().coerceAtLeast(1))
            val maxOffset = maxOf(0, total - visibleRows)
            if (scrollOffsetLines > maxOffset) scrollOffsetLines = maxOffset
            val firstVisible = (total - visibleRows - scrollOffsetLines).coerceIn(0, maxOffset)
            lastFirstVisible = firstVisible

            canvas.drawColor(COLOR_BG)

            // normaliza selecao
            var selFromLine = -1; var selFromCol = 0; var selToLine = -1; var selToCol = 0
            if (selectionActive && selStartLine >= 0) {
                if (selStartLine < selEndLine || (selStartLine == selEndLine && selStartCol <= selEndCol)) {
                    selFromLine = selStartLine; selFromCol = selStartCol
                    selToLine = selEndLine; selToCol = selEndCol
                } else {
                    selFromLine = selEndLine; selFromCol = selEndCol
                    selToLine = selStartLine; selToCol = selStartCol
                }
            }

            for (rowIdx in 0 until visibleRows) {
                val absLine = firstVisible + rowIdx
                val line = emulator.lineAt(absLine) ?: continue
                val top = rowIdx * charHeightPx
                val baseline = top - fm.ascent
                val limit = minOf(line.cells.size, emulator.cols)
                var col = 0
                while (col < limit) {
                    val cell = line.cells[col]
                    if (cell.ch == TermCell.CONTINUATION) { col++; continue }
                    // resolve estilo
                    var fg = if (cell.fg != -1) cell.fg else COLOR_FG
                    var bg = if (cell.bg != -1) cell.bg else COLOR_BG
                    val attr = cell.attr
                    if (attr and TermCell.REVERSE != 0) {
                        val tmp = fg; fg = bg; bg = tmp
                    }
                    if (attr and TermCell.INVISIBLE != 0) fg = bg
                    if (attr and TermCell.DIM != 0) fg = dimColor(fg)

                    // inicio do run com mesmo estilo
                    val runStart = col
                    val sb = StringBuilder()
                    var runCol = col
                    while (runCol < limit) {
                        val c = line.cells[runCol]
                        if (c.ch == TermCell.CONTINUATION) { runCol++; continue }
                        var f2 = if (c.fg != -1) c.fg else COLOR_FG
                        var b2 = if (c.bg != -1) c.bg else COLOR_BG
                        if (c.attr and TermCell.REVERSE != 0) { val t = f2; f2 = b2; b2 = t }
                        if (c.attr and TermCell.INVISIBLE != 0) f2 = b2
                        if (c.attr and TermCell.DIM != 0) f2 = dimColor(f2)
                        if (f2 != fg || b2 != bg || c.attr != attr) break
                        sb.appendCodePoint(c.ch)
                        runCol++
                    }
                    val runEndExclusive = runCol
                    val x0 = runStart * charWidthPx
                    val x1 = runEndExclusive * charWidthPx

                    if (bg != COLOR_BG) {
                        bgPaint.color = bg
                        canvas.drawRect(x0, top, x1, top + charHeightPx, bgPaint)
                    }
                    // overlay de selecao para o trecho desta linha
                    if (selFromLine >= 0 && absLine in selFromLine..selToLine) {
                        val sCol = if (absLine == selFromLine) selFromCol else 0
                        val eCol = if (absLine == selToLine) selToCol else emulator.cols - 1
                        val sx0 = maxOf(runStart, sCol) * charWidthPx
                        val sx1 = (minOf(runEndExclusive - 1, eCol) + 1) * charWidthPx
                        if (sx1 > sx0 && sx0 < x1 && sx1 > x0) {
                            bgPaint.color = COLOR_SELECTION
                            canvas.drawRect(maxOf(sx0, x0), top, minOf(sx1, x1), top + charHeightPx, bgPaint)
                        }
                    }

                    textPaint.color = fg
                    textPaint.isFakeBoldText = attr and TermCell.BOLD != 0
                    textPaint.textSkewX = if (attr and TermCell.ITALIC != 0) -0.25f else 0f
                    textPaint.isUnderlineText = attr and TermCell.UNDERLINE != 0
                    textPaint.isStrikeThruText = attr and TermCell.STRIKE != 0
                    if (sb.isNotEmpty()) {
                        canvas.drawText(sb.toString(), x0, baseline, textPaint)
                    }
                    col = runCol
                }
            }

            // cursor de bloco
            if (emulator.cursorVisible && cursorBlinkOn && scrollOffsetLines == 0) {
                val cx = emulator.cursorX
                val cy = emulator.cursorY
                if (cx in 0 until emulator.cols && cy in 0 until emulator.rows) {
                    val absLine = hist + cy
                    val rowIdx = absLine - firstVisible
                    if (rowIdx in 0 until visibleRows) {
                        val left = cx * charWidthPx
                        val top = rowIdx * charHeightPx
                        val right = left + charWidthPx
                        val bottom = top + charHeightPx
                        bgPaint.color = COLOR_CURSOR
                        canvas.drawRect(left + 1f, top + 1f, right - 1f, bottom - 1f, bgPaint)
                        val line = emulator.lineAt(absLine)
                        val cell = line?.cells?.getOrNull(cx)
                        if (cell != null && cell.ch > 0 && cell.ch != TermCell.CONTINUATION) {
                            textPaint.color = COLOR_BG
                            textPaint.isFakeBoldText = cell.attr and TermCell.BOLD != 0
                            textPaint.isUnderlineText = false
                            textPaint.isStrikeThruText = false
                            textPaint.textSkewX = 0f
                            val sb = StringBuilder().appendCodePoint(cell.ch)
                            canvas.drawText(sb.toString(), left, top - fm.ascent, textPaint)
                        }
                    }
                }
            }
        }
        // restaura flags do paint
        textPaint.isFakeBoldText = false
        textPaint.isUnderlineText = false
        textPaint.isStrikeThruText = false
        textPaint.textSkewX = 0f
    }

    private fun dimColor(c: Int): Int {
        val a = (Color.alpha(c) * 0.55f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
    }

    // ------------------------------------------------------------ gestos

    private fun cellFromPoint(x: Float, y: Float): Pair<Int, Int> {
        val col = (x / charWidthPx).toInt().coerceIn(0, emulator.cols - 1)
        val rowScreen = (y / charHeightPx).toInt().coerceAtLeast(0)
        val abs = (lastFirstVisible + rowScreen).coerceAtLeast(0)
        return Pair(abs, col)
    }

    private fun beginSelectionAt(x: Float, y: Float) {
        val (line, col) = cellFromPoint(x, y)
        selStartLine = line; selStartCol = col
        selEndLine = line; selEndCol = col
        selectionActive = true
        publishSelection()
        invalidate()
    }

    private fun updateSelectionTo(x: Float, y: Float) {
        val (line, col) = cellFromPoint(x, y)
        selEndLine = line; selEndCol = col
        publishSelection()
        invalidate()
    }

    private fun publishSelection() {
        if (!selectionActive || selStartLine < 0) { onSelectionChanged?.invoke(null); return }
        onSelectionChanged?.invoke(extractSelectionText())
    }

    private fun extractSelectionText(): String {
        synchronized(emulator.lock) {
            var fromLine = selStartLine; var fromCol = selStartCol
            var toLine = selEndLine; var toCol = selEndCol
            if (fromLine > toLine || (fromLine == toLine && fromCol > toCol)) {
                val tl = fromLine; val tc = fromCol
                fromLine = toLine; fromCol = toCol
                toLine = tl; toCol = tc
            }
            val sb = StringBuilder()
            for (ln in fromLine..toLine) {
                val line = emulator.lineAt(ln) ?: continue
                val c0 = if (ln == fromLine) fromCol else 0
                val c1 = if (ln == toLine) toCol else line.cells.size - 1
                val end = minOf(c1, line.cells.size - 1, emulator.cols - 1)
                var i = c0
                while (i <= end) {
                    val ch = line.cells[i].ch
                    if (ch > 0) sb.appendCodePoint(ch)
                    i++
                }
                // remove espacos finais da linha logica
                var trim = sb.length
                while (trim > 0 && sb[trim - 1] == ' ') trim--
                sb.setLength(trim)
                if (ln < toLine && !line.wrapped) sb.append('\n')
            }
            return sb.toString()
        }
    }

    private fun applyScrollPx(dyPx: Float) {
        if (charHeightPx <= 0f) return
        scrollAccumPx += dyPx
        val lines = (scrollAccumPx / charHeightPx).toInt()
        if (lines != 0) {
            scrollOffsetLines = (scrollOffsetLines + lines).coerceAtLeast(0)
            scrollAccumPx -= lines * charHeightPx
            if (scrollOffsetLines == 0) scrollAccumPx = scrollAccumPx.coerceAtLeast(0f)
            invalidate()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) {
            blinkHandler.removeCallbacks(longPressRunnable)
            return true
        }
        gestureDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestFocus()
                downX = event.x; downY = event.y; lastY = event.y
                downTime = SystemClock.uptimeMillis()
                moved = false; longPressed = false
                flingVelocityY = 0f
                blinkHandler.removeCallbacks(flingRunnable)
                blinkHandler.removeCallbacks(longPressRunnable)
                blinkHandler.postDelayed(longPressRunnable, 450L)
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                performClick()
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val totalDx = abs(event.x - downX)
                val totalDy = abs(event.y - downY)
                val touchSlop = scaledTouchSlop()
                if (totalDx > touchSlop || totalDy > touchSlop) {
                    if (!moved) {
                        moved = true
                        blinkHandler.removeCallbacks(longPressRunnable)
                    }
                }
                val dy = event.y - lastY
                lastY = event.y
                if (selectionActive) {
                    updateSelectionTo(event.x, event.y)
                } else if (moved) {
                    applyScrollPx(dy)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                blinkHandler.removeCallbacks(longPressRunnable)
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vy = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null
                val isTap = !moved && !longPressed && (SystemClock.uptimeMillis() - downTime) < 500L
                if (isTap) {
                    if (selectionActive) {
                        clearSelection()
                    } else {
                        onTap?.invoke()
                    }
                } else if (moved && !selectionActive && abs(vy) > 900f) {
                    flingVelocityY = -vy
                    blinkHandler.post(flingRunnable)
                }
                longPressed = false
            }
        }
        return true
    }

    private fun scaledTouchSlop(): Float =
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    @Suppress("OVERRIDE_DEPRECATION")
    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ------------------------------------------------------------ teclado / IME

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && handleKeyEvent(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return TerminalInputConnection(this)
    }

    internal fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return true // engole UP p/ nao duplicar
        val bytes = keyEventToBytes(event, ctrlActive, altActive) ?: return false
        sendBytes(bytes)
        // stickies sao consumidos apos um uso (exceto teclas modificadoras, tratadas em keyEventToBytes)
        ctrlActive = false
        altActive = false
        scrollToBottom()
        return true
    }

    internal fun sendCommittedText(text: String) {
        var prefix = ""
        if (altActive) prefix = "\u001B"
        if (ctrlActive || altActive) onModifiersCleared?.invoke()
        altActive = false
        ctrlActive = false
        var toSend = text
        if (emulator.bracketedPaste && text.length > 1) {
            toSend = "\u001B[200~${text.replace("\r\n", "\n")}\u001B[201~"
            sendBytes(toSend.toByteArray(Charsets.UTF_8))
            return
        }
        if (prefix.isNotEmpty() && toSend.isNotEmpty()) {
            val all = prefix + toSend
            sendBytes(all.toByteArray(Charsets.UTF_8))
        } else if (toSend.isNotEmpty()) {
            sendBytes(toSend.toByteArray(Charsets.UTF_8))
        }
        scrollToBottom()
    }

    companion object {
        val COLOR_BG: Int = Color.rgb(0x0B, 0x10, 0x0C)
        val COLOR_FG: Int = Color.rgb(0xE6, 0xED, 0xE9)
        val COLOR_CURSOR: Int = Color.rgb(0x7C, 0xFF, 0xB2)
        val COLOR_SELECTION: Int = Color.argb(105, 0x34, 0xD3, 0x99)

        /** Converte um KeyEvent em bytes de terminal. null = nao tratado. */
        fun keyEventToBytes(event: KeyEvent, stickyCtrl: Boolean, stickyAlt: Boolean): ByteArray? {
            val kc = event.keyCode
            // teclas modificadoras soltas nao geram byte nem consomem sticky
            when (kc) {
                KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
                KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
                KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> return null
            }
            val ctrl = event.isCtrlPressed || stickyCtrl
            val alt = event.isAltPressed || stickyAlt
            val prefix: ByteArray = if (alt) byteArrayOf(0x1B) else ByteArray(0)

            fun wrap(s: String): ByteArray = prefix + s.toByteArray(Charsets.UTF_8)

            return when (kc) {
                KeyEvent.KEYCODE_ESCAPE -> wrap("\u001B")
                KeyEvent.KEYCODE_DEL -> wrap("\u007F")
                KeyEvent.KEYCODE_FORWARD_DEL -> wrap("\u001B[3~")
                KeyEvent.KEYCODE_TAB -> wrap("\t")
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> wrap("\r")
                KeyEvent.KEYCODE_DPAD_UP -> wrap("\u001B[A")
                KeyEvent.KEYCODE_DPAD_DOWN -> wrap("\u001B[B")
                KeyEvent.KEYCODE_DPAD_RIGHT -> wrap("\u001B[C")
                KeyEvent.KEYCODE_DPAD_LEFT -> wrap("\u001B[D")
                KeyEvent.KEYCODE_DPAD_CENTER -> wrap("\r")
                KeyEvent.KEYCODE_PAGE_UP -> wrap("\u001B[5~")
                KeyEvent.KEYCODE_PAGE_DOWN -> wrap("\u001B[6~")
                KeyEvent.KEYCODE_MOVE_HOME -> wrap("\u001B[H")
                KeyEvent.KEYCODE_MOVE_END -> wrap("\u001B[F")
                KeyEvent.KEYCODE_INSERT -> wrap("\u001B[2~")
                KeyEvent.KEYCODE_F1 -> wrap("\u001BOP")
                KeyEvent.KEYCODE_F2 -> wrap("\u001BOb".replace("b", "Q")) // ESC O Q
                KeyEvent.KEYCODE_F3 -> wrap("\u001BOR")
                KeyEvent.KEYCODE_F4 -> wrap("\u001BOS")
                KeyEvent.KEYCODE_F5 -> wrap("\u001B[15~")
                KeyEvent.KEYCODE_F6 -> wrap("\u001B[17~")
                KeyEvent.KEYCODE_F7 -> wrap("\u001B[18~")
                KeyEvent.KEYCODE_F8 -> wrap("\u001B[19~")
                KeyEvent.KEYCODE_F9 -> wrap("\u001B[20~")
                KeyEvent.KEYCODE_F10 -> wrap("\u001B[21~")
                KeyEvent.KEYCODE_F11 -> wrap("\u001B[23~")
                KeyEvent.KEYCODE_F12 -> wrap("\u001B[24~")
                KeyEvent.KEYCODE_SPACE -> {
                    if (ctrl) prefix + byteArrayOf(0) else wrap(" ")
                }
                KeyEvent.KEYCODE_MINUS -> if (ctrl) prefix + byteArrayOf(0x1F) else wrap(
                    if (event.isShiftPressed) "_" else "-"
                )
                KeyEvent.KEYCODE_EQUALS -> if (ctrl) prefix + byteArrayOf(0x1D) else wrap(
                    if (event.isShiftPressed) "+" else "="
                )
                KeyEvent.KEYCODE_LEFT_BRACKET -> if (ctrl) prefix + byteArrayOf(0x1B) else wrap(
                    if (event.isShiftPressed) "{" else "["
                )
                KeyEvent.KEYCODE_RIGHT_BRACKET -> if (ctrl) prefix + byteArrayOf(0x1D) else wrap(
                    if (event.isShiftPressed) "}" else "]"
                )
                KeyEvent.KEYCODE_BACKSLASH -> if (ctrl) prefix + byteArrayOf(0x1C) else wrap(
                    if (event.isShiftPressed) "|" else "\\"
                )
                KeyEvent.KEYCODE_SEMICOLON -> if (ctrl) prefix + byteArrayOf(0x1B) else wrap(
                    if (event.isShiftPressed) ":" else ";"
                )
                KeyEvent.KEYCODE_APOSTROPHE -> if (ctrl) prefix + byteArrayOf(0x27) else wrap(
                    if (event.isShiftPressed) "\"" else "'"
                )
                KeyEvent.KEYCODE_COMMA -> wrap(if (event.isShiftPressed) "<" else ",")
                KeyEvent.KEYCODE_PERIOD -> wrap(if (event.isShiftPressed) ">" else ".")
                KeyEvent.KEYCODE_SLASH -> if (ctrl) prefix + byteArrayOf(0x1F) else wrap(
                    if (event.isShiftPressed) "?" else "/"
                )
                KeyEvent.KEYCODE_GRAVE -> if (ctrl) prefix + byteArrayOf(0x1E) else wrap(
                    if (event.isShiftPressed) "~" else "`"
                )
                else -> {
                    when {
                        kc in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                            val letter = kc - KeyEvent.KEYCODE_A
                            if (ctrl) {
                                prefix + byteArrayOf((letter + 1).toByte())
                            } else {
                                val ch = if (event.isShiftPressed) ('A' + letter) else ('a' + letter)
                                wrap(ch.toString())
                            }
                        }
                        kc in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                            val digit = kc - KeyEvent.KEYCODE_0
                            if (ctrl && digit == 2) prefix + byteArrayOf(0)
                            else wrap(digit.toString())
                        }
                        else -> null
                    }
                }
            }
        }
    }
}

/** InputConnection do terminal: teclado virtual manda bytes crus, sem autocorrect. */
internal class TerminalInputConnection(private val view: TerminalView) :
    BaseInputConnection(view, true) {

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        if (!text.isNullOrEmpty()) {
            view.sendCommittedText(text.toString())
        }
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        if (beforeLength > 0) {
            view.sendBytes(ByteArray(beforeLength) { 0x7F })
            view.scrollToBottom()
        }
        // afterLength ignorado: terminal nao tem "texto depois do cursor" editavel
        return true
    }

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            return view.handleKeyEvent(event)
        }
        return true
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        view.sendBytes(byteArrayOf(0x0D))
        view.scrollToBottom()
        return true
    }

    override fun finishComposingText(): Boolean {
        return super.finishComposingText()
    }
}
