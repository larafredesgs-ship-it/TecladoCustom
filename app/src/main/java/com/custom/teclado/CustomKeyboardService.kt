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
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.io.File

class CustomKeyboardService : InputMethodService() {
    private lateinit var soundPool: SoundPool
    private var clickSoundId: Int = 0
    private var spaceSoundId: Int = 0
    private var deleteSoundId: Int = 0
    private var loadedCustomAudioTime: Long = -1L

    private var currentFontMode = 0
    private var currentLayer = 0
    private var isShift = false

    private lateinit var rootContainer: LinearLayout
    private val letterKeys = mutableListOf<KeyHolder>()
    private var shiftBtn: Button? = null

    private var prefSoundEnabled = true
    private var prefSoundVol = 0.85f
    private var cachedRadiusPx = 15f
    private var activePalette: ThemePalette? = null

    data class KeyHolder(val btn: Button, val baseChar: Char, val subHint: String)

    data class ThemePalette(
        val bgRoot: String, val bgKey: String, val bgKeyShadow: String, val bgKeyPressed: String,
        val bgAction: String, val bgActionPressed: String,
        val textPrimary: String, val textHint: String, val accent: String, val accentText: String
    )

    private val subHintsMap = mapOf(
        'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
        'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
        'a' to "-", 's' to "/", 'd' to ":", 'f' to ";", 'g' to "(",
        'h' to ")", 'j' to "$", 'k' to "&", 'l' to "@",
        'z' to ".", 'x' to ",", 'c' to "?", 'v' to "!", 'b' to "'",
        'n' to "ñ", 'm' to "\""
    )

    private val longPressMap = mapOf(
        'q' to listOf("1"), 'w' to listOf("2"), 'e' to listOf("3", "é", "è", "ë", "ê"),
        'r' to listOf("4"), 't' to listOf("5"), 'y' to listOf("6"),
        'u' to listOf("7", "ú", "ù", "ü", "û"), 'i' to listOf("8", "í", "ì", "ï", "î"),
        'o' to listOf("9", "ó", "ò", "ö", "ô"), 'p' to listOf("0"),
        'a' to listOf("-", "á", "à", "ä", "â"), 's' to listOf("/", "ß"),
        'd' to listOf(":"), 'f' to listOf(";"), 'g' to listOf("("),
        'h' to listOf(")"), 'j' to listOf("$", "€", "£"), 'k' to listOf("&"), 'l' to listOf("@"),
        'z' to listOf("."), 'x' to listOf(","), 'c' to listOf("?", "¿", "ç"),
        'v' to listOf("!", "¡"), 'b' to listOf("'"), 'n' to listOf("ñ", "Ñ"), 'm' to listOf("\"")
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

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(10).setAudioAttributes(attrs).build()
        refreshCache()
        reloadSounds()
    }

