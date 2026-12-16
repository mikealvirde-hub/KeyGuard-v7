package com.mike.keyguard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class KeyGuardIMEService : InputMethodService(), TurboKeyboardView.Listener {

    private lateinit var vault: SecureLocalVault
    private lateinit var engine: SpanishTextEngine
    private lateinit var keyboardView: TurboKeyboardView
    private lateinit var overlayContainer: LinearLayout

    private var isPasswordField = false
    private var lastAutoCorrection: Pair<String, String>? = null
    private var lastSpaceMillis = 0L

    override fun onCreate() {
        super.onCreate()
        vault = SecureLocalVault(this)
        engine = SpanishTextEngine(vault, this)
        registerSystemClipboardListener()
    }

    private fun registerSystemClipboardListener() {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.addPrimaryClipChangedListener {
                if (isPasswordField) return@addPrimaryClipChangedListener
                val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return@addPrimaryClipChangedListener
                if (text.isNotBlank()) vault.addClip(text)
            }
        } catch (_: Exception) {}
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF16181D.toInt())
        }

        overlayContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(0xFF11141B.toInt())
            val pad = (10 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }

        keyboardView = TurboKeyboardView(this).apply {
            listener = this@KeyGuardIMEService
        }

        root.addView(overlayContainer)
        root.addView(keyboardView)
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        overlayContainer.visibility = View.GONE
        keyboardView.refreshFromVault()
        lastAutoCorrection = null

        val rawType = info?.inputType ?: 0
        val inputClass = rawType and InputType.TYPE_MASK_CLASS
        val variation = rawType and InputType.TYPE_MASK_VARIATION

        isPasswordField = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        // Cambio automático a teclado numérico para bancos, NIP, teléfonos y códigos OTP
        val isNumericInput = inputClass == InputType.TYPE_CLASS_NUMBER ||
                inputClass == InputType.TYPE_CLASS_PHONE ||
                inputClass == InputType.TYPE_CLASS_DATETIME

        if (isNumericInput) {
            keyboardView.setLayoutMode("numpad")
        } else {
            keyboardView.setLayoutMode("abc")
            updateAutoCapitalization()
        }

        refreshSuggestions()
    }

    private fun getContextWords(): Pair<String, String> {
        val ic = currentInputConnection ?: return "" to ""
        val before = ic.getTextBeforeCursor(60, 0)?.toString() ?: ""
        val match = Regex("([A-Za-zÁÉÍÓÚÜÑáéíóúüñ0-9@]+)$").find(before)
        val current = match?.value ?: ""
        val priorText = if (match != null) before.substring(0, match.range.first).trimEnd() else before.trimEnd()
        val prev = Regex("([A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)$").find(priorText)?.value ?: ""
        return current to prev
    }

    private fun updateAutoCapitalization() {
        if (keyboardView.shiftMode == 2) return
        if (!vault.autoCaps) {
            keyboardView.shiftMode = 0
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(20, 0)?.toString()?.trimEnd(' ', '\t') ?: ""
        val shouldCap = before.isEmpty() || before.last() in charArrayOf('.', '?', '!', '\n')
        keyboardView.shiftMode = if (shouldCap) 1 else 0
    }

    private fun refreshSuggestions() {
        if (isPasswordField) {
            keyboardView.setSuggestions(listOf("•••", "Privado", "•••"), null)
            return
        }
        val undoOrig = lastAutoCorrection?.first
        val (current, prev) = getContextWords()
        val preds = engine.getPredictions(current, prev)
        keyboardView.setSuggestions(preds, undoOrig)
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
        lastAutoCorrection = null

        if (vault.autoOpenPunctuation && (text == "?" || text == "!")) {
            val before = ic.getTextBeforeCursor(120, 0)?.toString() ?: ""
            val replaced = engine.applyAutoOpeningPunctuation(before, text[0])
            if (replaced != before + text) {
                ic.deleteSurroundingText(before.length, 0)
                ic.commitText(replaced, 1)
                updateAutoCapitalization()
                refreshSuggestions()
                return
            }
        }

        ic.commitText(text, 1)
        if (keyboardView.shiftMode == 1 && text.any { it.isLetter() }) {
            keyboardView.shiftMode = 0
        }
        refreshSuggestions()
    }

    override fun onSpacePressed() {
        val ic = currentInputConnection ?: return
        val now = System.currentTimeMillis()
        val (current, prev) = getContextWords()

        if (vault.doubleSpacePeriod && current.isEmpty() && (now - lastSpaceMillis) < 380L) {
            val before = ic.getTextBeforeCursor(4, 0)?.toString() ?: ""
            if (before.endsWith(" ") && before.trim().isNotEmpty() && before.trim().last() !in charArrayOf('.', '?', '!')) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastSpaceMillis = 0L
                lastAutoCorrection = null
                updateAutoCapitalization()
                refreshSuggestions()
                return
            }
        }
        lastSpaceMillis = now

        if (current.isNotEmpty() && !isPasswordField) {
            val corr = if (vault.autoCorrect) engine.computeSafeCorrection(current, prev) else null
            if (corr != null) {
                ic.deleteSurroundingText(current.length, 0)
                ic.commitText("$corr ", 1)
                lastAutoCorrection = current to corr
                vault.recordTypedSequence(prev, corr)
                updateAutoCapitalization()
                refreshSuggestions()
                return
            } else {
                vault.recordTypedSequence(prev, current)
            }
        }

        lastAutoCorrection = null
        ic.commitText(" ", 1)
        updateAutoCapitalization()
        refreshSuggestions()
    }

    override fun onBackspacePressed() {
        val ic = currentInputConnection ?: return
        if (lastAutoCorrection != null) {
            onUndoCorrection()
            return
        }
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        updateAutoCapitalization()
        refreshSuggestions()
    }

    override fun onBackspaceWordPressed() {
        val ic = currentInputConnection ?: return
        lastAutoCorrection = null
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            updateAutoCapitalization()
            refreshSuggestions()
            return
        }
        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: ""
        if (before.isEmpty()) return

        var idx = before.length
        while (idx > 0 && before[idx - 1].isWhitespace()) idx--
        while (idx > 0 && !before[idx - 1].isWhitespace()) idx--
        val deleteCount = (before.length - idx).coerceAtLeast(1)
        ic.deleteSurroundingText(deleteCount, 0)
        updateAutoCapitalization()
        refreshSuggestions()
    }

    override fun onUndoCorrection() {
        val pair = lastAutoCorrection ?: return
        val ic = currentInputConnection ?: return
        val (original, corrected) = pair
        val target = "$corrected "
        val before = ic.getTextBeforeCursor(target.length, 0)?.toString() ?: ""
        if (before == target) {
            ic.deleteSurroundingText(target.length, 0)
            ic.commitText("$original ", 1)
            engine.rejectWord(original)
        }
        lastAutoCorrection = null
        refreshSuggestions()
    }

    override fun onEnterPressed() {
        val ic = currentInputConnection ?: return
        lastAutoCorrection = null
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action == EditorInfo.IME_ACTION_SEND || action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_ACTION_GO) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
            updateAutoCapitalization()
        }
        refreshSuggestions()
    }

    override fun onSuggestionPicked(word: String) {
        val ic = currentInputConnection ?: return
        val (current, prev) = getContextWords()
        if (current.isNotEmpty()) {
            ic.deleteSurroundingText(current.length, 0)
        }
        val finalWord = if (keyboardView.shiftMode > 0) word.replaceFirstChar { it.uppercaseChar() } else word
        ic.commitText("$finalWord ", 1)
        if (!isPasswordField) vault.recordTypedSequence(prev, finalWord)
        lastAutoCorrection = null
        updateAutoCapitalization()
        refreshSuggestions()
    }

    override fun onMoveCursor(delta: Int) {
        val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        sendDownUpKeyEvents(keyCode)
        refreshSuggestions()
    }

    override fun onOpenGeminiOverlay() {
        try {
            val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                packageManager.getLaunchIntentForPackage("com.google.android.apps.bard")?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                }
            } catch (_: Exception) {
                Toast.makeText(this, "✦ Gemini listo (Creador: Mike🐻)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onToggleClipboardPanel() {
        if (overlayContainer.visibility == View.VISIBLE && overlayContainer.tag == "clip") {
            overlayContainer.visibility = View.GONE
            return
        }
        overlayContainer.tag = "clip"
        overlayContainer.removeAllViews()

        val header = TextView(this).apply {
            text = "📋 Portapapeles Local Cifrado (Creador: Mike🐻)"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 13f
        }
        overlayContainer.addView(header)

        val scroll = ScrollView(this)
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = vault.getClipboard()
        if (items.isEmpty()) {
            listLayout.addView(TextView(this).apply {
                text = "Copia cualquier texto y aparecerá aquí sin salir de tu dispositivo."
                setTextColor(0xFF9AA0A6.toInt())
                textSize = 12f
            })
        } else {
            items.forEachIndexed { index, entry ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val btnText = Button(this).apply {
                    text = (if (entry.pinned) "📌 " else "") + entry.text.take(48)
                    setTextColor(0xFFF1F3F4.toInt())
                    setBackgroundColor(0xFF1E2128.toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        currentInputConnection?.commitText(entry.text, 1)
                        overlayContainer.visibility = View.GONE
                    }
                }
                val btnPin = Button(this).apply {
                    text = if (entry.pinned) "Quitar 📌" else "📌"
                    setOnClickListener {
                        vault.toggleClipPin(index)
                        onToggleClipboardPanel()
                    }
                }
                row.addView(btnText)
                row.addView(btnPin)
                listLayout.addView(row)
            }
        }
        scroll.addView(listLayout)
        overlayContainer.addView(scroll)
        overlayContainer.visibility = View.VISIBLE
    }

    override fun onToggleToolsDrawer() {
        if (overlayContainer.visibility == View.VISIBLE && overlayContainer.tag == "tools") {
            overlayContainer.visibility = View.GONE
            return
        }
        overlayContainer.tag = "tools"
        overlayContainer.removeAllViews()

        val title = TextView(this).apply {
            text = "⊞ Ajustes Rápidos KeyGuard · Creador: Mike🐻"
            setTextColor(0xFF00F5D4.toInt())
            textSize = 13f
        }
        overlayContainer.addView(title)

        val btnHeight = Button(this).apply {
            text = "Altura tecla: ${vault.keyHeightDp} dp (Tocar para cambiar)"
            setOnClickListener {
                vault.keyHeightDp = when (vault.keyHeightDp) {
                    46 -> 52
                    52 -> 58
                    else -> 46
                }
                keyboardView.refreshFromVault()
                onToggleToolsDrawer()
            }
        }
        val btnGap = Button(this).apply {
            text = "Espacio filas: ${vault.rowGapDp} dp (Tocar para cambiar)"
            setOnClickListener {
                vault.rowGapDp = when (vault.rowGapDp) {
                    9 -> 12
                    12 -> 15
                    else -> 9
                }
                keyboardView.refreshFromVault()
                onToggleToolsDrawer()
            }
        }
        val btnSettings = Button(this).apply {
            text = "Abrir Temas, Diccionario y Atajos"
            setOnClickListener {
                val intent = Intent(this@KeyGuardIMEService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        }
        overlayContainer.addView(btnHeight)
        overlayContainer.addView(btnGap)
        overlayContainer.addView(btnSettings)
        overlayContainer.visibility = View.VISIBLE
    }
}
