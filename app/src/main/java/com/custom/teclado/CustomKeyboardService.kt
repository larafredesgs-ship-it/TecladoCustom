package com.custom.teclado

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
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
import android.view.textservice.*
import android.widget.*
import java.io.File
import java.util.Locale

class CustomKeyboardService : InputMethodService(), SpellCheckerSession.SpellCheckerSessionListener {
    private lateinit var soundPool: SoundPool
    private var clickSoundId: Int = 0
    private var loadedCustomAudioTime: Long = -1L
    private var currentFontMode = 0
    private var currentLayer = 0
    private var isShift = false
    private lateinit var rootContainer: LinearLayout
    private lateinit var suggestionsContainer: LinearLayout
    private var keyPopup: PopupWindow? = null
    private var fontMenuPopup: PopupWindow? = null
    private var popupText: TextView? = null
    private var spellSession: SpellCheckerSession? = null
    private val currentWord = StringBuilder()
    private var topAutoSuggestion: String? = null

    data class ThemePalette(
        val bgRoot: String, val bgKey: String, val bgKeyPressed: String,
        val bgAction: String, val bgActionPressed: String,
        val textPrimary: String, val textSecondary: String,
        val accent: String, val accentText: String
    )

    private val boldMap = mapOf(
        'a' to "𝐚", 'b' to "𝐛", 'c' to "𝐜", 'd' to "𝐝", 'e' to "𝐞", 'f' to "𝐟", 'g' to "𝐠", 'h' to "𝐡", 'i' to "𝐢", 'j' to "𝐣", 'k' to "𝐤", 'l' to "𝐥", 'm' to "𝐦",
        'n' to "𝐧", 'o' to "𝐨", 'p' to "𝐩", 'q' to "𝐪", 'r' to "𝐫", 's' to "𝐬", 't' to "𝐭", 'u' to "𝐮", 'v' to "𝐯", 'w' to "𝐰", 'x' to "𝐱", 'y' to "𝐲", 'z' to "𝐳",
        'A' to "𝐀", 'B' to "𝐁", 'C' to "𝐂", 'D' to "𝐃", 'E' to "𝐄", 'F' to "𝐅", 'G' to "𝐆", 'H' to "𝐇", 'I' to "𝐈", 'J' to "𝐉", 'K' to "𝐊", 'L' to "𝐋", 'M' to "𝐌",
        'N' to "𝐍", 'O' to "𝐎", 'P' to "𝐏", 'Q' to "𝐐", 'R' to "𝐑", 'S' to "𝐒", 'T' to "𝐓", 'U' to "𝐔", 'V' to "𝐕", 'W' to "𝐖", 'X' to "𝐗", 'Y' to "𝐘", 'Z' to "𝐙",
        'ñ' to "𝐧\u0303", 'Ñ' to "𝐍\u0303", 'á' to "𝐚\u0301", 'é' to "𝐞\u0301", 'í' to "𝐢\u0301", 'ó' to "𝐨\u0301", 'ú' to "𝐮\u0301",
        'Á' to "𝐀\u0301", 'É' to "𝐄\u0301", 'Í' to "𝐈\u0301", 'Ó' to "𝐎\u0301", 'Ú' to "𝐔\u0301"
    )
    private val scriptMap = mapOf(
        'a' to "𝒶", 'b' to "𝒷", 'c' to "𝒸", 'd' to "𝒹", 'e' to "ℯ", 'f' to "𝒻", 'g' to "ℊ", 'h' to "𝒽", 'i' to "𝒾", 'j' to "𝒿", 'k' to "𝓀", 'l' to "𝓁", 'm' to "𝓂",
        'n' to "𝓃", 'o' to "ℴ", 'p' to "𝓅", 'q' to "𝓆", 'r' to "𝓇", 's' to "𝓈", 't' to "𝓉", 'u' to "𝓊", 'v' to "𝓋", 'w' to "𝓌", 'x' to "𝓍", 'y' to "𝓎", 'z' to "𝓏",
        'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ", 'G' to "𝒢", 'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ", 'M' to "ℳ",
        'N' to "𝒩", 'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ", 'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰", 'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳", 'Y' to "𝒴", 'Z' to "𝒵",
        'ñ' to "𝓃\u0303", 'Ñ' to "𝒩\u0303", 'á' to "𝒶\u0301", 'é' to "ℯ\u0301", 'í' to "𝒾\u0301", 'ó' to "ℴ\u0301", 'ú' to "𝓊\u0301",
        'Á' to "𝒜\u0301", 'É' to "ℰ\u0301", 'Í' to "ℐ\u0301", 'Ó' to "𝒪\u0301", 'Ú' to "𝒰\u0301"
    )
    private val monoMap = mapOf(
        'a' to "𝚊", 'b' to "𝚋", 'c' to "𝚌", 'd' to "𝚍", 'e' to "𝚎", 'f' to "𝚏", 'g' to "𝚐", 'h' to "𝚑", 'i' to "𝚒", 'j' to "𝚓", 'k' to "𝚔", 'l' to "𝚕", 'm' to "𝚖",
        'n' to "𝚗", 'o' to "𝚘", 'p' to "𝚙", 'q' to "𝚚", 'r' to "𝚛", 's' to "𝚜", 't' to "𝚝", 'u' to "𝚞", 'v' to "𝚟", 'w' to "𝚠", 'x' to "𝚡", 'y' to "𝚢", 'z' to "𝚣",
        'A' to "𝙰", 'B' to "𝙱", 'C' to "𝙲", 'D' to "𝙳", 'E' to "𝙴", 'F' to "𝙵", 'G' to "𝙶", 'H' to "𝙷", 'I' to "𝙸", 'J' to "𝙹", 'K' to "𝙺", 'L' to "𝙻", 'M' to "𝙼",
        'N' to "𝙽", 'O' to "𝙾", 'P' to "𝙿", 'Q' to "𝚀", 'R' to "𝚁", 'S' to "𝚂", 'T' to "𝚃", 'U' to "𝚄", 'V' to "𝚅", 'W' to "𝚆", 'X' to "𝚇", 'Y' to "𝚈", 'Z' to "𝚉",
        'ñ' to "𝚗\u0303", 'Ñ' to "𝙽\u0303", 'á' to "𝚊\u0301", 'é' to "𝚎\u0301", 'í' to "𝚒\u0301", 'ó' to "𝚘\u0301", 'ú' to "𝚞\u0301",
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
        soundPool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build()
        reloadSoundIfNeeded()

        val tsm = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        spellSession = tsm?.newSpellCheckerSession(null, Locale.getDefault(), this, true)

        popupText = TextView(this).apply {
            textSize = 24f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        keyPopup = PopupWindow(popupText, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            isTouchable = false
        }
    }

    private fun reloadSoundIfNeeded() {
        val customAudio = File(filesDir, "custom_click.audio")
        if (customAudio.exists()) {
            if (loadedCustomAudioTime != customAudio.lastModified()) {
                clickSoundId = soundPool.load(customAudio.absolutePath, 1)
                loadedCustomAudioTime = customAudio.lastModified()
            }
        } else if (loadedCustomAudioTime != 0L) {
            clickSoundId = soundPool.load(this, R.raw.key_click, 1)
            loadedCustomAudioTime = 0L
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentWord.clear()
        topAutoSuggestion = null
        reloadSoundIfNeeded()
        if (::rootContainer.isInitialized) renderKeyboard()
    }

    override fun onCreateInputView(): View {
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(5), dp(4), dp(10))
        }
        renderKeyboard()
        return rootContainer
    }

