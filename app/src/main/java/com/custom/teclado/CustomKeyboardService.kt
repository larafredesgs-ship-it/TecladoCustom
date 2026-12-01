package com.custom.teclado

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView

class CustomKeyboardService : InputMethodService() {
    private lateinit var soundPool: SoundPool
    private var clickSoundId: Int = 0
    private var currentFontMode = 0 // 0: Normal, 1: Negrita, 2: Cursiva, 3: Mono
    private var currentLayer = 0    // 0: Letras, 1: Números/Signos, 2: Símbolos extra
    private var isShift = false
    private lateinit var rootContainer: LinearLayout
    private var keyPopup: PopupWindow? = null
    private var popupText: TextView? = null

    private val boldMap = mapOf(
        'a' to "𝐚", 'b' to "𝐛", 'c' to "𝐜", 'd' to "𝐝", 'e' to "𝐞", 'f' to "𝐟", 'g' to "𝐠", 'h' to "𝐡", 'i' to "𝐢", 'j' to "𝐣", 'k' to "𝐤", 'l' to "𝐥", 'm' to "𝐦",
        'n' to "𝐧", 'o' to "𝐨", 'p' to "𝐩", 'q' to "𝐪", 'r' to "𝐫", 's' to "𝐬", 't' to "𝐭", 'u' to "𝐮", 'v' to "𝐯", 'w' to "𝐰", 'x' to "𝐱", 'y' to "𝐲", 'z' to "𝐳",
        'A' to "𝐀", 'B' to "𝐁", 'C' to "𝐂", 'D' to "𝐃", 'E' to "𝐄", 'F' to "𝐅", 'G' to "𝐆", 'H' to "𝐇", 'I' to "𝐈", 'J' to "𝐉", 'K' to "𝐊", 'L' to "𝐋", 'M' to "𝐌",
        'N' to "𝐍", 'O' to "𝐎", 'P' to "𝐏", 'Q' to "𝐐", 'R' to "𝐑", 'S' to "𝐒", 'T' to "𝐓", 'U' to "𝐔", 'V' to "𝐕", 'W' to "𝐖", 'X' to "𝐗", 'Y' to "𝐘", 'Z' to "𝐙",
        'ñ' to "𝐧\u0303", 'Ñ' to "𝐍\u0303",
        'á' to "𝐚\u0301", 'é' to "𝐞\u0301", 'í' to "𝐢\u0301", 'ó' to "𝐨\u0301", 'ú' to "𝐮\u0301",
        'Á' to "𝐀\u0301", 'É' to "𝐄\u0301", 'Í' to "𝐈\u0301", 'Ó' to "𝐎\u0301", 'Ú' to "𝐔\u0301"
    )
    private val scriptMap = mapOf(
        'a' to "𝒶", 'b' to "𝒷", 'c' to "𝒸", 'd' to "𝒹", 'e' to "ℯ", 'f' to "𝒻", 'g' to "ℊ", 'h' to "𝒽", 'i' to "𝒾", 'j' to "𝒿", 'k' to "𝓀", 'l' to "𝓁", 'm' to "𝓂",
        'n' to "𝓃", 'o' to "ℴ", 'p' to "𝓅", 'q' to "𝓆", 'r' to "𝓇", 's' to "𝓈", 't' to "𝓉", 'u' to "𝓊", 'v' to "𝓋", 'w' to "𝓌", 'x' to "𝓍", 'y' to "𝓎", 'z' to "𝓏",
        'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ", 'G' to "𝒢", 'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ", 'M' to "ℳ",
        'N' to "𝒩", 'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ", 'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰", 'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳", 'Y' to "𝒴", 'Z' to "𝒵",
        'ñ' to "𝓃\u0303", 'Ñ' to "𝒩\u0303",
        'á' to "𝒶\u0301", 'é' to "ℯ\u0301", 'í' to "𝒾\u0301", 'ó' to "ℴ\u0301", 'ú' to "𝓊\u0301",
        'Á' to "𝒜\u0301", 'É' to "ℰ\u0301", 'Í' to "ℐ\u0301", 'Ó' to "𝒪\u0301", 'Ú' to "𝒰\u0301"
    )
    private val monoMap = mapOf(
        'a' to "𝚊", 'b' to "𝚋", 'c' to "𝚌", 'd' to "𝚍", 'e' to "𝚎", 'f' to "𝚏", 'g' to "𝚐", 'h' to "𝚑", 'i' to "𝚒", 'j' to "𝚓", 'k' to "𝚔", 'l' to "𝚕", 'm' to "𝚖",
        'n' to "𝚗", 'o' to "𝚘", 'p' to "𝚙", 'q' to "𝚚", 'r' to "𝚛", 's' to "𝚜", 't' to "𝚝", 'u' to "𝚞", 'v' to "𝚟", 'w' to "𝚠", 'x' to "𝚡", 'y' to "𝚢", 'z' to "𝚣",
        'A' to "𝙰", 'B' to "𝙱", 'C' to "𝙲", 'D' to "𝙳", 'E' to "𝙴", 'F' to "𝙵", 'G' to "𝙶", 'H' to "𝙷", 'I' to "𝙸", 'J' to "𝙹", 'K' to "𝙺", 'L' to "𝙻", 'M' to "𝙼",
        'N' to "𝙽", 'O' to "𝙾", 'P' to "𝙿", 'Q' to "𝚀", 'R' to "𝚁", 'S' to "𝚂", 'T' to "𝚃", 'U' to "𝚄", 'V' to "𝚅", 'W' to "𝚆", 'X' to "𝚇", 'Y' to "𝚈", 'Z' to "𝚉",
        'ñ' to "𝚗\u0303", 'Ñ' to "𝙽\u0303",
        'á' to "𝚊\u0301", 'é' to "𝚎\u0301", 'í' to "𝚒\u0301", 'ó' to "𝚘\u0301", 'ú' to "𝚞\u0301",
        'Á' to "𝙰\u0301", 'É' to "𝙴\u0301", 'Í' to "𝙸\u0301", 'Ó' to "𝙾\u0301", 'Ú' to "𝚄\u0301"
    )

