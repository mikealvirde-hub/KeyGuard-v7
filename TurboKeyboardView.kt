package com.mike.keyguard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class TurboKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onCommitText(text: String)
        fun onSpacePressed()
        fun onBackspacePressed()
        fun onBackspaceWordPressed()
        fun onEnterPressed()
        fun onSuggestionPicked(word: String)
        fun onUndoCorrection()
        fun onMoveCursor(delta: Int)
        fun onOpenGeminiOverlay()
        fun onToggleClipboardPanel()
        fun onToggleToolsDrawer()
    }

    data class KeySpec(
        val label: String,
        val code: String,
        val subHint: String = "",
        val weight: Float = 1f,
        val isMod: Boolean = false,
        val isAccent: Boolean = false,
        val isSpace: Boolean = false,
        val rect: RectF = RectF()
    )

    data class ThemePalette(
        val bg: Int,
        val key: Int,
        val keyMod: Int,
        val keyPressed: Int,
        val accent: Int,
        val accentText: Int,
        val textMain: Int,
        val textSub: Int,
        val border: Int
    )

    var listener: Listener? = null
    private val vault = SecureLocalVault(context)
    private val density = resources.displayMetrics.density

    private var layoutMode = "abc" // "abc", "sym1", "sym2", "numpad"
    var shiftMode = 1
        set(value) {
            field = value
            rebuildKeys()
            invalidate()
        }

    private var suggestions = listOf("Hola", "cómo", "estás")
    private var undoLabel: String? = null

    private val stripRect = RectF()
    private val drawerBtnRect = RectF()
    private val geminiBtnRect = RectF()
    private val clipBtnRect = RectF()
    private val sugRects = Array(3) { RectF() }

    private var rows: List<List<KeySpec>> = emptyList()
    private var pressedKey: KeySpec? = null
    private var activePointerId = -1
    private var lastTriggerTime = 0L
    private var lastTriggerCode = ""

    private val handler = Handler(Looper.getMainLooper())
    private var popupOptions: List<String> = emptyList()
    private var popupSelectedIndex = 0
    private val popupRect = RectF()
    private var longPressRunnable: Runnable? = null
    private var backspaceRepeatRunnable: Runnable? = null
    private var backspaceHoldStartMs = 0L

    private var spaceStartX = 0f
    private var spaceDragged = false

    private val longPressMap = mapOf(
        "q" to listOf("1"), "w" to listOf("2"),
        "e" to listOf("3", "é", "è", "ë", "ê"),
        "r" to listOf("4"), "t" to listOf("5"), "y" to listOf("6"),
        "u" to listOf("7", "ú", "ü", "ù", "û"),
        "i" to listOf("8", "í", "ì", "ï", "î"),
        "o" to listOf("9", "ó", "ò", "ö", "ô"),
        "p" to listOf("0"),
        "a" to listOf("á", "à", "ä", "â", "ã"),
        "c" to listOf("ç", "ć"),
        "n" to listOf("ñ"),
        "?" to listOf("¿"),
        "!" to listOf("¡"),
        "." to listOf(",", "?", "!", ":", ";", "…")
    )

    private val paintBg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintKey = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paintBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val paintSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = 9.5f * density
    }

    init {
        rebuildKeys()
    }

    fun setLayoutMode(mode: String) {
        if (layoutMode != mode) {
            layoutMode = mode
            rebuildKeys()
            invalidate()
        }
    }

    fun refreshFromVault() {
        rebuildKeys()
        requestLayout()
        invalidate()
    }

    fun setSuggestions(words: List<String>, undoOriginal: String? = null) {
        suggestions = words
        undoLabel = undoOriginal
        invalidate()
    }

    private fun currentPalette(): ThemePalette = when (vault.themeId) {
        "morado" -> ThemePalette(0xFF130F1D.toInt(), 0xFF231C35.toInt(), 0xFF1A1428.toInt(), 0xFF392D57.toInt(), 0xFFBB86FC.toInt(), 0xFF140824.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x2EBB86FC)
        "cian" -> ThemePalette(0xFF0B161B.toInt(), 0xFF152832.toInt(), 0xFF101F27.toInt(), 0xFF214050.toInt(), 0xFF4DD0E1.toInt(), 0xFF041D22.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x2E4DD0E1)
        "menta" -> ThemePalette(0xFF0C1713.toInt(), 0xFF172B24.toInt(), 0xFF11211B.toInt(), 0xFF25463A.toInt(), 0xFF69F0AE.toInt(), 0xFF052113.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x2E69F0AE)
        "gamer" -> ThemePalette(0xFF090910.toInt(), 0xFF161626.toInt(), 0xFF10101C.toInt(), 0xFF282846.toInt(), 0xFF00F5D4.toInt(), 0xFF031916.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x4500F5D4)
        "crimson" -> ThemePalette(0xFF180D10.toInt(), 0xFF2C171D.toInt(), 0xFF211116.toInt(), 0xFF47252F.toInt(), 0xFFFF5277.toInt(), 0xFF24040B.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x38FF5277)
        "ambar" -> ThemePalette(0xFF17130B.toInt(), 0xFF2B2315.toInt(), 0xFF211B10.toInt(), 0xFF453822.toInt(), 0xFFFFD54F.toInt(), 0xFF221902.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x33FFD54F)
        else -> ThemePalette(0xFF16181D.toInt(), 0xFF272A32.toInt(), 0xFF1E2128.toInt(), 0xFF3C4252.toInt(), 0xFF8AB4F8.toInt(), 0xFF0B192E.toInt(), 0xFFF1F3F4.toInt(), 0xFF9AA0A6.toInt(), 0x16FFFFFF)
    }

    private fun rebuildKeys() {
        rows = when (layoutMode) {
            "numpad" -> listOf(
                listOf(
                    KeySpec("-", "-", weight = 1f, isMod = true),
                    KeySpec("1", "1", weight = 1.6f),
                    KeySpec("2", "2", subHint = "ABC", weight = 1.6f),
                    KeySpec("3", "3", subHint = "DEF", weight = 1.6f),
                    KeySpec("⌫", "ACTION_BACKSPACE", weight = 1.2f, isMod = true)
                ),
                listOf(
                    KeySpec(".", ".", weight = 1f, isMod = true),
                    KeySpec("4", "4", subHint = "GHI", weight = 1.6f),
                    KeySpec("5", "5", subHint = "JKL", weight = 1.6f),
                    KeySpec("6", "6", subHint = "MNO", weight = 1.6f),
                    KeySpec("Espacio", "ACTION_SPACE", weight = 1.2f, isMod = true, isSpace = true)
                ),
                listOf(
                    KeySpec(",", ",", weight = 1f, isMod = true),
                    KeySpec("7", "7", subHint = "PQRS", weight = 1.6f),
                    KeySpec("8", "8", subHint = "TUV", weight = 1.6f),
                    KeySpec("9", "9", subHint = "WXYZ", weight = 1.6f),
                    KeySpec("?123", "ACTION_SYM1", weight = 1.2f, isMod = true)
                ),
                listOf(
                    KeySpec("ABC", "ACTION_ABC", weight = 1f, isMod = true),
                    KeySpec("*", "*", weight = 1.6f, isMod = true),
                    KeySpec("0", "0", subHint = "+", weight = 1.6f),
                    KeySpec("#", "#", weight = 1.6f, isMod = true),
                    KeySpec("↵", "ACTION_ENTER", weight = 1.2f, isAccent = true)
                )
            )
            "sym1" -> listOf(
                listOf("1","2","3","4","5","6","7","8","9","0").map { KeySpec(it, it) },
                listOf("@","#","$","_","&","-","+","(",")","/").map { KeySpec(it, it) },
                listOf(KeySpec("""=\<""", "ACTION_SYM2", weight = 1.35f, isMod = true)) +
                    listOf("*","\"","'",":",";","!","?").map { KeySpec(it, it) } +
                    listOf(KeySpec("⌫", "ACTION_BACKSPACE", weight = 1.35f, isMod = true)),
                listOf(
                    KeySpec("ABC", "ACTION_ABC", weight = 1.35f, isMod = true),
                    KeySpec(",", ",", isMod = true),
                    KeySpec("12/34", "ACTION_NUMPAD", isMod = true),
                    KeySpec("Mike🐻", "ACTION_SPACE", weight = 4.6f, isSpace = true),
                    KeySpec(".", ".", isMod = true),
                    KeySpec("↵", "ACTION_ENTER", weight = 1.45f, isAccent = true)
                )
            )
            "sym2" -> listOf(
                listOf("~","`","|","•","√","π","÷","×","§","∆").map { KeySpec(it, it) },
                listOf("£","¢","€","¥","^","°","=","{","}","\\").map { KeySpec(it, it) },
                listOf(KeySpec("?123", "ACTION_SYM1", weight = 1.35f, isMod = true)) +
                    listOf("%","©","®","™","✓","[","]").map { KeySpec(it, it) } +
                    listOf(KeySpec("⌫", "ACTION_BACKSPACE", weight = 1.35f, isMod = true)),
                listOf(
                    KeySpec("ABC", "ACTION_ABC", weight = 1.35f, isMod = true),
                    KeySpec("¿", "¿", isMod = true),
                    KeySpec("¡", "¡", isMod = true),
                    KeySpec("Mike🐻", "ACTION_SPACE", weight = 4.6f, isSpace = true),
                    KeySpec(".", ".", isMod = true),
                    KeySpec("↵", "ACTION_ENTER", weight = 1.45f, isAccent = true)
                )
            )
            else -> {
                val up = shiftMode > 0
                val r1 = listOf("q" to "1","w" to "2","e" to "3","r" to "4","t" to "5","y" to "6","u" to "7","i" to "8","o" to "9","p" to "0")
                    .map { (ch, sub) ->
                        val c = if (up) ch.uppercase() else ch
                        KeySpec(c, c, subHint = sub)
                    }
                val r2 = listOf("a","s","d","f","g","h","j","k","l","ñ")
                    .map { ch ->
                        val c = if (up) ch.uppercase() else ch
                        KeySpec(c, c)
                    }
                val shiftLabel = if (shiftMode == 2) "⇪" else "⇧"
                val r3 = listOf(KeySpec(shiftLabel, "ACTION_SHIFT", weight = 1.35f, isMod = true, isAccent = shiftMode == 2)) +
                    listOf("z","x","c","v","b","n","m").map { ch ->
                        val c = if (up) ch.uppercase() else ch
                        KeySpec(c, c)
                    } +
                    listOf(KeySpec("⌫", "ACTION_BACKSPACE", weight = 1.35f, isMod = true))
                val r4 = listOf(
                    KeySpec("?123", "ACTION_SYM1", weight = 1.35f, isMod = true),
                    KeySpec(",", ",", isMod = true),
                    KeySpec("😊", "ACTION_EMOJI", isMod = true),
                    KeySpec("Mike🐻", "ACTION_SPACE", weight = 4.6f, isSpace = true),
                    KeySpec(".", ".", isMod = true),
                    KeySpec("↵", "ACTION_ENTER", weight = 1.45f, isAccent = true)
                )
                listOf(r1, r2, r3, r4)
            }
        }
        layoutKeys(width, height)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val stripH = (42f * density).toInt()
        val keyH = (vault.keyHeightDp * density).toInt()
        val rowGap = (vault.rowGapDp * density).toInt()
        val padV = (14f * density).toInt()
        val totalH = stripH + (4 * keyH) + (3 * rowGap) + padV
        setMeasuredDimension(w, totalH)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w, h)
    }

    private fun layoutKeys(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val stripH = 42f * density
        stripRect.set(0f, 0f, w.toFloat(), stripH)

        val iconW = 38f * density
        drawerBtnRect.set(4f * density, 3f * density, 4f * density + iconW, stripH - 3f * density)
        geminiBtnRect.set(drawerBtnRect.right + 2f * density, 4f * density, drawerBtnRect.right + 2f * density + 34f * density, stripH - 4f * density)
        clipBtnRect.set(w - iconW - 4f * density, 3f * density, w - 4f * density, stripH - 3f * density)

        val sugAreaLeft = geminiBtnRect.right + 4f * density
        val sugAreaRight = clipBtnRect.left - 4f * density
        val sugW = ((sugAreaRight - sugAreaLeft) / 3f).coerceAtLeast(10f)
        for (i in 0..2) {
            sugRects[i].set(sugAreaLeft + i * sugW, 4f * density, sugAreaLeft + (i + 1) * sugW, stripH - 4f * density)
        }

        val hPad = 5f * density
        val colGap = 6f * density
        val rowGap = vault.rowGapDp * density
        val keyH = vault.keyHeightDp * density
        var curY = stripH + 8f * density

        for (row in rows) {
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val totalGaps = colGap * (row.size - 1)
            val unitW = (w - 2 * hPad - totalGaps) / totalWeight
            var curX = hPad
            for (k in row) {
                val kw = unitW * k.weight
                k.rect.set(curX, curY, curX + kw, curY + keyH)
                curX += kw + colGap
            }
            curY += keyH + rowGap
        }
    }

    override fun onDraw(canvas: Canvas) {
        val pal = currentPalette()
        paintBg.color = pal.bg
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paintBg)

        paintText.textSize = 16f * density
        paintText.color = pal.textSub
        canvas.drawText("⊞", drawerBtnRect.centerX(), drawerBtnRect.centerY() + 6f * density, paintText)

        paintKey.color = Color.argb(38, Color.red(pal.accent), Color.green(pal.accent), Color.blue(pal.accent))
        canvas.drawOval(geminiBtnRect, paintKey)
        paintText.color = pal.accent
        canvas.drawText("✦", geminiBtnRect.centerX(), geminiBtnRect.centerY() + 6f * density, paintText)

        paintText.color = pal.textSub
        canvas.drawText("📋", clipBtnRect.centerX(), clipBtnRect.centerY() + 6f * density, paintText)

        for (i in 0..2) {
            val label = if (i == 0 && undoLabel != null) "↶ $undoLabel" else suggestions.getOrElse(i) { "" }
            paintText.textSize = 14f * density
            paintText.color = when {
                i == 0 && undoLabel != null -> 0xFF81C995.toInt()
                i == 1 -> pal.accent
                else -> pal.textMain
            }
            canvas.drawText(label, sugRects[i].centerX(), sugRects[i].centerY() + 5f * density, paintText)
        }

        val radius = 8f * density
        for (row in rows) {
            for (k in row) {
                paintKey.color = when {
                    k === pressedKey -> pal.keyPressed
                    k.isAccent -> pal.accent
                    k.isMod -> pal.keyMod
                    else -> pal.key
                }
                canvas.drawRoundRect(k.rect, radius, radius, paintKey)
                paintBorder.color = pal.border
                canvas.drawRoundRect(k.rect, radius, radius, paintBorder)

                paintText.color = when {
                    k.isAccent -> pal.accentText
                    k.isSpace -> pal.textSub
                    else -> pal.textMain
                }
                paintText.textSize = when {
                    k.isSpace -> 13f * density
                    k.isMod -> 14.5f * density
                    layoutMode == "numpad" -> 22f * density
                    else -> 20f * density
                }
                val textY = k.rect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
                canvas.drawText(k.label, k.rect.centerX(), textY, paintText)

                if (k.subHint.isNotEmpty()) {
                    paintSub.color = pal.textSub
                    canvas.drawText(k.subHint, k.rect.right - 4f * density, k.rect.top + 11f * density, paintSub)
                }
            }
        }

        if (popupOptions.isNotEmpty()) {
            paintKey.color = 0xFF2F3441.toInt()
            canvas.drawRoundRect(popupRect, 12f * density, 12f * density, paintKey)
            paintBorder.color = pal.accent
            canvas.drawRoundRect(popupRect, 12f * density, 12f * density, paintBorder)

            val cellW = popupRect.width() / popupOptions.size
            for (i in popupOptions.indices) {
                val cellRect = RectF(
                    popupRect.left + i * cellW + 3f * density,
                    popupRect.top + 3f * density,
                    popupRect.left + (i + 1) * cellW - 3f * density,
                    popupRect.bottom - 3f * density
                )
                if (i == popupSelectedIndex) {
                    paintKey.color = pal.accent
                    canvas.drawRoundRect(cellRect, 8f * density, 8f * density, paintKey)
                    paintText.color = pal.accentText
                } else {
                    paintText.color = pal.textMain
                }
                paintText.textSize = 19f * density
                val ty = cellRect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
                canvas.drawText(popupOptions[i], cellRect.centerX(), ty, paintText)
            }
        }
    }

    private fun findNearestKey(x: Float, y: Float): KeySpec? {
        for (row in rows) {
            for (k in row) {
                if (k.rect.contains(x, y)) return k
            }
        }
        var best: KeySpec? = null
        var bestDist = Float.MAX_VALUE
        for (row in rows) {
            for (k in row) {
                val dx = x - k.rect.centerX()
                val dy = y - k.rect.centerY()
                val d = dx * dx + dy * dy
                if (d < bestDist && dy * dy < (vault.keyHeightDp * density * 0.85f).let { it * it }) {
                    bestDist = d
                    best = k
                }
            }
        }
        return best
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val idx = event.actionIndex
        val pointerId = event.getPointerId(idx)
        val x = event.getX(idx)
        val y = event.getY(idx)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (activePointerId != -1) return true

                if (stripRect.contains(x, y)) {
                    triggerHapticAsync()
                    when {
                        drawerBtnRect.contains(x, y) -> listener?.onToggleToolsDrawer()
                        geminiBtnRect.contains(x, y) -> listener?.onOpenGeminiOverlay()
                        clipBtnRect.contains(x, y) -> listener?.onToggleClipboardPanel()
                        else -> {
                            for (i in 0..2) {
                                if (sugRects[i].contains(x, y)) {
                                    if (i == 0 && undoLabel != null) {
                                        listener?.onUndoCorrection()
                                    } else {
                                        suggestions.getOrNull(i)?.let { listener?.onSuggestionPicked(it) }
                                    }
                                    break
                                }
                            }
                        }
                    }
                    return true
                }

                val key = findNearestKey(x, y) ?: return true
                val now = System.currentTimeMillis()
                // Bloqueo anti-rebote reducido a 32 ms para mayor fluidez táctil sin doble letra
                if (key.code == lastTriggerCode && (now - lastTriggerTime) < 32L) return true
                lastTriggerCode = key.code
                lastTriggerTime = now

                activePointerId = pointerId
                pressedKey = key
                triggerHapticAsync()
                invalidate()

                when (key.code) {
                    "ACTION_SPACE" -> {
                        spaceStartX = x
                        spaceDragged = false
                    }
                    "ACTION_BACKSPACE" -> {
                        listener?.onBackspacePressed()
                        startBackspaceRepeat()
                    }
                    "ACTION_SHIFT" -> {
                        shiftMode = (shiftMode + 1) % 3
                    }
                    "ACTION_SYM1" -> setLayoutMode("sym1")
                    "ACTION_SYM2" -> setLayoutMode("sym2")
                    "ACTION_NUMPAD" -> setLayoutMode("numpad")
                    "ACTION_ABC" -> setLayoutMode("abc")
                    "ACTION_ENTER" -> listener?.onEnterPressed()
                    "ACTION_EMOJI" -> listener?.onCommitText("😊")
                    else -> {
                        val opts = if (layoutMode == "numpad") null else longPressMap[key.code.lowercase()]
                        if (!opts.isNullOrEmpty()) {
                            val cased = opts.map { ch ->
                                if (key.code[0].isUpperCase() && ch[0].isLetter()) ch.uppercase() else ch
                            }
                            scheduleLongPress(key, cased)
                        } else {
                            listener?.onCommitText(key.code)
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val pIdx = event.findPointerIndex(activePointerId)
                if (pIdx < 0) return true
                val mx = event.getX(pIdx)

                if (pressedKey?.code == "ACTION_SPACE") {
                    val dx = mx - spaceStartX
                    val stepPx = 14f * density
                    if (kotlin.math.abs(dx) >= stepPx) {
                        spaceDragged = true
                        spaceStartX = mx
                        listener?.onMoveCursor(if (dx > 0) 1 else -1)
                    }
                    return true
                }

                if (popupOptions.isNotEmpty()) {
                    val relX = (mx - popupRect.left).coerceIn(0f, popupRect.width() - 1f)
                    val newSel = ((relX / popupRect.width()) * popupOptions.size).toInt().coerceIn(0, popupOptions.lastIndex)
                    if (newSel != popupSelectedIndex) {
                        popupSelectedIndex = newSel
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (pointerId != activePointerId && event.actionMasked != MotionEvent.ACTION_CANCEL) return true
                cancelTimers()

                val released = pressedKey
                pressedKey = null
                activePointerId = -1

                if (released != null) {
                    if (released.code == "ACTION_SPACE") {
                        if (!spaceDragged) listener?.onSpacePressed()
                    } else if (!released.code.startsWith("ACTION_") && layoutMode != "numpad" && longPressMap.containsKey(released.code.lowercase())) {
                        if (popupOptions.isNotEmpty()) {
                            val chosen = popupOptions[popupSelectedIndex]
                            popupOptions = emptyList()
                            listener?.onCommitText(chosen)
                        } else {
                            listener?.onCommitText(released.code)
                        }
                    }
                }
                popupOptions = emptyList()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun scheduleLongPress(key: KeySpec, options: List<String>) {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            popupOptions = options
            popupSelectedIndex = 0
            val cellW = 38f * density
            val w = cellW * options.size + 8f * density
            val h = 44f * density
            val left = (key.rect.centerX() - w / 2f).coerceIn(4f * density, width - w - 4f * density)
            val top = (key.rect.top - h - 6f * density).coerceAtLeast(2f * density)
            popupRect.set(left, top, left + w, top + h)
            triggerHapticAsync()
            invalidate()
        }
        longPressRunnable = r
        handler.postDelayed(r, 250L)
    }

    private fun startBackspaceRepeat() {
        backspaceRepeatRunnable?.let { handler.removeCallbacks(it) }
        backspaceHoldStartMs = System.currentTimeMillis()
        val r = object : Runnable {
            override fun run() {
                if (pressedKey?.code == "ACTION_BACKSPACE") {
                    val elapsed = System.currentTimeMillis() - backspaceHoldStartMs
                    if (elapsed > 900L && layoutMode != "numpad") {
                        // Modo turbo tras 0.9s: borra palabra por palabra completa estilo Gboard
                        listener?.onBackspaceWordPressed()
                        handler.postDelayed(this, 85L)
                    } else {
                        // Repetición rápida de 35 ms por carácter (~28 caracteres/segundo)
                        listener?.onBackspacePressed()
                        handler.postDelayed(this, 35L)
                    }
                }
            }
        }
        backspaceRepeatRunnable = r
        // Arranque rápido a los 180 ms de mantener presionado
        handler.postDelayed(r, 180L)
    }

    private fun cancelTimers() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        backspaceRepeatRunnable?.let { handler.removeCallbacks(it) }
    }

    private fun triggerHapticAsync() {
        val ms = vault.hapticMs
        if (ms <= 0) return
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib?.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}