    private fun refreshCache() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        prefSoundEnabled = prefs.getBoolean("sound_enabled", true)
        prefSoundVol = prefs.getInt("sound_volume", 85) / 100f
        val dpVal = when (prefs.getInt("key_shape", 0)) { 1 -> 1; 2 -> 16; 3 -> 50; else -> 5 }
        cachedRadiusPx = dp(dpVal).toFloat()
    }

    private fun reloadSounds() {
        val customAudio = File(filesDir, "custom_click.audio")
        if (customAudio.exists()) {
            if (loadedCustomAudioTime != customAudio.lastModified()) {
                clickSoundId = soundPool.load(customAudio.absolutePath, 1)
                spaceSoundId = clickSoundId
                deleteSoundId = clickSoundId
                loadedCustomAudioTime = customAudio.lastModified()
            }
        } else if (loadedCustomAudioTime != 0L) {
            clickSoundId = soundPool.load(this, R.raw.key_click, 1)
            spaceSoundId = try { soundPool.load(this, R.raw.key_space, 1) } catch (_: Exception) { clickSoundId }
            deleteSoundId = try { soundPool.load(this, R.raw.key_delete, 1) } catch (_: Exception) { clickSoundId }
            loadedCustomAudioTime = 0L
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshCache()
        reloadSounds()
        if (::rootContainer.isInitialized) renderKeyboard()
    }

    override fun onCreateInputView(): View {
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(8), dp(3), dp(10))
        }
        renderKeyboard()
        return rootContainer
    }

    private fun getActivePalette(): Triple<ThemePalette, Boolean, Int> {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val mode = prefs.getInt("theme_mode", 0)
        val alphaPct = prefs.getInt("key_alpha", 85)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val iosLight = ThemePalette("#D1D5DB", "#FFFFFF", "#898A8D", "#E5E5EA", "#ACB3BF", "#8E95A2", "#000000", "#8E8E93", "#007AFF", "#FFFFFF")
        val iosDark = ThemePalette("#1C1C1E", "#48484A", "#121214", "#636366", "#2C2C2E", "#3A3A3C", "#FFFFFF", "#98989D", "#0A84FF", "#FFFFFF")
        return when (mode) {
            1 -> Triple(iosLight, false, 100)
            2 -> Triple(iosDark, true, 100)
            3 -> Triple(ThemePalette("#0D2137", "#19385A", "#081422", "#275180", "#122B47", "#1E426B", "#E3F2FD", "#90CAF9", "#42A5F5", "#0D2137"), true, 100)
            4 -> Triple(ThemePalette("#F9D5E5", "#FFFFFF", "#D49EB5", "#FCE4EC", "#F48FB1", "#F06292", "#4A148C", "#AD1457", "#D81B60", "#FFFFFF"), false, 100)
            5 -> Triple(ThemePalette("#1A1025", "#2D1E3E", "#0F0816", "#442E5C", "#221630", "#36234B", "#F3E5F5", "#CE93D8", "#BA68C8", "#1A1025"), true, 100)
            6 -> Triple(iosDark, true, alphaPct)
            else -> Triple(if (systemDark) iosDark else iosLight, systemDark, 100)
        }
    }

    private fun applyAlpha(hex: String, alphaPct: Int): Int {
        val c = Color.parseColor(hex)
        if (alphaPct >= 100) return c
        return Color.argb((255 * (alphaPct / 100f)).toInt().coerceIn(45, 255), Color.red(c), Color.green(c), Color.blue(c))
    }

    private fun getKeyHeightDp(): Int = when (getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE).getInt("key_height", 1)) {
        0 -> 42; 2 -> 54; else -> 47
    }

    private fun buildDualLabel(mainText: String, hint: String, hintColorHex: String): CharSequence {
        if (hint.isEmpty()) return mainText
        val full = "$hint\n$mainText"
        val span = SpannableString(full)
        span.setSpan(RelativeSizeSpan(0.46f), 0, hint.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(ForegroundColorSpan(Color.parseColor(hintColorHex)), 0, hint.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    private fun updateShiftFast() {
        val p = activePalette ?: return
        for (i in 0 until letterKeys.size) {
            val item = letterKeys[i]
            val ch = if (isShift) item.baseChar.uppercaseChar() else item.baseChar
            item.btn.text = buildDualLabel(transformChar(ch), item.subHint, p.textHint)
        }
        shiftBtn?.text = if (isShift) "⬆" else "⇧"
        shiftBtn?.setTextColor(Color.parseColor(if (isShift) p.accent else p.textPrimary))
    }

    private fun renderKeyboard() {
        rootContainer.removeAllViews()
        letterKeys.clear()
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val (palette, _, keyAlpha) = getActivePalette()
        activePalette = palette

        val bgFile = File(filesDir, "custom_bg.jpg")
        if (prefs.getInt("theme_mode", 0) == 6 && bgFile.exists()) {
            val bmp = BitmapFactory.decodeFile(bgFile.absolutePath)
            if (bmp != null) rootContainer.background = BitmapDrawable(resources, bmp)
            else rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        } else {
            rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        }

        val kHeight = getKeyHeightDp()
        when (currentLayer) {
            0 -> renderLetters(palette, kHeight, keyAlpha)
            1 -> renderNumbers(palette, kHeight, keyAlpha)
            2 -> renderSymbols(palette, kHeight, keyAlpha)
        }

        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, 0) }
        bottomRow.addView(createIosKey(if (currentLayer == 0) "123" else "ABC", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 15f, kHeight, keyAlpha) {
            playSound(1); currentLayer = if (currentLayer == 0) 1 else 0; renderKeyboard()
        })

        val globe = createIosKey("🌐", 1.15f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 16f, kHeight, keyAlpha) {
            playSound(1)
            try { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } catch (_: Exception) {}
        }
        globe.setOnLongClickListener {
            playSound(1)
            try { startActivity(Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) } catch (_: Exception) {}
            true
        }
        bottomRow.addView(globe)

        val fontLabels = listOf("Aa", "𝐀𝐚", "𝒜𝒶", "𝙰𝚊")
        bottomRow.addView(createIosKey(fontLabels[currentFontMode], 1.15f, if (currentFontMode == 0) palette.bgAction else palette.accent, palette.bgKeyShadow, palette.bgActionPressed, if (currentFontMode == 0) palette.textPrimary else palette.accentText, 15f, kHeight, keyAlpha) {
            playSound(1)
            currentFontMode = (currentFontMode + 1) % 4
            renderKeyboard()
        })

        bottomRow.addView(createIosKey("espacio", 4.3f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 15f, kHeight, keyAlpha) {
            playSound(1)
            currentInputConnection?.commitText(" ", 1)
        })

        bottomRow.addView(createIosKey("intro", 1.85f, palette.accent, palette.bgKeyShadow, palette.accent, palette.accentText, 15f, kHeight, 100) {
            playSound(1)
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        })
        rootContainer.addView(bottomRow)
    }

    private fun renderLetters(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val rows = listOf("qwertyuiop", "asdfghjkl")
        for (rIdx in rows.indices) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx == 1) setPadding(dp(14), 0, dp(14), 0)
            }
            for (ch in rows[rIdx]) {
                addLetterButton(rowLayout, ch, palette, kHeight, alphaPct)
            }
            rootContainer.addView(rowLayout)
        }

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sBtn = createIosKey(if (isShift) "⬆" else "⇧", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, if (isShift) palette.accent else palette.textPrimary, 18f, kHeight, alphaPct) {
            playSound(1); isShift = !isShift; updateShiftFast()
        }
        shiftBtn = sBtn
        row3.addView(sBtn)

        for (ch in "zxcvbnm") {
            addLetterButton(row3, ch, palette, kHeight, alphaPct)
        }
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun addLetterButton(parent: LinearLayout, baseCh: Char, palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val hint = subHintsMap[baseCh] ?: ""
        val displayCh = if (isShift) baseCh.uppercaseChar() else baseCh
        val btn = createIosKey(buildDualLabel(transformChar(displayCh), hint, palette.textHint), 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 19f, kHeight, alphaPct) {
            playSound(0)
            val actualCh = if (isShift) baseCh.uppercaseChar() else baseCh
            currentInputConnection?.commitText(transformChar(actualCh), 1)
            if (isShift) { isShift = false; updateShiftFast() }
        }
        btn.setOnLongClickListener {
            playSound(0)
            val options = longPressMap[baseCh]
            if (!options.isNullOrEmpty()) {
                if (options.size == 1) {
                    currentInputConnection?.commitText(options[0], 1)
                } else {
                    showSafeAlternativesDialog(options)
                }
            }
            if (isShift) { isShift = false; updateShiftFast() }
            true
        }
        letterKeys.add(KeyHolder(btn, baseCh, hint))
        parent.addView(btn)
    }

    private fun showSafeAlternativesDialog(options: List<String>) {
        try {
            val styledOptions = options.map { str ->
                if (str.length == 1 && str[0].isLetter()) transformChar(if (isShift) str[0].uppercaseChar() else str[0]) else str
            }.toTypedArray()

            val builder = android.app.AlertDialog.Builder(this)
                .setItems(styledOptions) { dialog, which ->
                    playSound(0)
                    currentInputConnection?.commitText(styledOptions[which], 1)
                    dialog.dismiss()
                }
            val dialog = builder.create()
            dialog.window?.let { win ->
                val lp = win.attributes
                lp.token = rootContainer.windowToken
                lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
                win.attributes = lp
                win.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            }
            dialog.show()
        } catch (_: Exception) {
            // Respaldo infalible si el fabricante bloquea diálogos sobre IME
            currentInputConnection?.commitText(options.first(), 1)
        }
    }

    private fun renderNumbers(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        for (r in listOf(listOf("1","2","3","4","5","6","7","8","9","0"), listOf("-","/",":",";","(",")","$","&","@","\""))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createIosKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {
                    playSound(0); currentInputConnection?.commitText(sym, 1)
                })
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createIosKey("#+=", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct) {
            playSound(1); currentLayer = 2; renderKeyboard()
        })
        for (sym in listOf(".",",","?","!","'","¿","¡")) {
            row3.addView(createIosKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {
                playSound(0); currentInputConnection?.commitText(sym, 1)
            })
        }
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun renderSymbols(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        for (r in listOf(listOf("[","]","{","}","#","%","^","*","+","="), listOf("_","\\","|","~","<",">","€","£","¥","•"))) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (sym in r) {
                rowLayout.addView(createIosKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {
                    playSound(0); currentInputConnection?.commitText(sym, 1)
                })
            }
            rootContainer.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createIosKey("123", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct) {
            playSound(1); currentLayer = 1; renderKeyboard()
        })
        for (sym in listOf(".",",","?","!","'","°","√")) {
            row3.addView(createIosKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct) {
                playSound(0); currentInputConnection?.commitText(sym, 1)
            })
        }
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        rootContainer.addView(row3)
    }

    private fun createBackspaceKey(palette: ThemePalette, kHeight: Int, alphaPct: Int): Button {
        val btn = createIosKey("⌫", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 18f, kHeight, alphaPct) {}
        val handler = Handler(Looper.getMainLooper())
        val deleteLoop = object : Runnable {
            override fun run() { performDelete(); handler.postDelayed(this, 55) }
        }
        btn.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; playSound(2); performDelete(); handler.postDelayed(deleteLoop, 320); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; handler.removeCallbacks(deleteLoop); true }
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
            if (Character.getType(before[idx]) == Character.NON_SPACING_MARK.toInt() && idx > 0) { count++; idx-- }
            if (idx >= 1 && Character.isLowSurrogate(before[idx]) && Character.isHighSurrogate(before[idx - 1])) count += 2
            else count += 1
            deleteLen = count
        }
        ic.deleteSurroundingText(deleteLen, 0)
    }

    private fun createIosKey(
        label: CharSequence, weight: Float, bgHex: String, shadowHex: String, pressedHex: String, textColorHex: String,
        textSizeSp: Float, heightDp: Int, alphaPct: Int, onClick: () -> Unit
    ): Button {
        val shadow = GradientDrawable().apply { setColor(applyAlpha(shadowHex, alphaPct)); cornerRadius = cachedRadiusPx }
        val topNorm = GradientDrawable().apply { setColor(applyAlpha(bgHex, alphaPct)); cornerRadius = cachedRadiusPx }
        val normLayer = LayerDrawable(arrayOf(shadow, topNorm)).apply { setLayerInset(1, 0, 0, 0, dp(1)) }
        val topPress = GradientDrawable().apply { setColor(applyAlpha(pressedHex, alphaPct)); cornerRadius = cachedRadiusPx }
        val pressLayer = LayerDrawable(arrayOf(shadow, topPress)).apply { setLayerInset(1, 0, dp(1), 0, 0) }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressLayer)
            addState(intArrayOf(), normLayer)
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = textSizeSp
            setLineSpacing(0f, 0.85f)
            setTextColor(Color.parseColor(textColorHex))
            background = states
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(2))
            minimumWidth = 0; minWidth = 0; minimumHeight = dp(heightDp); minHeight = dp(heightDp)
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun playSound(type: Int) {
        if (!prefSoundEnabled || prefSoundVol <= 0f) return
        val sid = when (type) {
            1 -> if (spaceSoundId != 0) spaceSoundId else clickSoundId
            2 -> if (deleteSoundId != 0) deleteSoundId else clickSoundId
            else -> clickSoundId
        }
        if (sid != 0) soundPool.play(sid, prefSoundVol, prefSoundVol, 1, 0, 1f)
    }

    private fun transformChar(c: Char): String = when (currentFontMode) {
        1 -> boldMap[c] ?: c.toString()
        2 -> scriptMap[c] ?: c.toString()
        3 -> monoMap[c] ?: c.toString()
        else -> c.toString()
    }

    override fun onDestroy() {
        soundPool.release()
        super.onDestroy()
    }
}