    private fun getActivePalette(): Triple<ThemePalette, Boolean, Int> {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val mode = prefs.getInt("theme_mode", 0)
        val alphaPct = prefs.getInt("key_alpha", 85)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val lightGboard = ThemePalette("#ECEFF1", "#FFFFFF", "#E0E0E0", "#CFD8DC", "#B0BEC5", "#202124", "#5F6368", "#1A73E8", "#FFFFFF")
        val darkGboard = ThemePalette("#121316", "#2B2D31", "#43464C", "#1F2125", "#34373E", "#F1F3F4", "#9AA0A6", "#8AB4F8", "#121316")

        return when (mode) {
            1 -> Triple(lightGboard, false, 100)
            2 -> Triple(darkGboard, true, 100)
            3 -> Triple(ThemePalette("#0D2137", "#19385A", "#275180", "#122B47", "#1E426B", "#E3F2FD", "#90CAF9", "#42A5F5", "#0D2137"), true, 100)
            4 -> Triple(ThemePalette("#FCE4EC", "#FFFFFF", "#F8BBD0", "#F48FB1", "#F06292", "#4A148C", "#880E4F", "#D81B60", "#FFFFFF"), false, 100)
            5 -> Triple(ThemePalette("#1A1025", "#2D1E3E", "#442E5C", "#221630", "#36234B", "#F3E5F5", "#CE93D8", "#BA68C8", "#1A1025"), true, 100)
            6 -> Triple(darkGboard, true, alphaPct)
            else -> Triple(if (systemDark) darkGboard else lightGboard, systemDark, 100)
        }
    }

