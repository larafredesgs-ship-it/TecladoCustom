package com.custom.teclado

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
    private var keyPopup: PopupWindow? = null
    private var altCharsPopup: PopupWindow? = null
    private var fontMenuPopup: PopupWindow? = null
    private var popupText: TextView? = null
    private var spellSession: SpellCheckerSession? = null
    private val currentWord = StringBuilder()
    private var topAutoSuggestion: String? = null

    // Caché en memoria para cero latencia al escribir
    private var prefSoundEnabled = true
    private var prefSoundVol = 0.85f
    private var prefVibrateEnabled = true
    private var prefVibrateMs = 18L
    private var prefAutoCorrect = true
    private var cachedVibrator: Vibrator? = null
    private val letterButtons = mutableListOf<Pair<Button, Char>>()
    private var shiftButtonRef: Button? = null
    private var activePaletteCache: ThemePalette? = null

    data class ThemePalette(
        val bgRoot: String, val bgKey: String, val bgKeyShadow: String, val bgKeyPressed: String,
        val bgAction: String, val bgActionPressed: String,
        val textPrimary: String, val accent: String, val accentText: String
    )

    private val boldMap = mapOf(
        'a' to "𝐚",'b' to "𝐛",'c' to "𝐜",'d' to "𝐝",'e' to "𝐞",'f' to "𝐟",'g' to "𝐠",'h' to "𝐡",'i' to "𝐢",'j' to "𝐣",'k' to "𝐤",'l' to "𝐥",'m' to "𝐦",
        'n' to "𝐧",'o' to "𝐨",'p' to "𝐩",'q' to "𝐪",'r' to "𝐫",'s' to "𝐬",'t' to "𝐭",'u' to "𝐮",'v' to "𝐯",'w' to "𝐰",'x' to "𝐱",'y' to "𝐲",'z' to "𝐳",
        'A' to "𝐀",'B' to "𝐁",'C' to "𝐂",'D' to "𝐃",'E' to "𝐄",'F' to "𝐅",'G' to "𝐆",'H' to "𝐇",'I' to "𝐈",'J' to "𝐉",'K' to "𝐊",'L' to "𝐋",'M' to "𝐌",
        'N' to "𝐍",'O' to "𝐎",'P' to "𝐏",'Q' to "𝐐",'R' to "𝐑",'S' to "𝐒",'T' to "𝐓",'U' to "𝐔",'V' to "𝐕",'W' to "𝐖",'X' to "𝐗",'Y' to "𝐘",'Z' to "𝐙",
        'ñ' to "𝐧\u0303",'Ñ' to "𝐍\u0303",'á' to "𝐚\u0301",'é' to "𝐞\u0301",'í' to "𝐢\u0301",'ó' to "𝐨\u0301",'ú' to "𝐮\u0301",
        'Á' to "𝐀\u0301",'É' to "𝐄\u0301",'Í' to "𝐈\u0301",'Ó' to "𝐎\u0301",'Ú' to "𝐔\u0301"
    )
    private val scriptMap = mapOf(
        'a' to "𝒶",'b' to "𝒷",'c' to "𝒸",'d' to "𝒹",'e' to "ℯ",'f' to "𝒻",'g' to "ℊ",'h' to "𝒽",'i' to "𝒾",'j' to "𝒿",'k' to "𝓀",'l' to "𝓁",'m' to "𝓂",
        'n' to "𝓃",'o' to "ℴ",'p' to "𝓅",'q' to "𝓆",'r' to "𝓇",'s' to "𝓈",'t' to "𝓉",'u' to "𝓊",'v' to "𝓋",'w' to "𝓌",'x' to "𝓍",'y' to "𝓎",'z' to "𝓏",
        'A' to "𝒜",'B' to "ℬ",'C' to "𝒞",'D' to "𝒟",'E' to "ℰ",'F' to "ℱ",'G' to "𝒢",'H' to "ℋ",'I' to "ℐ",'J' to "𝒥",'K' to "𝒦",'L' to "ℒ",'M' to "ℳ",
        'N' to "𝒩",'O' to "𝒪",'P' to "𝒫",'Q' to "𝒬",'R' to "ℛ",'S' to "𝒮",'T' to "𝒯",'U' to "𝒰",'V' to "𝒱",'W' to "𝒲",'X' to "𝒳",'Y' to "𝒴",'Z' to "𝒵",
        'ñ' to "𝓃\u0303",'Ñ' to "𝒩\u0303",'á' to "𝒶\u0301",'é' to "ℯ\u0301",'í' to "𝒾\u0301",'ó' to "ℴ\u0301",'ú' to "𝓊\u0301",
        'Á' to "𝒜\u0301",'É' to "ℰ\u0301",'Í' to "ℐ\u0301",'Ó' to "𝒪\u0301",'Ú' to "𝒰\u0301"
    )
    private val monoMap = mapOf(
        'a' to "𝚊",'b' to "𝚋",'c' to "𝚌",'d' to "𝚍",'e' to "𝚎",'f' to "𝚏",'g' to "𝚐",'h' to "𝚑",'i' to "𝚒",'j' to "𝚓",'k' to "𝚔",'l' to "𝚕",'m' to "𝚖",
        'n' to "𝚗",'o' to "𝚘",'p' to "𝚙",'q' to "𝚚",'r' to "𝚛",'s' to "𝚜",'t' to "𝚝",'u' to "𝚞",'v' to "𝚟",'w' to "𝚠",'x' to "𝚡",'y' to "𝚢",'z' to "𝚣",
        'A' to "𝙰",'B' to "𝙱",'C' to "𝙲",'D' to "𝙳",'E' to "𝙴",'F' to "𝙵",'G' to "𝙶",'H' to "𝙷",'I' to "𝙸",'J' to "𝙹",'K' to "𝙺",'L' to "𝙻",'M' to "𝙼",
        'N' to "𝙽",'O' to "𝙾",'P' to "𝙿",'Q' to "𝚀",'R' to "𝚁",'S' to "𝚂",'T' to "𝚃",'U' to "𝚄",'V' to "𝚅",'W' to "𝚆",'X' to "𝚇",'Y' to "𝚈",'Z' to "𝚉",
        'ñ' to "𝚗\u0303",'Ñ' to "𝙽\u0303",'á' to "𝚊\u0301",'é' to "𝚎\u0301",'í' to "𝚒\u0301",'ó' to "𝚘\u0301",'ú' to "𝚞\u0301",
        'Á' to "𝙰\u0301",'É' to "𝙴\u0301",'Í' to "𝙸\u0301",'Ó' to "𝙾\u0301",'Ú' to "𝚄\u0301"
    )
    private val altCharsMap = mapOf(
        'a' to listOf("á","à","ä","â","ã","å","æ"), 'e' to listOf("é","è","ë","ê","€"),
        'i' to listOf("í","ì","ï","î"), 'o' to listOf("ó","ò","ö","ô","õ","ø","œ"),
        'u' to listOf("ú","ù","ü","û"), 'n' to listOf("ñ","ń"), 'c' to listOf("ç","ć","č"), 's' to listOf("ß","ś","š"),
        'A' to listOf("Á","À","Ä","Â","Ã","Å","Æ"), 'E' to listOf("É","È","Ë","Ê"),
        'I' to listOf("Í","Ì","Ï","Î"), 'O' to listOf("Ó","Ò","Ö","Ô","Õ","Ø","Œ"),
        'U' to listOf("Ú","Ù","Ü","Û"), 'N' to listOf("Ñ","Ń"), 'C' to listOf("Ç","Ć","Č")
    )
    private val altSymMap = mapOf(
        "?" to listOf("¿","?"), "!" to listOf("¡","!"), "-" to listOf("–","—","•"),
        "." to listOf("…",".",","), "\"" to listOf("«","»","“","”"), "'" to listOf("‘","’","`"),
        "$" to listOf("€","£","¥","¢"), "%" to listOf("‰","%"), "=" to listOf("≠","≈","±")
    )

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        }
        refreshPrefsCache()
        reloadSoundIfNeeded()
        val tsm = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        spellSession = tsm?.newSpellCheckerSession(null, Locale.getDefault(), this, true)
        popupText = TextView(this).apply { textSize = 26f; gravity = Gravity.CENTER; setPadding(dp(15), dp(8), dp(15), dp(10)) }
        keyPopup = PopupWindow(popupText, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { isTouchable = false }
    }

    private fun refreshPrefsCache() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        prefSoundEnabled = prefs.getBoolean("sound_enabled", true)
        prefSoundVol = prefs.getInt("sound_volume", 85) / 100f
        prefVibrateEnabled = prefs.getBoolean("vibrate_enabled", true)
        prefVibrateMs = prefs.getInt("vibrate_strength", 18).coerceAtLeast(5).toLong()
        prefAutoCorrect = prefs.getBoolean("auto_correct_space", true)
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
        currentWord.clear(); topAutoSuggestion = null
        refreshPrefsCache()
        reloadSoundIfNeeded()
        if (::rootContainer.isInitialized) renderKeyboard()
    }

    override fun onCreateInputView(): View {
        rootContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(3), dp(8), dp(3), dp(10)) }
        renderKeyboard()
        return rootContainer
    }
    private fun getActivePalette(): Triple<ThemePalette, Boolean, Int> {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val mode = prefs.getInt("theme_mode", 0)
        val alphaPct = prefs.getInt("key_alpha", 85)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val iosLight = ThemePalette("#D1D5DB", "#FFFFFF", "#898A8D", "#E5E5EA", "#ACB3BF", "#8E95A2", "#000000", "#007AFF", "#FFFFFF")
        val iosDark = ThemePalette("#1C1C1E", "#48484A", "#121214", "#636366", "#2C2C2E", "#3A3A3C", "#FFFFFF", "#0A84FF", "#FFFFFF")
        return when (mode) {
            1 -> Triple(iosLight, false, 100)
            2 -> Triple(iosDark, true, 100)
            3 -> Triple(ThemePalette("#0D2137", "#19385A", "#081422", "#275180", "#122B47", "#1E426B", "#E3F2FD", "#42A5F5", "#0D2137"), true, 100)
            4 -> Triple(ThemePalette("#F9D5E5", "#FFFFFF", "#D49EB5", "#FCE4EC", "#F48FB1", "#F06292", "#4A148C", "#D81B60", "#FFFFFF"), false, 100)
            5 -> Triple(ThemePalette("#1A1025", "#2D1E3E", "#0F0816", "#442E5C", "#221630", "#36234B", "#F3E5F5", "#BA68C8", "#1A1025"), true, 100)
            6 -> Triple(iosDark, true, alphaPct)
            else -> Triple(if (systemDark) iosDark else iosLight, systemDark, 100)
        }
    }

    private fun applyAlphaToHex(hex: String, alphaPct: Int): Int {
        val baseColor = Color.parseColor(hex)
        if (alphaPct >= 100) return baseColor
        val alpha = (255 * (alphaPct / 100f)).toInt().coerceIn(45, 255)
        return Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
    }

    private fun getKeyHeightDp(): Int = when (getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE).getInt("key_height", 1)) {
        0 -> 40; 2 -> 52; else -> 45
    }

    private fun getKeyCornerRadiusPx(): Float = dp(when (getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE).getInt("key_shape", 0)) {
        1 -> 1; 2 -> 16; 3 -> 50; else -> 5
    }).toFloat()

    private fun updateShiftLabelsOnly() {
        val palette = activePaletteCache ?: return
        letterButtons.forEach { (btn, baseCh) ->
            val ch = if (isShift) baseCh.uppercaseChar() else baseCh
            btn.text = transformChar(ch)
        }
        shiftButtonRef?.text = if (isShift) "⬆" else "⇧"
        shiftButtonRef?.setTextColor(Color.parseColor(if (isShift) palette.accent else palette.textPrimary))
    }

    private fun renderKeyboard() {
        rootContainer.removeAllViews()
        letterButtons.clear()
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val (palette, isDark, keyAlpha) = getActivePalette()
        activePaletteCache = palette
        val bgFile = File(filesDir, "custom_bg.jpg")
        if (prefs.getInt("theme_mode", 0) == 6 && bgFile.exists()) {
            val bmp = BitmapFactory.decodeFile(bgFile.absolutePath)
            if (bmp != null) rootContainer.background = BitmapDrawable(resources, bmp)
            else rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        } else rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))

        val kHeight = getKeyHeightDp()
        when (currentLayer) {
            0 -> renderLettersLayer(palette, kHeight, isDark, keyAlpha)
            1 -> renderNumbersLayer(palette, kHeight, isDark, keyAlpha)
            2 -> renderSymbolsLayer(palette, kHeight, isDark, keyAlpha)
        }

        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, 0) }
        bottomRow.addView(createIosButton(if (currentLayer == 0) "123" else "ABC", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 15f, kHeight, keyAlpha) {
            triggerFeedback(); currentLayer = if (currentLayer == 0) 1 else 0; renderKeyboard()
        })
        val globeBtn = createIosButton("🌐", 1.15f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 16f, kHeight, keyAlpha) {
            triggerFeedback(); (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        globeBtn.setOnLongClickListener {
            triggerFeedback(); startActivity(Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }); true
        }
        bottomRow.addView(globeBtn)

        val fontIcons = listOf("Aa", "𝐀𝐚", "𝒜𝒶", "𝙰𝚊")
        val fontBtn = createIosButton(fontIcons[currentFontMode], 1.15f, if (currentFontMode == 0) palette.bgAction else palette.accent, palette.bgKeyShadow, palette.bgActionPressed, if (currentFontMode == 0) palette.textPrimary else palette.accentText, 15f, kHeight, keyAlpha) {}
        fontBtn.setOnClickListener { anchor -> triggerFeedback(); showModernFontMenu(anchor, palette) }
        bottomRow.addView(fontBtn)

        bottomRow.addView(createIosButton("espacio", 4.3f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 15f, kHeight, keyAlpha) {
            triggerFeedback(); commitWordBoundary(" ", true)
        })
        bottomRow.addView(createIosButton("intro", 1.85f, palette.accent, palette.bgKeyShadow, palette.accent, palette.accentText, 15f, kHeight, 100) {
            triggerFeedback(); currentWord.clear(); topAutoSuggestion = null; sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        })
        rootContainer.addView(bottomRow)
    }

    private fun renderLettersLayer(palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        for (row in listOf("qwertyuiop", "asdfghjklñ")) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in row) {
                val displayChar = if (isShift) ch.uppercaseChar() else ch
                val btn = createIosButton(transformChar(displayChar), 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct) {}
                letterButtons.add(Pair(btn, ch))
                attachLetterTouch(btn, ch, isDark, palette)
                rowLayout.addView(btn)
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val shiftBtn = createIosButton(if (isShift) "⬆" else "⇧", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, if (isShift) palette.accent else palette.textPrimary, 18f, kHeight, alphaPct) {
            triggerFeedback(); isShift = !isShift; updateShiftLabelsOnly()
        }
        shiftButtonRef = shiftBtn
        row3.addView(shiftBtn)

        for (ch in "zxcvbnm") {
            val displayChar = if (isShift) ch.uppercaseChar() else ch
            val btn = createIosButton(transformChar(displayChar), 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct) {}
            letterButtons.add(Pair(btn, ch))
            attachLetterTouch(btn, ch, isDark, palette)
            row3.addView(btn)
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun attachLetterTouch(btn: Button, baseCh: Char, dark: Boolean, palette: ThemePalette) {
        val handler = Handler(Looper.getMainLooper())
        var altMenuOpened = false
        var startRawX = 0f
        var selectedAltIndex = 0
        var activeAltsStyled: List<String> = emptyList()
        var activeAltsRaw: List<String> = emptyList()
        var altItemViews: List<TextView> = emptyList()

        val lpRunnable = Runnable {
            val currentChar = if (isShift) baseCh.uppercaseChar() else baseCh
            val alternatives = altCharsMap[currentChar]
            if (!alternatives.isNullOrEmpty()) {
                altMenuOpened = true
                selectedAltIndex = 0
                activeAltsRaw = alternatives
                activeAltsStyled = alternatives.map { transformChar(it[0]) }
                keyPopup?.dismiss()
                altItemViews = showAltCharsPopup(btn, activeAltsStyled, activeAltsRaw, palette, dark) { chosenStyled, chosenRaw ->
                    currentInputConnection?.commitText(chosenStyled, 1)
                    if (chosenRaw.length == 1) { currentWord.append(chosenRaw[0]); requestSpellSuggestions() }
                    altCharsPopup?.dismiss()
                    if (isShift) { isShift = false; updateShiftLabelsOnly() }
                }
            }
        }

        btn.setOnTouchListener { v, event ->
            val currentChar = if (isShift) baseCh.uppercaseChar() else baseCh
            val styledChar = transformChar(currentChar)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    altMenuOpened = false
                    startRawX = event.rawX
                    triggerFeedback()
                    showKeyPopup(v, styledChar, dark)
                    if (altCharsMap.containsKey(currentChar)) handler.postDelayed(lpRunnable, 280)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (altMenuOpened && altItemViews.isNotEmpty()) {
                        val deltaX = event.rawX - startRawX
                        val stepPx = dp(34)
                        val newIdx = (deltaX / stepPx).toInt().coerceIn(0, altItemViews.size - 1)
                        if (newIdx != selectedAltIndex) {
                            selectedAltIndex = newIdx
                            altItemViews.forEachIndexed { idx, tv ->
                                val sel = (idx == selectedAltIndex)
                                tv.setTextColor(Color.parseColor(if (sel) palette.accentText else palette.textPrimary))
                                tv.background = GradientDrawable().apply {
                                    setColor(Color.parseColor(if (sel) palette.accent else "transparent"))
                                    cornerRadius = dp(7).toFloat()
                                }
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(lpRunnable)
                    keyPopup?.dismiss()
                    if (altMenuOpened) {
                        // Si deslizó el dedo, inserta la seleccionada al soltar; si no deslizó, deja el popup abierto para tocar
                        if (kotlin.math.abs(event.rawX - startRawX) > dp(12) && activeAltsStyled.isNotEmpty()) {
                            val chosenStyled = activeAltsStyled[selectedAltIndex]
                            val chosenRaw = activeAltsRaw[selectedAltIndex]
                            currentInputConnection?.commitText(chosenStyled, 1)
                            if (chosenRaw.length == 1) { currentWord.append(chosenRaw[0]); requestSpellSuggestions() }
                            altCharsPopup?.dismiss()
                            if (isShift) { isShift = false; updateShiftLabelsOnly() }
                        }
                    } else {
                        currentInputConnection?.commitText(styledChar, 1)
                        currentWord.append(currentChar)
                        requestSpellSuggestions()
                        if (isShift) { isShift = false; updateShiftLabelsOnly() }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(lpRunnable)
                    keyPopup?.dismiss()
                    true
                }
                else -> false
            }
        }
    }

    private fun showAltCharsPopup(
        anchor: View, styledAlts: List<String>, rawAlts: List<String>,
        palette: ThemePalette, dark: Boolean, onChoose: (String, String) -> Unit
    ): List<TextView> {
        altCharsPopup?.dismiss()
        val views = mutableListOf<TextView>()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (dark) "#3A3A3C" else "#FFFFFF"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor(if (dark) "#636366" else "#C7C7CC"))
            }
        }
        styledAlts.forEachIndexed { idx, label ->
            val tv = TextView(this).apply {
                text = label; textSize = 20f; gravity = Gravity.CENTER; setPadding(dp(12), dp(7), dp(12), dp(7))
                setTextColor(Color.parseColor(if (idx == 0) palette.accentText else palette.textPrimary))
                background = GradientDrawable().apply { setColor(Color.parseColor(if (idx == 0) palette.accent else "transparent")); cornerRadius = dp(7).toFloat() }
                setOnClickListener {
                    triggerFeedback()
                    onChoose(label, rawAlts[idx])
                }
            }
            views.add(tv)
            row.addView(tv)
        }
        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val screenW = resources.displayMetrics.widthPixels
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val targetX = (loc[0] + (anchor.width - row.measuredWidth) / 2).coerceIn(dp(6), (screenW - row.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        val targetY = (loc[1] - row.measuredHeight - dp(8)).coerceAtLeast(dp(10))

        altCharsPopup = PopupWindow(row, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(12).toFloat()
            showAtLocation(rootContainer, Gravity.NO_GRAVITY, targetX, targetY)
        }
        return views
    }

    private fun showKeyPopup(anchor: View, label: String, dark: Boolean) {
        try {
            popupText?.background = GradientDrawable().apply { setColor(Color.parseColor(if (dark) "#48484A" else "#FFFFFF")); cornerRadius = dp(8).toFloat(); setStroke(dp(1), Color.parseColor(if (dark) "#636366" else "#C7C7CC")) }
            popupText?.setTextColor(Color.parseColor(if (dark) "#FFFFFF" else "#000000")); popupText?.text = label
            popupText?.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val ox = (anchor.width - (popupText?.measuredWidth ?: dp(46))) / 2
            val oy = -anchor.height - (popupText?.measuredHeight ?: dp(56)) - dp(4)
            if (keyPopup?.isShowing == true) keyPopup?.update(anchor, ox, oy, -1, -1) else keyPopup?.showAsDropDown(anchor, ox, oy)
        } catch (_: Exception) {}
    }

    private fun showModernFontMenu(anchor: View, palette: ThemePalette) {
        fontMenuPopup?.dismiss()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply { setColor(Color.parseColor(palette.bgKey)); cornerRadius = dp(14).toFloat(); setStroke(dp(1), Color.parseColor(palette.accent)) }
        }
        listOf("Aa  Normal (iOS)", "𝐀𝐚  𝐍𝐞𝐠𝐫𝐢𝐭𝐚 𝐒𝐞𝐫𝐢𝐟", "𝒜𝒶  𝒞𝓊𝓇𝓈𝒾𝓋𝒶 𝒮𝒸𝓇𝒾𝓅𝓉", "𝙰𝚊  𝙼𝚘𝚗𝚘𝚎𝚜𝚙𝚊𝚌𝚒𝚘").forEachIndexed { idx, label ->
            val sel = currentFontMode == idx
            card.addView(TextView(this).apply {
                text = label; textSize = 15f; if (sel) setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (sel) palette.accentText else palette.textPrimary)); setPadding(dp(16), dp(10), dp(20), dp(10))
                background = GradientDrawable().apply { setColor(Color.parseColor(if (sel) palette.accent else palette.bgAction)); cornerRadius = dp(10).toFloat() }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(3), 0, dp(3)) }
                setOnClickListener { triggerFeedback(); currentFontMode = idx; fontMenuPopup?.dismiss(); renderKeyboard() }
            })
        }
        card.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        fontMenuPopup = PopupWindow(card, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(10).toFloat(); showAsDropDown(anchor, 0, -anchor.height - card.measuredHeight - dp(8))
        }
    }

    private fun renderNumbersLayer(palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        for (r in listOf(listOf("1","2","3","4","5","6","7","8","9","0"), listOf("-","/",":",";","(",")","$","&","@","\""))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                val btn = createIosButton(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {}
                attachSymbolTouch(btn, sym, palette, isDark); rowLayout.addView(btn)
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createIosButton("#+=", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct) { triggerFeedback(); currentLayer = 2; renderKeyboard() })
        for (sym in listOf(".",",","?","!","'","¿","¡")) {
            val btn = createIosButton(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {}
            attachSymbolTouch(btn, sym, palette, isDark); row3.addView(btn)
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct)); rootContainer.addView(row3)
    }

    private fun renderSymbolsLayer(palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        for (r in listOf(listOf("[","]","{","}","#","%","^","*","+","="), listOf("_","\\","|","~","<",">","€","£","¥","•"))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                val btn = createIosButton(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {}
                attachSymbolTouch(btn, sym, palette, isDark); rowLayout.addView(btn)
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createIosButton("123", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct) { triggerFeedback(); currentLayer = 1; renderKeyboard() })
        for (sym in listOf(".",",","?","!","'","°","√")) {
            val btn = createIosButton(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {}
            attachSymbolTouch(btn, sym, palette, isDark); row3.addView(btn)
        }
        row3.addView(createBackspaceButton(palette, kHeight, alphaPct)); rootContainer.addView(row3)
    }

    private fun attachSymbolTouch(btn: Button, sym: String, palette: ThemePalette, dark: Boolean) {
        val handler = Handler(Looper.getMainLooper())
        var altOpened = false
        val alts = altSymMap[sym]
        val lpRunnable = Runnable {
            if (!alts.isNullOrEmpty()) {
                altOpened = true; keyPopup?.dismiss()
                showAltCharsPopup(btn, alts, alts, palette, dark) { chosen, _ ->
                    commitWordBoundary(chosen, false)
                    altCharsPopup?.dismiss()
                }
            }
        }
        btn.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { altOpened = false; triggerFeedback(); showKeyPopup(v, sym, dark); if (!alts.isNullOrEmpty()) handler.postDelayed(lpRunnable, 280); true }
                MotionEvent.ACTION_UP -> { handler.removeCallbacks(lpRunnable); keyPopup?.dismiss(); if (!altOpened) commitWordBoundary(sym, false); true }
                MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(lpRunnable); keyPopup?.dismiss(); true }
                else -> false
            }
        }
    }

    private fun requestSpellSuggestions() {
        if (!prefAutoCorrect || currentFontMode != 0 || currentWord.length < 2) { topAutoSuggestion = null; return }
        spellSession?.getSentenceSuggestions(arrayOf(TextInfo(currentWord.toString())), 1)
    }

    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
        val first = results?.firstOrNull()
        if (first != null && first.suggestionsCount > 0 && first.getSuggestionsInfoAt(0).suggestionsCount > 0) {
            val w = first.getSuggestionsInfoAt(0).getSuggestionAt(0)
            if (!w.isNullOrBlank()) topAutoSuggestion = w
        }
    }

    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {}

    private fun commitWordBoundary(symbol: String, isSpace: Boolean) {
        if (isSpace && prefAutoCorrect && currentFontMode == 0 && currentWord.length >= 2 && !topAutoSuggestion.isNullOrBlank()) {
            currentInputConnection?.deleteSurroundingText(currentWord.length, 0); currentInputConnection?.commitText("$topAutoSuggestion ", 1)
        } else currentInputConnection?.commitText(symbol, 1)
        currentWord.clear(); topAutoSuggestion = null
    }

    private fun createBackspaceButton(palette: ThemePalette, kHeight: Int, alphaPct: Int): Button {
        val btn = createIosButton("⌫", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 18f, kHeight, alphaPct) {}
        val handler = Handler(Looper.getMainLooper())
        val deleteRunnable = object : Runnable { override fun run() { performDelete(); handler.postDelayed(this, 60) } }
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { triggerFeedback(); performDelete(); handler.postDelayed(deleteRunnable, 350); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(deleteRunnable); true }
                else -> false
            }
        }
        return btn
    }

    private fun performDelete() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(4, 0)
        var deleteLen = 1
        if (!before.isNullOrEmpty()) {
            var idx = before.length - 1
            var count = 0
            if (Character.getType(before[idx]) == Character.NON_SPACING_MARK.toInt() && idx > 0) {
                count++
                idx--
            }
            if (idx >= 1 && Character.isLowSurrogate(before[idx]) && Character.isHighSurrogate(before[idx - 1])) {
                count += 2
            } else {
                count += 1
            }
            deleteLen = count
        }
        ic.deleteSurroundingText(deleteLen, 0)
        if (currentWord.isNotEmpty()) { currentWord.deleteCharAt(currentWord.length - 1); requestSpellSuggestions() }
    }

    private fun createIosButton(
        label: String, weight: Float, bgHex: String, shadowHex: String, pressedHex: String, textColorHex: String,
        textSizeSp: Float = 18f, heightDp: Int = 45, alphaPct: Int = 100, onClick: () -> Unit
    ): Button {
        val radius = getKeyCornerRadiusPx()
        val shadowLayer = GradientDrawable().apply { setColor(applyAlphaToHex(shadowHex, alphaPct)); cornerRadius = radius }
        val topNormal = GradientDrawable().apply { setColor(applyAlphaToHex(bgHex, alphaPct)); cornerRadius = radius }
        val normalLayered = LayerDrawable(arrayOf(shadowLayer, topNormal)).apply { setLayerInset(1, 0, 0, 0, dp(1)) }
        val topPressed = GradientDrawable().apply { setColor(applyAlphaToHex(pressedHex, alphaPct)); cornerRadius = radius }
        val pressedLayered = LayerDrawable(arrayOf(shadowLayer, topPressed)).apply { setLayerInset(1, 0, dp(1), 0, 0) }
        val states = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), pressedLayered); addState(intArrayOf(), normalLayered) }
        return Button(this).apply {
            text = label; isAllCaps = false; textSize = textSizeSp; setTextColor(Color.parseColor(textColorHex))
            background = states; gravity = Gravity.CENTER; setPadding(0, 0, 0, 0)
            minimumWidth = 0; minWidth = 0; minimumHeight = dp(heightDp); minHeight = dp(heightDp)
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun triggerFeedback() {
        if (prefSoundEnabled && clickSoundId != 0 && prefSoundVol > 0f) {
            soundPool.play(clickSoundId, prefSoundVol, prefSoundVol, 1, 0, 1f)
        }
        if (prefVibrateEnabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    cachedVibrator?.vibrate(VibrationEffect.createOneShot(prefVibrateMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION") cachedVibrator?.vibrate(prefVibrateMs)
                }
            } catch (_: Exception) {}
        }
    }

    private fun transformChar(c: Char): String = when (currentFontMode) {
        1 -> boldMap[c] ?: c.toString()
        2 -> scriptMap[c] ?: c.toString()
        3 -> monoMap[c] ?: c.toString()
        else -> c.toString()
    }

    override fun onDestroy() {
        keyPopup?.dismiss(); altCharsPopup?.dismiss(); fontMenuPopup?.dismiss(); spellSession?.close(); soundPool.release(); super.onDestroy()
    }
}