    private val accentMap = mapOf(
        'a' to 'á', 'e' to 'é', 'i' to 'í', 'o' to 'ó', 'u' to 'ú',
        'A' to 'Á', 'E' to 'É', 'I' to 'Í', 'O' to 'Ó', 'U' to 'Ú'
    )

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        clickSoundId = soundPool.load(this, R.raw.key_click, 1)

        popupText = TextView(this).apply {
            textSize = 24f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        keyPopup = PopupWindow(popupText, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            isTouchable = false
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (::rootContainer.isInitialized) renderKeyboard()
    }

    override fun onCreateInputView(): View {
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(10))
        }
        renderKeyboard()
        return rootContainer
    }

    private fun isDarkTheme(): Boolean {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        return when (prefs.getInt("theme_mode", 0)) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun getKeyHeightDp(): Int {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        return when (prefs.getInt("key_height", 1)) {
            0 -> 38
            2 -> 50
            else -> 44
        }
    }

    private fun renderKeyboard() {
        rootContainer.removeAllViews()
        val dark = isDarkTheme()
        val bgRoot = if (dark) "#121316" else "#ECEFF1"
        val bgKey = if (dark) "#2B2D31" else "#FFFFFF"
        val bgKeyPressed = if (dark) "#43464C" else "#E0E0E0"
        val bgAction = if (dark) "#1F2125" else "#CFD8DC"
        val bgActionPressed = if (dark) "#34373E" else "#B0BEC5"
        val textPrimary = if (dark) "#F1F3F4" else "#202124"
        val textSecondary = if (dark) "#9AA0A6" else "#5F6368"
        val accentBlue = if (dark) "#8AB4F8" else "#1A73E8"
        val accentText = if (dark) "#121316" else "#FFFFFF"

        rootContainer.setBackgroundColor(Color.parseColor(bgRoot))

        // 1. Barra superior estilo Gboard (Fuentes + Ajustes + Cambio de teclado)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(5))
        }
        val fonts = listOf("Normal", "𝐍𝐞𝐠𝐫𝐢𝐭𝐚", "𝒞𝓊𝓇𝓈𝒾𝓋𝒶", "𝙼𝚘𝚗𝚘")
        fonts.forEachIndexed { idx, label ->
            val isSelected = currentFontMode == idx
            topBar.addView(createStyledButton(
                label = label,
                weight = 1f,
                bgHex = if (isSelected) accentBlue else bgAction,
                pressedHex = if (isSelected) accentBlue else bgActionPressed,
                textColorHex = if (isSelected) accentText else textPrimary,
                textSizeSp = 12f,
                heightDp = 36
            ) {
                playClick()
                currentFontMode = idx
                renderKeyboard()
            })
        }
        topBar.addView(createStyledButton("⚙", weight = 0.55f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, textSizeSp = 15f, heightDp = 36) {
            playClick()
            val intent = Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
        })
        topBar.addView(createStyledButton("🌐", weight = 0.55f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, textSizeSp = 14f, heightDp = 36) {
            playClick()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        rootContainer.addView(topBar)

        // 2. Filas según capa activa
        val kHeight = getKeyHeightDp()
        when (currentLayer) {
            0 -> renderLettersLayer(bgKey, bgKeyPressed, bgAction, bgActionPressed, textPrimary, accentBlue, accentText, kHeight, dark)
            1 -> renderNumbersLayer(bgKey, bgKeyPressed, bgAction, bgActionPressed, textPrimary, kHeight)
            2 -> renderSymbolsLayer(bgKey, bgKeyPressed, bgAction, bgActionPressed, textPrimary, kHeight)
        }

        // 3. Fila inferior universal Gboard
        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeLabel = if (currentLayer == 0) "?123" else "ABC"
        bottomRow.addView(createStyledButton(modeLabel, weight = 1.4f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, textSizeSp = 13f, heightDp = kHeight) {
            playClick()
            currentLayer = if (currentLayer == 0) 1 else 0
            renderKeyboard()
        })
        bottomRow.addView(createStyledButton(",", weight = 0.9f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
            playClick()
            currentInputConnection?.commitText(",", 1)
        })
        bottomRow.addView(createStyledButton("español", weight = 4.2f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textSecondary, textSizeSp = 13f, heightDp = kHeight) {
            playClick()
            currentInputConnection?.commitText(" ", 1)
        })
        bottomRow.addView(createStyledButton(".", weight = 0.9f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
            playClick()
            currentInputConnection?.commitText(".", 1)
        })
        bottomRow.addView(createStyledButton("↵", weight = 1.4f, bgHex = accentBlue, pressedHex = accentBlue, textColorHex = accentText, heightDp = kHeight) {
            playClick()
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        })
        rootContainer.addView(bottomRow)
    }

    private fun renderLettersLayer(
        bgKey: String, bgKeyPressed: String, bgAction: String, bgActionPressed: String,
        textPrimary: String, accentBlue: String, accentText: String, kHeight: Int, dark: Boolean
    ) {
        val rows = listOf("qwertyuiop", "asdfghjklñ")
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in row) {
                val displayChar = if (isShift) ch.uppercaseChar() else ch
                val styled = transformChar(displayChar)
                val btn = createStyledButton(styled, weight = 1f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {}
                attachLetterTouch(btn, displayChar, styled, dark)
                rowLayout.addView(btn)
            }
            rootContainer.addView(rowLayout)
        }

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton(
            label = if (isShift) "⬆" else "⇧",
            weight = 1.4f,
            bgHex = if (isShift) accentBlue else bgAction,
            pressedHex = if (isShift) accentBlue else bgActionPressed,
            textColorHex = if (isShift) accentText else textPrimary,
            heightDp = kHeight
        ) {
            playClick()
            isShift = !isShift
            renderKeyboard()
        })
        for (ch in "zxcvbnm") {
            val displayChar = if (isShift) ch.uppercaseChar() else ch
            val styled = transformChar(displayChar)
            val btn = createStyledButton(styled, weight = 1f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {}
            attachLetterTouch(btn, displayChar, styled, dark)
            row3.addView(btn)
        }
        row3.addView(createBackspaceButton(bgAction, bgActionPressed, textPrimary, kHeight))
        rootContainer.addView(row3)
    }

    private fun attachLetterTouch(btn: Button, rawChar: Char, styledChar: String, dark: Boolean) {
        val handler = Handler(Looper.getMainLooper())
        var longPressed = false
        val accentChar = accentMap[rawChar]
        val longPressRunnable = Runnable {
            if (accentChar != null) {
                longPressed = true
                val styledAccent = transformChar(accentChar)
                popupText?.text = styledAccent
                currentInputConnection?.commitText(styledAccent, 1)
                if (isShift) { isShift = false; renderKeyboard() }
            }
        }
        btn.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    longPressed = false
                    playClick()
                    showKeyPopup(v, styledChar, dark)
                    if (accentChar != null) handler.postDelayed(longPressRunnable, 380)
                    false
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    keyPopup?.dismiss()
                    if (!longPressed) {
                        currentInputConnection?.commitText(styledChar, 1)
                        if (isShift) { isShift = false; renderKeyboard() }
                    }
                    false
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    keyPopup?.dismiss()
                    false
                }
                else -> false
            }
        }
    }

    private fun showKeyPopup(anchor: View, label: String, dark: Boolean) {
        try {
            val bg = GradientDrawable().apply {
                setColor(Color.parseColor(if (dark) "#3C4043" else "#FFFFFF"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor(if (dark) "#5F6368" else "#DADCE0"))
            }
            popupText?.background = bg
            popupText?.setTextColor(Color.parseColor(if (dark) "#FFFFFF" else "#202124"))
            popupText?.text = label
            popupText?.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val pw = popupText?.measuredWidth ?: dp(44)
            val ph = popupText?.measuredHeight ?: dp(52)
            val offsetX = (anchor.width - pw) / 2
            val offsetY = -anchor.height - ph - dp(4)
            if (keyPopup?.isShowing == true) {
                keyPopup?.update(anchor, offsetX, offsetY, -1, -1)
            } else {
                keyPopup?.showAsDropDown(anchor, offsetX, offsetY)
            }
        } catch (_: Exception) {}
    }

    private fun renderNumbersLayer(bgKey: String, bgKeyPressed: String, bgAction: String, bgActionPressed: String, textPrimary: String, kHeight: Int) {
        val numRows = listOf(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
            listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
        )
        for (r in numRows) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createStyledButton(sym, weight = 1f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
                    playClick()
                    currentInputConnection?.commitText(sym, 1)
                })
            }
            rootContainer.addView(rowLayout)
        }

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton("=\\<", weight = 1.4f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, textSizeSp = 12f, heightDp = kHeight) {
            playClick()
            currentLayer = 2
            renderKeyboard()
        })
        for (sym in listOf("*", "\"", "'", ":", ";", "!", "?", "¿", "¡")) {
            row3.addView(createStyledButton(sym, weight = 0.85f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
                playClick()
                currentInputConnection?.commitText(sym, 1)
            })
        }
        row3.addView(createBackspaceButton(bgAction, bgActionPressed, textPrimary, kHeight))
        rootContainer.addView(row3)
    }

    private fun renderSymbolsLayer(bgKey: String, bgKeyPressed: String, bgAction: String, bgActionPressed: String, textPrimary: String, kHeight: Int) {
        val symRows = listOf(
            listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"),
            listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\")
        )
        for (r in symRows) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createStyledButton(sym, weight = 1f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
                    playClick()
                    currentInputConnection?.commitText(sym, 1)
                })
            }
            rootContainer.addView(rowLayout)
        }

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton("?123", weight = 1.4f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, textSizeSp = 12f, heightDp = kHeight) {
            playClick()
            currentLayer = 1
            renderKeyboard()
        })
        for (sym in listOf("%", "©", "®", "™", "✓", "[", "]", "<", ">")) {
            row3.addView(createStyledButton(sym, weight = 0.85f, bgHex = bgKey, pressedHex = bgKeyPressed, textColorHex = textPrimary, heightDp = kHeight) {
                playClick()
                currentInputConnection?.commitText(sym, 1)
            })
        }
        row3.addView(createBackspaceButton(bgAction, bgActionPressed, textPrimary, kHeight))
        rootContainer.addView(row3)
    }

    private fun createBackspaceButton(bgAction: String, bgActionPressed: String, textPrimary: String, kHeight: Int): Button {
        val btn = createStyledButton("⌫", weight = 1.4f, bgHex = bgAction, pressedHex = bgActionPressed, textColorHex = textPrimary, heightDp = kHeight) {}
        val handler = Handler(Looper.getMainLooper())
        val deleteRunnable = object : Runnable {
            override fun run() {
                currentInputConnection?.deleteSurroundingText(1, 0)
                handler.postDelayed(this, 60)
            }
        }
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    playClick()
                    currentInputConnection?.deleteSurroundingText(1, 0)
                    handler.postDelayed(deleteRunnable, 350)
                    false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(deleteRunnable)
                    false
                }
                else -> false
            }
        }
        return btn
    }

    private fun createStyledButton(
        label: String,
        weight: Float,
        bgHex: String,
        pressedHex: String,
        textColorHex: String,
        textSizeSp: Float = 18f,
        heightDp: Int = 44,
        onClick: () -> Unit
    ): Button {
        val normalDrawable = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(6).toFloat()
        }
        val pressedDrawable = GradientDrawable().apply {
            setColor(Color.parseColor(pressedHex))
            cornerRadius = dp(6).toFloat()
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable)
            addState(intArrayOf(), normalDrawable)
        }

        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = textSizeSp
            setTextColor(Color.parseColor(textColorHex))
            background = states
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            minimumWidth = 0
            minWidth = 0
            minimumHeight = dp(heightDp)
            minHeight = dp(heightDp)
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun playClick() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("sound_enabled", true)) return
        val vol = prefs.getInt("sound_volume", 80) / 100f
        if (clickSoundId != 0 && vol > 0f) {
            soundPool.play(clickSoundId, vol, vol, 1, 0, 1f)
        }
    }

    private fun transformChar(c: Char): String = when (currentFontMode) {
        1 -> boldMap[c] ?: c.toString()
        2 -> scriptMap[c] ?: c.toString()
        3 -> monoMap[c] ?: c.toString()
        else -> c.toString()
    }

    override fun onDestroy() {
        keyPopup?.dismiss()
        soundPool.release()
        super.onDestroy()
    }
}