    private fun applyAlphaToHex(hex: String, alphaPct: Int): Int {
        val baseColor = Color.parseColor(hex)
        if (alphaPct >= 100) return baseColor
        val alpha = (255 * (alphaPct / 100f)).toInt().coerceIn(40, 255)
        return Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
    }

    private fun getKeyCornerRadiusPx(): Float {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val dpVal = when (prefs.getInt("key_shape", 0)) {
            1 -> 1
            2 -> 16
            3 -> 50
            else -> 6
        }
        return dp(dpVal).toFloat()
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
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val (palette, isDark, keyAlpha) = getActivePalette()
        val themeMode = prefs.getInt("theme_mode", 0)

        val bgFile = File(filesDir, "custom_bg.jpg")
        if (themeMode == 6 && bgFile.exists()) {
            val bmp = BitmapFactory.decodeFile(bgFile.absolutePath)
            if (bmp != null) rootContainer.background = BitmapDrawable(resources, bmp)
            else rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        } else {
            rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        }

        // Barra superior moderna
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }

        val fontIcons = listOf("Aa", "𝐀𝐚", "𝒜𝒶", "𝙰𝚊")
        val fontBtn = createStyledButton(
            label = fontIcons[currentFontMode],
            weight = 0.85f,
            bgHex = if (currentFontMode == 0) palette.bgAction else palette.accent,
            pressedHex = palette.bgActionPressed,
            textColorHex = if (currentFontMode == 0) palette.textPrimary else palette.accentText,
            textSizeSp = 15f,
            heightDp = 36,
            alphaPct = keyAlpha
        ) {}
        fontBtn.setOnClickListener { anchor ->
            playClick()
            showModernFontMenu(anchor, palette)
        }
        topBar.addView(fontBtn)

        suggestionsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 3.2f)
        }
        renderDefaultSuggestions(palette, keyAlpha)
        topBar.addView(suggestionsContainer)

        topBar.addView(createStyledButton("⚙", weight = 0.7f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 15f, heightDp = 36, alphaPct = keyAlpha) {
            playClick()
            val intent = Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
        })
        topBar.addView(createStyledButton("🌐", weight = 0.7f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 14f, heightDp = 36, alphaPct = keyAlpha) {
            playClick()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        rootContainer.addView(topBar)

        val kHeight = getKeyHeightDp()
        when (currentLayer) {
            0 -> renderLettersLayer(palette, kHeight, isDark, keyAlpha)
            1 -> renderNumbersLayer(palette, kHeight, keyAlpha)
            2 -> renderSymbolsLayer(palette, kHeight, keyAlpha)
        }

        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeLabel = if (currentLayer == 0) "?123" else "ABC"
        bottomRow.addView(createStyledButton(modeLabel, weight = 1.4f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 13f, heightDp = kHeight, alphaPct = keyAlpha) {
            playClick()
            currentLayer = if (currentLayer == 0) 1 else 0
            renderKeyboard()
        })
        bottomRow.addView(createStyledButton(",", weight = 0.9f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = keyAlpha) {
            playClick()
            commitWordBoundary(",", false)
        })
        bottomRow.addView(createStyledButton("español", weight = 4.2f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textSecondary, textSizeSp = 13f, heightDp = kHeight, alphaPct = keyAlpha) {
            playClick()
            commitWordBoundary(" ", true)
        })
        bottomRow.addView(createStyledButton(".", weight = 0.9f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = keyAlpha) {
            playClick()
            commitWordBoundary(".", false)
        })
        bottomRow.addView(createStyledButton("↵", weight = 1.4f, bgHex = palette.accent, pressedHex = palette.accent, textColorHex = palette.accentText, heightDp = kHeight, alphaPct = 100) {
            playClick()
            currentWord.clear()
            topAutoSuggestion = null
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        })
        rootContainer.addView(bottomRow)
    }

    private fun showModernFontMenu(anchor: View, palette: ThemePalette) {
        fontMenuPopup?.dismiss()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(palette.bgKey))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor(palette.accent))
            }
        }
        val options = listOf(
            "Aa  Normal (Gboard)",
            "𝐀𝐚  𝐍𝐞𝐠𝐫𝐢𝐭𝐚 𝐒𝐞𝐫𝐢𝐟",
            "𝒜𝒶  𝒞𝓊𝓇𝓈𝒾𝓋𝒶 𝒮𝒸𝓇𝒾𝓅𝓉",
            "𝙰𝚊  𝙼𝚘𝚗𝚘𝚎𝚜𝚙𝚊𝚌𝚒𝚘"
        )
        options.forEachIndexed { idx, label ->
            val selected = currentFontMode == idx
            val itemBtn = TextView(this).apply {
                text = label
                textSize = 15f
                if (selected) setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (selected) palette.accentText else palette.textPrimary))
                setPadding(dp(16), dp(11), dp(20), dp(11))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (selected) palette.accent else palette.bgAction))
                    cornerRadius = dp(12).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, dp(3), 0, dp(3))
                }
                setOnClickListener {
                    playClick()
                    currentFontMode = idx
                    fontMenuPopup?.dismiss()
                    renderKeyboard()
                }
            }
            card.addView(itemBtn)
        }
        fontMenuPopup = PopupWindow(card, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(8).toFloat()
            showAsDropDown(anchor, 0, dp(6))
        }
    }

    private fun renderDefaultSuggestions(palette: ThemePalette, alphaPct: Int) {
        if (!::suggestionsContainer.isInitialized) return
        suggestionsContainer.removeAllViews()
        topAutoSuggestion = null
        for (em in listOf("😂", "❤️", "👍", "🔥")) {
            suggestionsContainer.addView(createStyledButton(em, weight = 1f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 15f, heightDp = 34, alphaPct = alphaPct) {
                playClick()
                currentInputConnection?.commitText(em, 1)
            })
        }
    }

    private fun requestSpellSuggestions() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("suggestions_enabled", true) || currentFontMode != 0 || currentWord.length < 2) {
            val (palette, _, alphaPct) = getActivePalette()
            renderDefaultSuggestions(palette, alphaPct)
            return
        }
        spellSession?.getSentenceSuggestions(arrayOf(TextInfo(currentWord.toString())), 3)
    }

    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
        val (palette, _, alphaPct) = getActivePalette()
        val suggestions = mutableListOf<String>()
        results?.firstOrNull()?.let { ssi ->
            for (i in 0 until ssi.suggestionsCount) {
                val si = ssi.getSuggestionsInfoAt(i)
                for (j in 0 until si.suggestionsCount.coerceAtMost(3)) {
                    val word = si.getSuggestionAt(j)
                    if (!word.isNullOrBlank() && !suggestions.contains(word)) suggestions.add(word)
                }
            }
        }
        Handler(Looper.getMainLooper()).post {
            if (!::suggestionsContainer.isInitialized) return@post
            if (suggestions.isEmpty()) { renderDefaultSuggestions(palette, alphaPct); return@post }
            topAutoSuggestion = suggestions.firstOrNull()
            suggestionsContainer.removeAllViews()
            suggestions.take(3).forEachIndexed { idx, suggestion ->
                val isPrimary = (idx == 0)
                suggestionsContainer.addView(createStyledButton(
                    label = suggestion, weight = 1f,
                    bgHex = if (isPrimary) palette.accent else palette.bgKey,
                    pressedHex = palette.bgKeyPressed,
                    textColorHex = if (isPrimary) palette.accentText else palette.textPrimary,
                    textSizeSp = 13f, heightDp = 34, alphaPct = alphaPct
                ) {
                    playClick()
                    currentInputConnection?.deleteSurroundingText(currentWord.length, 0)
                    currentInputConnection?.commitText("$suggestion ", 1)
                    currentWord.clear()
                    renderDefaultSuggestions(palette, alphaPct)
                })
            }
        }
    }

    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {}

    private fun commitWordBoundary(symbol: String, isSpace: Boolean) {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (isSpace && prefs.getBoolean("auto_correct_space", false) && currentFontMode == 0 && currentWord.length >= 2 && !topAutoSuggestion.isNullOrBlank()) {
            currentInputConnection?.deleteSurroundingText(currentWord.length, 0)
            currentInputConnection?.commitText("$topAutoSuggestion ", 1)
        } else {
            currentInputConnection?.commitText(symbol, 1)
        }
        currentWord.clear()
        topAutoSuggestion = null
        val (palette, _, alphaPct) = getActivePalette()
        renderDefaultSuggestions(palette, alphaPct)
    }

    private fun renderLettersLayer(palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        for (row in listOf("qwertyuiop", "asdfghjklñ")) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in row) {
                val displayChar = if (isShift) ch.uppercaseChar() else ch
                val styled = transformChar(displayChar)
                val btn = createStyledButton(styled, weight = 1f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) {}
                attachLetterTouch(btn, displayChar, styled, isDark)
                rowLayout.addView(btn)
            }
            rootContainer.addView(rowLayout)
        }

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton(
            label = if (isShift) "⬆" else "⇧", weight = 1.4f,
            bgHex = if (isShift) palette.accent else palette.bgAction,
            pressedHex = if (isShift) palette.accent else palette.bgActionPressed,
            textColorHex = if (isShift) palette.accentText else palette.textPrimary,
            heightDp = kHeight, alphaPct = alphaPct
        ) { playClick(); isShift = !isShift; renderKeyboard() })

        for (ch in "zxcvbnm") {
            val displayChar = if (isShift) ch.uppercaseChar() else ch
            val styled = transformChar(displayChar)
            val btn = createStyledButton(styled, weight = 1f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) {}
            attachLetterTouch(btn, displayChar, styled, isDark)
            row3.addView(btn)
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct))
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
                currentWord.append(accentChar)
                requestSpellSuggestions()
                if (isShift) { isShift = false; renderKeyboard() }
            }
        }
        btn.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    longPressed = false; playClick(); showKeyPopup(v, styledChar, dark)
                    if (accentChar != null) handler.postDelayed(longPressRunnable, 360)
                    false
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable); keyPopup?.dismiss()
                    if (!longPressed) {
                        currentInputConnection?.commitText(styledChar, 1)
                        currentWord.append(rawChar)
                        requestSpellSuggestions()
                        if (isShift) { isShift = false; renderKeyboard() }
                    }
                    false
                }
                MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(longPressRunnable); keyPopup?.dismiss(); false }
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
            if (keyPopup?.isShowing == true) keyPopup?.update(anchor, offsetX, offsetY, -1, -1)
            else keyPopup?.showAsDropDown(anchor, offsetX, offsetY)
        } catch (_: Exception) {}
    }

    private fun renderNumbersLayer(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        for (r in listOf(listOf("1","2","3","4","5","6","7","8","9","0"), listOf("@","#","$","_","&","-","+","(",")","/"))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createStyledButton(sym, weight = 1f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) { playClick(); commitWordBoundary(sym, false) })
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton("=\\<", weight = 1.4f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 12f, heightDp = kHeight, alphaPct = alphaPct) { playClick(); currentLayer = 2; renderKeyboard() })
        for (sym in listOf("*","\"","'",":",";","!","?","¿","¡")) {
            row3.addView(createStyledButton(sym, weight = 0.85f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) { playClick(); commitWordBoundary(sym, false) })
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun renderSymbolsLayer(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        for (r in listOf(listOf("~","`","|","•","√","π","÷","×","§","Δ"), listOf("£","¢","€","¥","^","°","=","{","}","\\"))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createStyledButton(sym, weight = 1f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) { playClick(); commitWordBoundary(sym, false) })
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createStyledButton("?123", weight = 1.4f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, textSizeSp = 12f, heightDp = kHeight, alphaPct = alphaPct) { playClick(); currentLayer = 1; renderKeyboard() })
        for (sym in listOf("%","©","®","™","✓","[","]","<",">")) {
            row3.addView(createStyledButton(sym, weight = 0.85f, bgHex = palette.bgKey, pressedHex = palette.bgKeyPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) { playClick(); commitWordBoundary(sym, false) })
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun createBackspaceButton(palette: ThemePalette, kHeight: Int, alphaPct: Int): Button {
        val btn = createStyledButton("⌫", weight = 1.4f, bgHex = palette.bgAction, pressedHex = palette.bgActionPressed, textColorHex = palette.textPrimary, heightDp = kHeight, alphaPct = alphaPct) {}
        val handler = Handler(Looper.getMainLooper())
        val deleteRunnable = object : Runnable {
            override fun run() { performDelete(); handler.postDelayed(this, 60) }
        }
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { playClick(); performDelete(); handler.postDelayed(deleteRunnable, 350); false }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(deleteRunnable); false }
                else -> false
            }
        }
        return btn
    }

    private fun performDelete() {
        currentInputConnection?.deleteSurroundingText(1, 0)
        if (currentWord.isNotEmpty()) { currentWord.deleteCharAt(currentWord.length - 1); requestSpellSuggestions() }
    }

    private fun createStyledButton(
        label: String, weight: Float, bgHex: String, pressedHex: String, textColorHex: String,
        textSizeSp: Float = 18f, heightDp: Int = 44, alphaPct: Int = 100, onClick: () -> Unit
    ): Button {
        val normalDrawable = GradientDrawable().apply { setColor(applyAlphaToHex(bgHex, alphaPct)); cornerRadius = getKeyCornerRadiusPx() }
        val pressedDrawable = GradientDrawable().apply { setColor(applyAlphaToHex(pressedHex, alphaPct)); cornerRadius = getKeyCornerRadiusPx() }
        val states = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable); addState(intArrayOf(), normalDrawable) }
        return Button(this).apply {
            text = label; isAllCaps = false; textSize = textSizeSp; setTextColor(Color.parseColor(textColorHex))
            background = states; gravity = Gravity.CENTER; setPadding(0, 0, 0, 0)
            minimumWidth = 0; minWidth = 0; minimumHeight = dp(heightDp); minHeight = dp(heightDp)
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun playClick() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("sound_enabled", true)) return
        val vol = prefs.getInt("sound_volume", 85) / 100f
        if (clickSoundId != 0 && vol > 0f) soundPool.play(clickSoundId, vol, vol, 1, 0, 1f)
    }

    private fun transformChar(c: Char): String = when (currentFontMode) {
        1 -> boldMap[c] ?: c.toString()
        2 -> scriptMap[c] ?: c.toString()
        3 -> monoMap[c] ?: c.toString()
        else -> c.toString()
    }

    override fun onDestroy() {
        keyPopup?.dismiss(); fontMenuPopup?.dismiss(); spellSession?.close(); soundPool.release(); super.onDestroy()
    }
}
