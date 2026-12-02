package com.custom.teclado

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.util.TypedValue
import android.view.*
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.annotation.RequiresApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.proofreading.Proofreading
import com.google.mlkit.genai.proofreading.ProofreadingRequest
import com.google.mlkit.genai.proofreading.Proofreader
import com.google.mlkit.genai.proofreading.ProofreaderOptions
import com.google.mlkit.genai.rewriting.Rewriting
import com.google.mlkit.genai.rewriting.RewritingRequest
import com.google.mlkit.genai.rewriting.Rewriter
import com.google.mlkit.genai.rewriting.RewriterOptions
import java.io.File
import java.util.Locale
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import kotlin.math.abs

class CustomKeyboardService : InputMethodService(), SpellCheckerSession.SpellCheckerSessionListener {

    private lateinit var soundPool: SoundPool
    private var clickSoundId = 0
    private var spaceSoundId = 0
    private var deleteSoundId = 0
    private var loadedCustomAudioTime = -1L

    private var currentFontMode = 0
    private var currentLayer = 0 // 0=ABC, 1=?123, 2==\<, 3=Emojis, 4=Clipboard
    private var isShift = false
    private var isCapsLock = false
    private var lastShiftTapMs = 0L
    private var lastSpaceTapMs = 0L
    private var currentEmojiCat = 0

    private lateinit var frameWrapper: FrameLayout
    private lateinit var rootContainer: LinearLayout
    private lateinit var stripRow: LinearLayout
    private lateinit var predictionRow: LinearLayout
    private lateinit var canvasView: KeyboardCanvasView
    private lateinit var panelContainer: FrameLayout
    private lateinit var overlayLayer: FrameLayout

    private val mainHandler = Handler(Looper.getMainLooper())
    private val aiExecutor = Executor { command -> mainHandler.post(command) }
    private val audioThread = HandlerThread("KeyAudioThread", android.os.Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val audioHandler by lazy { Handler(audioThread.looper) }
    @Volatile private var lastSoundTimeMs = 0L
    private var aiRequestId = 0L
    private var aiBusy = false
    private var aiFuture: ListenableFuture<*>? = null
    private var aiClientCleanup: (() -> Unit)? = null
    private var aiSelectedAction: AiAction? = null
    private var aiMenuOpen = false
    private var aiAwaitingDownloadConfirmation = false
    private var aiOriginalText: String? = null
    private var aiSuggestion: String? = null
    private var aiSuggestionTitle: String? = null
    private var aiStatusText: String? = null

    private var prefSoundEnabled = true
    private var prefSoundVol = 0.85f
    private var prefVibrateEnabled = true
    private var prefVibrateMs = 18
    private var prefPredictiveEnabled = true
    private var prefNumberRowEnabled = true
    private var prefKeyPopup = true
    private var prefKeyEffect = 1
    private var cachedRadiusPx = 15f
    private var cachedThemeMode = 0
    private var cachedKeyAlpha = 85
    private var cachedNeonBorder = false
    private var cachedCustomBg = "#121212"
    private var cachedCustomKey = "#262626"
    private var cachedCustomAccent = "#00E5FF"
    private var cachedHeightMode = 1
    private var cachedKeyShapeMode = 0
    private var activePalette: ThemePalette? = null
    private var cachedBgDrawable: BitmapDrawable? = null
    private var cachedBgTime = -1L
    private var lastNavColor = 0
    private val keyboardPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "predictive_enabled") {
            prefPredictiveEnabled = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
                .getBoolean("predictive_enabled", true)
            updatePredictionBar()
        } else {
            refreshCache()
            reloadSounds()
            if (::rootContainer.isInitialized) renderKeyboard()
        }
    }

    private val clipHistory = ArrayList<String>(25)
    private val pinnedClips = LinkedHashSet<String>()
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null

    data class ThemePalette(
        val bgRoot: String, val bgKey: String, val bgKeyShadow: String,
        val bgKeyPressed: String, val bgAction: String, val bgActionPressed: String,
        val textPrimary: String, val accent: String, val accentText: String
    )

    data class CanvasKey(
        val id: String,
        var label: String,
        var row: Int,
        val weight: Float,
        val isAction: Boolean,
        val isAccentWhenActive: Boolean = false,
        val baseChar: Char = '\u0000',
        val soundType: Int = 0,
        val rect: RectF = RectF(),
        var pressed: Boolean = false
    )

    private val longPressMap = mapOf(
        'q' to listOf("1"), 'w' to listOf("2"), 'e' to listOf("3", "é", "è", "ë", "ê"),
        'r' to listOf("4"), 't' to listOf("5"), 'y' to listOf("6", "ý"),
        'u' to listOf("7", "ú", "ù", "ü", "û"), 'i' to listOf("8", "í", "ì", "ï", "î"),
        'o' to listOf("9", "ó", "ò", "ö", "ô", "õ", "ø"), 'p' to listOf("0"),
        'a' to listOf("@", "á", "à", "ä", "â", "ã", "å", "æ"), 's' to listOf("#", "ß", "ś", "š"),
        'd' to listOf("$", "ð"), 'f' to listOf("_"), 'g' to listOf("&"), 'h' to listOf("-"),
        'j' to listOf("+"), 'k' to listOf("("), 'l' to listOf(")"), 'ñ' to listOf("/"),
        'z' to listOf("*"), 'x' to listOf("\""), 'c' to listOf("'", "ç", "ć", "č"),
        'v' to listOf(":"), 'b' to listOf(";"), 'n' to listOf("!", "¡", "ń"), 'm' to listOf("?", "¿"),
        '.' to listOf(",", "?", "!", "¿", "¡", "@", "-", "_", "/")
    )

    private fun styledAlphabet(lowerStart: Int, upperStart: Int): Map<Char, String> {
        val m = HashMap<Char, String>(64)
        for (i in 0 until 26) {
            m[('a'.code + i).toChar()] = String(Character.toChars(lowerStart + i))
            m[('A'.code + i).toChar()] = String(Character.toChars(upperStart + i))
        }
        return m
    }

    private fun styledDigits(zeroStart: Int): Map<Char, String> =
        (0..9).associate { ('0'.code + it).toChar() to String(Character.toChars(zeroStart + it)) }

    private val boldMap by lazy { styledAlphabet(0x1D41A, 0x1D400) + styledDigits(0x1D7CE) + mapOf('ñ' to String(Character.toChars(0x1D427)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D40D)) + "\u0303") }
    private val scriptMap by lazy { styledAlphabet(0x1D4B6, 0x1D49C) + mapOf('e' to "\u212F", 'g' to "\u210A", 'o' to "\u2134", 'B' to "\u212C", 'E' to "\u2130", 'F' to "\u2131", 'H' to "\u210B", 'I' to "\u2110", 'L' to "\u2112", 'M' to "\u2133", 'R' to "\u211B", 'ñ' to String(Character.toChars(0x1D4C3)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D4A9)) + "\u0303") }
    private val monoMap by lazy { styledAlphabet(0x1D68A, 0x1D670) + styledDigits(0x1D7F6) + mapOf('ñ' to String(Character.toChars(0x1D697)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D67D)) + "\u0303") }
    private val doubleMap by lazy { styledAlphabet(0x1D552, 0x1D538) + styledDigits(0x1D7D8) + mapOf('C' to "\u2102", 'H' to "\u210D", 'N' to "\u2115", 'P' to "\u2119", 'Q' to "\u211A", 'R' to "\u211D", 'Z' to "\u2124", 'ñ' to String(Character.toChars(0x1D55F)) + "\u0303", 'Ñ' to "\u2115\u0303") }
    private val frakturMap by lazy { styledAlphabet(0x1D586, 0x1D56C) + mapOf('ñ' to String(Character.toChars(0x1D593)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D579)) + "\u0303") }
    private val sansBoldMap by lazy { styledAlphabet(0x1D5EE, 0x1D5D4) + styledDigits(0x1D7EC) + mapOf('ñ' to String(Character.toChars(0x1D5FB)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D5E1)) + "\u0303") }
    private val sansItalicMap by lazy { styledAlphabet(0x1D622, 0x1D608) + mapOf('ñ' to String(Character.toChars(0x1D62F)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D615)) + "\u0303") }
    private val circledMap by lazy { styledAlphabet(0x24D0, 0x24B6) + mapOf('0' to "\u24EA", 'ñ' to "\u24DD\u0303", 'Ñ' to "\u24C3\u0303") + (1..9).associate { ('0'.code + it).toChar() to String(Character.toChars(0x2460 + it - 1)) } }

    private val fontLabels = listOf(
        "Aa",
        String(Character.toChars(0x1D400)) + String(Character.toChars(0x1D41A)),
        String(Character.toChars(0x1D49C)) + String(Character.toChars(0x1D4B6)),
        String(Character.toChars(0x1D670)) + String(Character.toChars(0x1D68A)),
        String(Character.toChars(0x1D538)) + String(Character.toChars(0x1D552)),
        String(Character.toChars(0x1D56C)) + String(Character.toChars(0x1D586)),
        String(Character.toChars(0x1D5D4)) + String(Character.toChars(0x1D5EE)),
        String(Character.toChars(0x1D608)) + String(Character.toChars(0x1D622)),
        "\u24B6\u24D0"
    )

    private val emojiCategories = listOf(
        "😀" to listOf("😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","😉","😊","😇","🥰","😍","🤩","😘","😗","😚","😙","🥲","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🤫","🤔","🤐","🤨","😐","😑","😶","😏","😒","🙄","😬","🤥","😌","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴","😵","🤯","🤠","🥳","🥸","😎","🤓","🧐","😕","😟","🙁","😮","😯","😲","😳","🥺","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓","😩","😫","🥱","😤","😡","😠","🤬","😈","👿","💀","💩","🤡","👻","👽","🤖"),
        "👋" to listOf("👋","🤚","🖐️","✋","🖖","👌","🤌","🤏","✌️","🤞","🤟","🤘","🤙","👈","👉","👆","🖕","👇","☝️","👍","👎","✊","👊","🤛","🤜","👏","🙌","👐","🤲","🤝","🙏","✍️","💅","🤳","💪","🦾","🦵","🦶","👂","🦻","👃","🧠","🫀","🫁","🦷","🦴","👀","👁️","👅","👄"),
        "❤️" to listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞","💓","💗","💖","💘","💝","💟","☮️","✝️","☪️","🕉️","☸️","✡️","🔯","🕎","☯️","☦️","🛐","⛎","♈","♉","♊","♋","♌","♍","♎","♏","♐","♑","♒","♓","🆔","⚛️","🉑","☢️","☣️","📴","📳","🈶","🈚","🈸","🈺","🈷️","✴️","🆚","💮","🉐","㊙️","㊗️","🈴","🈵","🈹","🈲","🅰️","🅱️","🆎","🆑","🅾️","🆘","❌","⭕","🛑","⛔","📛","🚫","💯","💢","♨️","🚷","🚯","🚳","🚱","🔞","📵","🚭"),
        "🐶" to listOf("🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄️","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🙈","🙉","🙊","🐒","🐔","🐧","🐦","🐤","🐣","🐥","🦆","🦅","🦉","🦇","🐺","🐗","🐴","🦄","🐝","🪱","🐛","🦋","🐌","🐞","🐜","🪰","🪲","🪳","🦟","🦗","🕷️","🕸️","🦂","🐢","🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡","🐠","🐟","🐬","🐳","🐋","🦈","🐊","🐅","🐆","🦓","🦍","🦧","🦣","🐘","🦛","🦏","🐪","🐫","🦒","🦘","🦬","🐃","🐂","🐄","🐎","🐖","🐏","🐑","🦙","🐐","🦌","🐕","🐩","🦮","🐕‍🦺","🐈","🐈‍⬛","🪶","🐓","🦃","🦤","🦚","🦜","🦢","🦩","🕊️","🐇","🦝","🦨","🦡","🦫","🦦","🦥","🐁","🐀","🐿️","🦔"),
        "🍔" to listOf("🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥","🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶️","🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠","🥐","🥯","🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🦴","🌭","🍔","🍟","🍕","🫓","🥪","🥙","🧆","🌮","🌯","🫔","🥗","🥘","🫕","🥫","🍝","🍜","🍲","🍛","🍣","🍱","🥟","🦪","🍤","🍙","🍚","🍘","🍥","🥠","🥮","🍢","🍡","🍧","🍨","🍦","🥧","🧁","🍰","🎂","🍮","🍭","🍬","🍫","🍿","🍩","🍪","🌰","🥜","🍯","🥛","🍼","🫖","☕","🍵","🧃","🥤","🧋","🍶","🍺","🍻","🥂","🍷","🥃","🍸","🍹","🧉","🍾","🧊"),
        "⚽" to listOf("⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🥍","🏏","🪃","🥅","⛳","🪁","🏹","🎣","🤿","🥊","🥋","🎽","🛹","🛼","🛷","⛸️","🥌","🎿","⛷️","🏂","🪂","🏋️","🤼","🤸","⛹️","🤺","🤾","🏌️","🏇","🧘","🏄","🏊","🤽","🚣","🧗","🚵","🚴","🏆","🥇","🥈","🥉","🏅","🎖️","🏵️","🎗️","🎫","🎟️","🎪","🤹","🎭","🩰","🎨","🎬","🎤","🎧","🎼","🎹","🥁","🪘","🎷","🎺","🪗","🎸","🪕","🎻","🎲","♟️","🎯","🎳","🎮","🎰","🧩")
    )

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        setupClipboardListener()
        refreshCache()
        reloadSounds()
        getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(keyboardPrefsListener)
    }

    private fun setupClipboardListener() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            if (!txt.isNullOrEmpty()) {
                clipHistory.remove(txt)
                clipHistory.add(0, txt)
                if (clipHistory.size > 25) clipHistory.removeAt(clipHistory.size - 1)
            }
        }
        clipListener = listener
        try { cm.addPrimaryClipChangedListener(listener) } catch (_: Exception) {}
    }

    private fun refreshCache() {
        val learnPrefs = getSharedPreferences("keyboard_learning", Context.MODE_PRIVATE)
        if (learnedWordsCount.isEmpty()) {
            learnPrefs.getStringSet("learned_words", emptySet())?.forEach { learnedWordsCount[it] = 2 }
        }
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        prefSoundEnabled = prefs.getBoolean("sound_enabled", true)
        prefSoundVol = prefs.getInt("sound_volume", 85) / 100f
        prefVibrateEnabled = prefs.getBoolean("vibrate_enabled", true)
        prefVibrateMs = prefs.getInt("vibrate_duration", 18)
        prefPredictiveEnabled = prefs.getBoolean("predictive_enabled", true)
        prefNumberRowEnabled = prefs.getBoolean("number_row_enabled", true)
        prefKeyPopup = true
        prefKeyEffect = 0
        cachedThemeMode = prefs.getInt("theme_mode", 0)
        cachedKeyAlpha = prefs.getInt("key_alpha", 85)
        cachedNeonBorder = prefs.getBoolean("neon_border", false)
        cachedCustomBg = prefs.getString("custom_bg_hex", "#121212") ?: "#121212"
        cachedCustomKey = prefs.getString("custom_key_hex", "#262626") ?: "#262626"
        cachedCustomAccent = prefs.getString("custom_accent_hex", "#00E5FF") ?: "#00E5FF"
        cachedHeightMode = prefs.getInt("key_height", 1)
        cachedKeyShapeMode = prefs.getInt("key_shape", 0).coerceIn(0, 4)
        val dpVal = when (cachedKeyShapeMode) { 1 -> 1; 2 -> 16; 3 -> 50; else -> 5 }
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

    override fun onWindowShown() {
        super.onWindowShown()
        refreshCache()
        reloadSounds()
        updateKeyboardWindowEffect()
        if (::canvasView.isInitialized) {
            renderKeyboard()
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshCache()
        reloadSounds()
        val inputClass = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        currentLayer = if (
            inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE ||
            inputClass == InputType.TYPE_CLASS_DATETIME
        ) 5 else if (currentLayer == 5) 0 else currentLayer
        if (::rootContainer.isInitialized) {
            clearOverlay()
            renderKeyboard()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        cancelAiOperation()
        mainHandler.removeCallbacksAndMessages(null)
        clearOverlay()
        currentLayer = 0
        isShift = false
        if (::panelContainer.isInitialized) {
            panelContainer.removeAllViews()
            panelContainer.visibility = View.GONE
        }
        if (::canvasView.isInitialized) {
            canvasView.visibility = View.VISIBLE
        }
        super.onFinishInputView(finishingInput)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_MODERATE) {
            cachedBgDrawable = null
            cachedBgTime = -1L
            if (::panelContainer.isInitialized) panelContainer.removeAllViews()
        }
    }

    override fun onCreateInputView(): View {
        frameWrapper = FrameLayout(this)
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(8))
        }
        stripRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), 0, dp(2), dp(4))
        }
        predictionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(2), 0, dp(2), dp(4))
        }
        canvasView = KeyboardCanvasView(this)
        panelContainer = FrameLayout(this).apply { visibility = View.GONE }
        overlayLayer = FrameLayout(this).apply { isClickable = false; isFocusable = false }

        rootContainer.addView(stripRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rootContainer.addView(predictionRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rootContainer.addView(canvasView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rootContainer.addView(panelContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        frameWrapper.addView(rootContainer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        frameWrapper.addView(overlayLayer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        renderKeyboard()
        return frameWrapper
    }

    private fun clearOverlay() {
        if (overlayLayer.childCount > 0) overlayLayer.removeAllViews()
    }

    private fun getActivePalette(): Triple<ThemePalette, Boolean, Int> {
        val mode = cachedThemeMode
        val alphaPct = cachedKeyAlpha
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val iosLight = ThemePalette("#D1D5DB", "#FFFFFF", "#898A8D", "#E5E5EA", "#ACB3BF", "#8E95A2", "#000000", "#007AFF", "#FFFFFF")
        val iosDark = ThemePalette("#1C1C1E", "#48484A", "#121214", "#636366", "#2C2C2E", "#3A3A3C", "#FFFFFF", "#0A84FF", "#FFFFFF")
        return when (mode) {
            1 -> Triple(iosLight, false, 100)
            2 -> Triple(iosDark, true, 100)
            3 -> Triple(ThemePalette("#0D2137", "#19385A", "#081422", "#275180", "#122B47", "#1E426B", "#E3F2FD", "#42A5F5", "#0D2137"), true, 100)
            5 -> Triple(ThemePalette("#1A1025", "#2D1E3E", "#0F0816", "#442E5C", "#221630", "#36234B", "#F3E5F5", "#BA68C8", "#1A1025"), true, 100)
            6 -> Triple(iosDark, true, alphaPct)
            7 -> Triple(ThemePalette("#000000", "#141414", "#000000", "#262626", "#0D0D0D", "#1F1F1F", "#FFFFFF", "#00E5FF", "#000000"), true, 100)
            8 -> Triple(ThemePalette("#0A1F18", "#14382C", "#05120E", "#1E5240", "#0F2B22", "#184234", "#E8F5E9", "#00E676", "#0A1F18"), true, 100)
            9 -> Triple(ThemePalette("#24120B", "#3D1F14", "#140905", "#592E1E", "#2E170F", "#472417", "#FFF3E0", "#FF7043", "#24120B"), true, 100)
            10 -> Triple(ThemePalette("#141416", "#232329", "#09090A", "#35353D", "#1B1B20", "#292930", "#F5F5F7", "#FF1744", "#FFFFFF"), true, 100)
            14 -> Triple(ThemePalette("#CBD5E1", "#F8FAFC", "#64748B", "#E2E8F0", "#94A3B8", "#64748B", "#0F172A", "#2563EB", "#FFFFFF"), false, 100)
            15 -> Triple(ThemePalette("#12110E", "#24211B", "#080705", "#383329", "#1B1814", "#2B2720", "#FFF8E7", "#FFD54F", "#12110E"), true, 100)
            16 -> Triple(ThemePalette(cachedCustomBg, cachedCustomKey, "#000000", cachedCustomKey, cachedCustomKey, cachedCustomAccent, "#FFFFFF", cachedCustomAccent, "#000000"), true, 100)
            17 -> Triple(ThemePalette("#EDE7F6", "#FFFFFF", "#C5B8D9", "#DDD2EF", "#D8CBE8", "#CBB9E0", "#332347", "#7E57C2", "#FFFFFF"), false, 100)
            18 -> Triple(ThemePalette("#E6F4FB", "#FFFFFF", "#B7D5E3", "#D3ECF7", "#C6E5F2", "#ABD8EA", "#17384A", "#1683B5", "#FFFFFF"), false, 100)
            19 -> Triple(ThemePalette("#F4EFE5", "#FFFCF6", "#D5C9B5", "#EEE4D3", "#E8DDCA", "#DCCDB5", "#3D3428", "#9A6B32", "#FFFFFF"), false, 100)
            20 -> Triple(ThemePalette("#17101F", "#2A1D38", "#0B0710", "#3B2A4D", "#241931", "#352343", "#F4EAFE", "#C084FC", "#21132E"), true, 100)
            21 -> Triple(ThemePalette("#0B1C22", "#183039", "#061216", "#244752", "#112831", "#1D3D47", "#E2F3F5", "#4DD0E1", "#092027"), true, 100)
            22 -> Triple(ThemePalette("#102019", "#1D3629", "#07110C", "#2A4A38", "#172D21", "#234332", "#E8F5E9", "#81C784", "#102019"), true, 100)
            else -> Triple(if (systemDark) iosDark else iosLight, systemDark, 100)
        }
    }

    private fun applyAlpha(hex: String, alphaPct: Int): Int {
        val c = Color.parseColor(hex)
        if (alphaPct >= 100) return c
        return Color.argb((255 * (alphaPct / 100f)).toInt().coerceIn(45, 255), Color.red(c), Color.green(c), Color.blue(c))
    }

    private fun syncSystemNavigationBar(bgColor: Int, isDark: Boolean) {
        if (bgColor == lastNavColor) return
        lastNavColor = bgColor
        try {
            val win = window?.window ?: return
            win.navigationBarColor = bgColor
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) win.isNavigationBarContrastEnforced = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                win.insetsController?.setSystemBarsAppearance(if (isDark) 0 else mask, mask)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                val flags = win.decorView.systemUiVisibility
                @Suppress("DEPRECATION")
                win.decorView.systemUiVisibility = if (isDark) (flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()) else (flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
            }
        } catch (_: Exception) {}
    }

    private fun getKeyHeightDp(): Int = when (cachedHeightMode) { 0 -> 41; 2 -> 53; else -> 46 }

    private fun updateKeyboardWindowEffect() {
        val imeWindow = window?.window ?: return
        imeWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = imeWindow.attributes
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            params.blurBehindRadius = 0
            imeWindow.attributes = params
        }
    }

    private fun renderKeyboard() {
        clearOverlay()
        val (palette, isDark, keyAlpha) = getActivePalette()
        activePalette = palette
        updateKeyboardWindowEffect()

        val bgFile = File(filesDir, "custom_bg.jpg")
        val useCustomBackground = cachedThemeMode == 6 && bgFile.exists()
        if (useCustomBackground) {
            val mod = bgFile.lastModified()
            if (cachedBgDrawable == null || cachedBgTime != mod) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val bmp = BitmapFactory.decodeFile(bgFile.absolutePath, opts)
                if (bmp != null) { cachedBgDrawable = BitmapDrawable(resources, bmp); cachedBgTime = mod }
            }
        }
        if (useCustomBackground && cachedBgDrawable != null) {
            rootContainer.background = cachedBgDrawable
        } else {
            rootContainer.setBackgroundColor(Color.parseColor(palette.bgRoot))
        }

        syncSystemNavigationBar(Color.parseColor(palette.bgRoot), isDark)
        if (currentLayer == 3 || currentLayer == 4) {
            stripRow.visibility = View.VISIBLE
            renderUtilityStrip(palette, keyAlpha)
        } else {
            stripRow.visibility = View.GONE
            stripRow.removeAllViews()
        }

        if (currentLayer == 3 || currentLayer == 4) {
            canvasView.visibility = View.GONE
            panelContainer.visibility = View.VISIBLE
            panelContainer.removeAllViews()
            val kHeight = getKeyHeightDp()
            if (currentLayer == 3) renderEmojiPanel(palette, kHeight, keyAlpha)
            else renderClipboardPanel(palette, kHeight, keyAlpha)
        } else {
            panelContainer.visibility = View.GONE
            canvasView.visibility = View.VISIBLE
            canvasView.configure(palette, isDark, keyAlpha, getKeyHeightDp())
        }
        updatePredictionBar()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updatePredictionBar()
    }

    private fun updatePredictionBar() {
        if (!::predictionRow.isInitialized) return
        predictionRow.removeAllViews()
        val selectedText = getAiSelectedText()
        val aiPanelVisible = currentLayer in 0..2 && (
            aiMenuOpen || aiBusy || aiAwaitingDownloadConfirmation ||
                aiSuggestion != null || aiStatusText != null
            )
        if (aiPanelVisible) {
            predictionRow.visibility = View.VISIBLE
            renderAiPanel(selectedText)
            return
        }

        val canShowAiAction = selectedText != null && currentLayer in 0..2
        val visible = currentLayer in 0..2 && (prefPredictiveEnabled || canShowAiAction)
        predictionRow.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) return
        predictionRow.orientation = LinearLayout.HORIZONTAL

        if (canShowAiAction) {
            val palette = activePalette ?: getActivePalette().first
            predictionRow.addView(TextView(this).apply {
                text = "✨ IA · texto seleccionado"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(palette.accent))
                isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(38)
                )
                setOnClickListener {
                    aiOriginalText = selectedText
                    aiMenuOpen = true
                    updatePredictionBar()
                }
            })
            return
        }

        if (!prefPredictiveEnabled) return
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val rawWord = before.takeLastWhile { it.isLetter() }
        if (rawWord.length < 2) return

        val word = rawWord.lowercase()
        val suggestions = LinkedHashSet<String>()
        val learnedWordCorrection = findBestLearnedCorrection(word)
        val correction = learnedWordCorrection
            ?: quickTyposMap[word]
            ?: autoAccentMap[word]
            ?: systemSpellCache[word]
        if (correction != null && !correction.equals(word, ignoreCase = true)) {
            suggestions.add(correction)
        }

        val learnedSuggestions = learnedWordsCount.entries
            .filter { (candidate, count) -> count >= 2 && candidate.startsWith(word) && candidate != word }
            .sortedByDescending { it.value }
        for ((candidate, _) in learnedSuggestions) {
            suggestions.add(candidate)
            if (suggestions.size >= 3) break
        }

        ensureDictionaryLoaded()
        for (candidate in dictWordsList) {
            if (candidate.startsWith(word) && !candidate.equals(word, ignoreCase = true)) {
                suggestions.add(candidate)
                if (suggestions.size >= 3) break
            }
        }
        if (suggestions.isEmpty()) return

        val palette = activePalette ?: getActivePalette().first
        for (suggestion in suggestions.take(3)) {
            val label = when {
                rawWord.all { it.isUpperCase() } -> suggestion.uppercase()
                rawWord.first().isUpperCase() -> suggestion.replaceFirstChar { it.uppercase() }
                else -> suggestion
            }
            val suggestionView = TextView(this).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(palette.accent))
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f)
                    .apply { setMargins(dp(2), 0, dp(2), 0) }
                setOnClickListener {
                    val input = currentInputConnection ?: return@setOnClickListener
                    val currentBefore = input.getTextBeforeCursor(64, 0)?.toString().orEmpty()
                    val currentWord = currentBefore.takeLastWhile { it.isLetter() }
                    if (currentWord.isNotEmpty()) {
                        val replacement = when {
                            currentWord.all { it.isUpperCase() } -> suggestion.uppercase()
                            currentWord.first().isUpperCase() -> suggestion.replaceFirstChar { it.uppercase() }
                            else -> suggestion
                        }
                        input.deleteSurroundingText(currentWord.length, 0)
                        input.commitText("$replacement ", 1)
                        recordTypedWordForLearning(replacement)
                        lastAutoCorrectedFrom = null
                        lastAutoCorrectedTo = null
                        updatePredictionBar()
                    }
                }
            }
            predictionRow.addView(suggestionView)
        }
    }

    private fun renderAiPanel(selectedText: String?) {
        predictionRow.orientation = LinearLayout.VERTICAL
        val palette = activePalette ?: getActivePalette().first
        val message = when {
            aiAwaitingDownloadConfirmation ->
                "Se descargará el modelo (puede requerir internet). El texto no se envía. ¿Descargar?"
            aiBusy -> aiStatusText ?: "Procesando texto en el dispositivo…"
            aiSuggestion != null -> aiSuggestionTitle ?: "Propuesta de IA"
            aiStatusText != null -> aiStatusText
            aiMenuOpen -> "¿Qué quieres hacer con el texto seleccionado?"
            else -> "IA · texto seleccionado"
        }
        predictionRow.addView(TextView(this).apply {
            text = message
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor(palette.textPrimary))
            maxLines = 2
            setPadding(dp(6), dp(3), dp(6), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        aiSuggestion?.let { suggestion ->
            val suggestionView = TextView(this).apply {
                text = suggestion
                textSize = 14f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(Color.parseColor(palette.accent))
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(6), dp(4), dp(6), dp(4))
            }
            predictionRow.addView(suggestionView)
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        when {
            aiAwaitingDownloadConfirmation -> {
                actions.addView(makeAiActionButton("Descargar") {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startAiModelDownload()
                    else showAiNotice("La IA en el dispositivo requiere Android 8 o posterior.")
                })
                actions.addView(makeAiActionButton("Ahora no") { cancelAiOperation() })
            }
            aiBusy -> actions.addView(makeAiActionButton("Cancelar") { cancelAiOperation() })
            aiSuggestion != null -> {
                actions.addView(makeAiActionButton("Reemplazar") { applyAiSuggestion() })
                actions.addView(makeAiActionButton("Cancelar") { cancelAiOperation() })
            }
            aiStatusText != null -> actions.addView(makeAiActionButton("Cerrar") { cancelAiOperation() })
            aiMenuOpen -> {
                actions.addView(makeAiActionButton("Corregir") {
                    aiMenuOpen = false
                    val text = aiOriginalText ?: selectedText
                    if (text.isNullOrBlank()) {
                        showAiNotice("Vuelve a seleccionar el texto para usar la IA.")
                    } else {
                        runAiTransform(text, AiAction.PROOFREAD)
                    }
                })
                actions.addView(makeAiActionButton("Hacer formal") {
                    aiMenuOpen = false
                    val text = aiOriginalText ?: selectedText
                    if (text.isNullOrBlank()) {
                        showAiNotice("Vuelve a seleccionar el texto para usar la IA.")
                    } else {
                        runAiTransform(text, AiAction.PROFESSIONAL)
                    }
                })
                actions.addView(makeAiActionButton("Cerrar") { cancelAiOperation() })
            }
        }
        if (actions.childCount > 0) predictionRow.addView(actions)
    }

    private fun makeAiActionButton(label: String, onClick: () -> Unit): TextView {
        val palette = activePalette ?: getActivePalette().first
        return TextView(this).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setTextColor(Color.parseColor(palette.accent))
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun getAiSelectedText(): String? {
        val inputType = currentInputEditorInfo?.inputType ?: 0
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPasswordField =
            (inputClass == InputType.TYPE_CLASS_TEXT && variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )) ||
                (inputClass == InputType.TYPE_CLASS_NUMBER &&
                    variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (isPasswordField) return null
        return currentInputConnection?.getSelectedText(0)?.toString()?.takeIf { it.isNotBlank() }
    }

    private enum class AiAction { PROOFREAD, PROFESSIONAL }

    private fun estimateAiTokenCount(text: String): Int {
        var estimate = 0
        var currentWordLength = 0

        fun addWordEstimate() {
            if (currentWordLength > 0) {
                estimate += (currentWordLength + 2) / 3
                currentWordLength = 0
            }
        }

        for (character in text) {
            when {
                character.isLetterOrDigit() -> currentWordLength++
                character.isWhitespace() -> addWordEstimate()
                else -> {
                    addWordEstimate()
                    estimate++
                }
            }
        }
        addWordEstimate()
        return estimate
    }

    private fun runAiTransform(text: String, action: AiAction) {
        if (aiBusy) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showAiNotice("La IA en el dispositivo requiere Android 8 o posterior.")
            return
        }
        // The GenAI proofreading and rewriting APIs accept fewer than 256 tokens.
        if (estimateAiTokenCount(text) > 220) {
            showAiNotice("El texto es demasiado largo para la IA local. Selecciona un fragmento más corto.")
            return
        }
        if (currentInputConnection?.getSelectedText(0)?.toString() != text) {
            showAiNotice("La selección cambió. Vuelve a seleccionarla e inténtalo otra vez.")
            return
        }

        val requestId = ++aiRequestId
        aiBusy = true
        aiOriginalText = text
        aiSelectedAction = action
        aiStatusText = "Preparando el modelo local…"
        aiSuggestion = null
        aiSuggestionTitle = null
        aiAwaitingDownloadConfirmation = false
        updatePredictionBar()
        when (action) {
            AiAction.PROOFREAD -> runProofreading(text, requestId)
            AiAction.PROFESSIONAL -> runProfessionalRewrite(text, requestId)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun runProofreading(text: String, requestId: Long) {
        try {
            val options = ProofreaderOptions.builder(this)
                .setInputType(ProofreaderOptions.InputType.KEYBOARD)
                .setLanguage(ProofreaderOptions.Language.SPANISH)
                .build()
            val proofreader = Proofreading.getClient(options)
            aiClientCleanup?.invoke()
            aiClientCleanup = { proofreader.close() }
            prepareAiFeature(
                requestId,
                proofreader.checkFeatureStatus(),
            ) {
                aiStatusText = "Corrigiendo el texto en el dispositivo…"
                updatePredictionBar()
                observeAiFuture(requestId, proofreader.runInference(ProofreadingRequest.builder(text).build())) { result ->
                    val suggestion = result.results.firstOrNull()?.text
                    if (suggestion.isNullOrBlank()) {
                        failAiOperation(requestId, "La IA no devolvió una corrección.")
                    } else {
                        completeAiOperation(requestId, text, suggestion, "Corrección sugerida")
                    }
                }
            }
        } catch (error: RuntimeException) {
            failAiOperation(requestId, error)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun runProfessionalRewrite(text: String, requestId: Long) {
        try {
            val options = RewriterOptions.builder(this)
                .setOutputType(RewriterOptions.OutputType.PROFESSIONAL)
                .setLanguage(RewriterOptions.Language.SPANISH)
                .build()
            val rewriter = Rewriting.getClient(options)
            aiClientCleanup?.invoke()
            aiClientCleanup = { rewriter.close() }
            prepareAiFeature(
                requestId,
                rewriter.checkFeatureStatus(),
            ) {
                aiStatusText = "Reescribiendo el texto en el dispositivo…"
                updatePredictionBar()
                observeAiFuture(requestId, rewriter.runInference(RewritingRequest.builder(text).build())) { result ->
                    val suggestion = result.results.firstOrNull()?.text
                    if (suggestion.isNullOrBlank()) {
                        failAiOperation(requestId, "La IA no devolvió una reescritura.")
                    } else {
                        completeAiOperation(requestId, text, suggestion, "Versión más formal")
                    }
                }
            }
        } catch (error: RuntimeException) {
            failAiOperation(requestId, error)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun prepareAiFeature(
        requestId: Long,
        statusFuture: ListenableFuture<Int>,
        runInference: () -> Unit
    ) {
        observeAiFuture(requestId, statusFuture) { status ->
            when (status) {
                FeatureStatus.AVAILABLE, FeatureStatus.DOWNLOADING -> runInference()
                FeatureStatus.DOWNLOADABLE -> {
                    aiAwaitingDownloadConfirmation = true
                    aiStatusText = null
                    updatePredictionBar()
                }
                else -> failAiOperation(
                    requestId,
                    "La IA en español no está disponible en este dispositivo."
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createAiDownloadCallback(requestId: Long) = object : DownloadCallback {
        override fun onDownloadStarted(bytesToDownload: Long) = Unit
        override fun onDownloadProgress(totalBytesDownloaded: Long) = Unit
        override fun onDownloadCompleted() = Unit
        override fun onDownloadFailed(e: GenAiException) {
            mainHandler.post { failAiOperation(requestId, e) }
        }
    }

    private fun <T> observeAiFuture(
        requestId: Long,
        future: ListenableFuture<T>,
        onSuccess: (T) -> Unit
    ) {
        if (!isAiOperationActive(requestId)) {
            future.cancel(true)
            return
        }
        aiFuture = future
        future.addListener({
            if (!isAiOperationActive(requestId)) return@addListener
            try {
                val result = future.get()
                if (isAiOperationActive(requestId)) {
                    aiFuture = null
                    onSuccess(result)
                }
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                failAiOperation(requestId, error)
            } catch (error: ExecutionException) {
                failAiOperation(requestId, error.cause ?: error)
            } catch (error: CancellationException) {
                failAiOperation(requestId, error)
            } catch (error: RuntimeException) {
                failAiOperation(requestId, error)
            }
        }, aiExecutor)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun startAiModelDownload() {
        val requestId = aiRequestId
        if (!isAiOperationActive(requestId) || !aiAwaitingDownloadConfirmation) return
        aiAwaitingDownloadConfirmation = false
        aiStatusText = "Descargando modelo local…"
        updatePredictionBar()
        try {
            if (aiOriginalText == null) {
                failAiOperation(requestId, "Vuelve a seleccionar el texto para usar la IA.")
                return
            }
            val action = aiSelectedAction ?: run {
                failAiOperation(requestId, "No se pudo identificar la acción de IA.")
                return
            }
            val download = when (action) {
                AiAction.PROOFREAD -> {
                    val client = Proofreading.getClient(
                        ProofreaderOptions.builder(this)
                            .setInputType(ProofreaderOptions.InputType.KEYBOARD)
                            .setLanguage(ProofreaderOptions.Language.SPANISH)
                            .build()
                    )
                    aiClientCleanup?.invoke()
                    aiClientCleanup = { client.close() }
                    client.downloadFeature(createAiDownloadCallback(requestId))
                }
                AiAction.PROFESSIONAL -> {
                    val client = Rewriting.getClient(
                        RewriterOptions.builder(this)
                            .setOutputType(RewriterOptions.OutputType.PROFESSIONAL)
                            .setLanguage(RewriterOptions.Language.SPANISH)
                            .build()
                    )
                    aiClientCleanup?.invoke()
                    aiClientCleanup = { client.close() }
                    client.downloadFeature(createAiDownloadCallback(requestId))
                }
            }
            observeAiFuture(requestId, download) {
                aiStatusText = "Modelo listo. Procesando texto…"
                updatePredictionBar()
                val original = aiOriginalText ?: return@observeAiFuture
                when (action) {
                    AiAction.PROOFREAD -> runProofreading(original, requestId)
                    AiAction.PROFESSIONAL -> runProfessionalRewrite(original, requestId)
                }
            }
        } catch (error: RuntimeException) {
            failAiOperation(requestId, error)
        }
    }

    private fun isAiOperationActive(requestId: Long): Boolean =
        aiBusy && aiRequestId == requestId

    private fun completeAiOperation(
        requestId: Long,
        originalText: String,
        suggestion: String,
        title: String
    ) {
        if (!isAiOperationActive(requestId)) return
        finishAiOperation(requestId)
        if (currentInputConnection?.getSelectedText(0)?.toString() != originalText) {
            showAiNotice("La selección cambió; no se reemplazó ningún texto.")
            return
        }
        aiOriginalText = originalText
        aiSuggestion = suggestion
        aiSuggestionTitle = title
        aiStatusText = null
        updatePredictionBar()
    }

    private fun failAiOperation(requestId: Long, error: Throwable) {
        if (!isAiOperationActive(requestId)) return
        finishAiOperation(requestId)
        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
        if (detail?.contains("INFERENCE_ERROR", ignoreCase = true) == true) {
            showAiNotice(
                "AICore no pudo procesar la solicitud. Prueba con un texto más corto y verifica que AICore esté actualizado. Detalle: $detail",
                preserveOperation = true
            )
            return
        }
        showAiNotice(
            if (detail == null) "No se pudo procesar el texto con la IA local."
            else "No se pudo procesar el texto: $detail"
            , preserveOperation = true
        )
    }

    private fun failAiOperation(requestId: Long, message: String) {
        if (!isAiOperationActive(requestId)) return
        finishAiOperation(requestId)
        showAiNotice(message, preserveOperation = true)
    }

    private fun finishAiOperation(requestId: Long) {
        if (!isAiOperationActive(requestId)) return
        aiBusy = false
        aiFuture?.cancel(true)
        aiFuture = null
        aiClientCleanup?.invoke()
        aiClientCleanup = null
    }

    private fun cancelAiOperation() {
        aiRequestId++
        aiBusy = false
        aiAwaitingDownloadConfirmation = false
        aiMenuOpen = false
        aiOriginalText = null
        aiSelectedAction = null
        aiSuggestion = null
        aiSuggestionTitle = null
        aiStatusText = null
        aiFuture?.cancel(true)
        aiFuture = null
        aiClientCleanup?.invoke()
        aiClientCleanup = null
        updatePredictionBar()
    }

    private fun showAiNotice(message: String, preserveOperation: Boolean = false) {
        if (!preserveOperation) {
            aiRequestId++
            aiOriginalText = null
            aiSelectedAction = null
        }
        aiBusy = false
        aiAwaitingDownloadConfirmation = false
        aiMenuOpen = false
        aiSuggestion = null
        aiSuggestionTitle = null
        aiStatusText = message
        updatePredictionBar()
    }

    private fun applyAiSuggestion() {
        val original = aiOriginalText ?: return
        val suggestion = aiSuggestion ?: return
        val input = currentInputConnection
        if (input?.getSelectedText(0)?.toString() != original) {
            showAiNotice("La selección cambió; no se reemplazó ningún texto.")
            return
        }
        input.commitText(suggestion, 1)
        lastAutoCorrectedFrom = null
        lastAutoCorrectedTo = null
        cancelAiOperation()
    }

    private fun renderUtilityStrip(palette: ThemePalette, alphaPct: Int) {
        stripRow.removeAllViews()
        val items = listOf(
            Triple("ABC", 0, { currentLayer = 0; renderKeyboard() }),
            Triple("😀", 3, { currentLayer = if (currentLayer == 3) 0 else 3; renderKeyboard() }),
            Triple("📋", 4, { currentLayer = if (currentLayer == 4) 0 else 4; renderKeyboard() }),
            Triple("🌐", -1, { try { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } catch (_: Exception) {} }),
            Triple("⚙️", -2, { try { startActivity(Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) } catch (_: Exception) {} })
        )
        for ((icon, layerId, action) in items) {
            val active = (layerId >= 0 && currentLayer == layerId)
            val gd = GradientDrawable().apply {
                setColor(applyAlpha(if (active) palette.accent else palette.bgAction, alphaPct))
                cornerRadius = cachedRadiusPx
                if (cachedNeonBorder) setStroke(dp(1), Color.parseColor(palette.accent))
            }
            val tv = TextView(this).apply {
                text = icon
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(if (active) palette.accentText else palette.textPrimary))
                background = gd
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                setOnClickListener { playSound(1); action() }
            }
            stripRow.addView(tv)
        }
    }

    inner class KeyboardCanvasView(context: Context) : View(context) {
        private val keys = ArrayList<CanvasKey>(44)
        private val activeTouch = HashMap<Int, PointerState>()
        inner class KeyEffectPulse(
            val cx: Float,
            val cy: Float,
            val rect: RectF,
            val startMs: Long,
            val seed: Int
        )
        private val activeEffects = ArrayList<KeyEffectPulse>(24)
        private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fxTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }


        private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.SANS_SERIF
        }

        private var pal: ThemePalette? = null
        private var darkTheme = false
        private var alphaPercent = 100
        private var rowHeightPx = 0
        private var marginX = dp(2).toFloat()
        private var marginY = dp(4).toFloat()

        inner class PointerState(
            val key: CanvasKey,
            val startX: Float,
            var lastX: Float,
            val wasShift: Boolean = false,
            var isSpaceTrackpad: Boolean = false,
            var isBackSwipe: Boolean = false,
            var popupActive: Boolean = false,
            var selectedAltIdx: Int = 0,
            var styledOptions: List<String> = emptyList(),
            var pillViews: List<TextView> = emptyList(),
            var committedLen: Int = 0,
            var timerTask: Runnable? = null
        )

        fun configure(palette: ThemePalette, isDark: Boolean, alphaPct: Int, keyHeightDp: Int) {
            post { requestLayout(); invalidate() }
            pal = palette
            darkTheme = isDark
            alphaPercent = alphaPct
            rowHeightPx = dp(keyHeightDp + 8)
            buildKeys()
            requestLayout()
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val totalRowsFactor = when (currentLayer) {
                5, 1 -> 3.60f
                0 -> if (prefNumberRowEnabled) 4.40f else 3.60f
            else -> 4.40f
            }
            val h = (rowHeightPx * totalRowsFactor).toInt().coerceAtLeast(dp(if (currentLayer == 5 || currentLayer == 1) 165 else 195))
            setMeasuredDimension(w, h)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            layoutKeys(w)
        }

        private fun buildKeys() {
            keys.clear()
            if (currentLayer == 5) {
                // Fila 0: 1 2 3 -
                for (d in listOf("1", "2", "3")) keys.add(CanvasKey("numpad_$d", d, 0, 1f, false))
                keys.add(CanvasKey("numpad_-", "-", 0, 1f, true))
                // Fila 1: 4 5 6 espacio
                for (d in listOf("4", "5", "6")) keys.add(CanvasKey("numpad_$d", d, 1, 1f, false))
                keys.add(CanvasKey("space", "␣", 1, 1f, true, soundType = 1))
                // Fila 2: 7 8 9 borrar
                for (d in listOf("7", "8", "9")) keys.add(CanvasKey("numpad_$d", d, 2, 1f, false))
                keys.add(CanvasKey("back", "⌫", 2, 1f, true, soundType = 2))
                // Fila 3: . 0 , ABC intro
                keys.add(CanvasKey("numpad_.", ".", 3, 0.8f, true))
                keys.add(CanvasKey("numpad_0", "0", 3, 1f, false))
                keys.add(CanvasKey("numpad_,", ",", 3, 0.8f, true))
                keys.add(CanvasKey("mode_toggle", "ABC", 3, 0.6f, true, soundType = 1))
                keys.add(CanvasKey("enter", "➔", 3, 0.8f, true, isAccentWhenActive = true, soundType = 1))
                if (width > 0) layoutKeys(width)
                return
            }
            if (currentLayer != 1 && (currentLayer != 0 || prefNumberRowEnabled)) {
                for (d in listOf("1","2","3","4","5","6","7","8","9","0")) {
                    keys.add(CanvasKey("topnum_$d", transformChar(d[0]), 0, 1f, false, baseChar = d[0]))
                }
            }
            when (currentLayer) {
                0 -> {
                    for (ch in "qwertyuiop") {
                        val c = if (isShift) ch.uppercaseChar() else ch
                        keys.add(CanvasKey("ch_$ch", transformChar(c), 1, 1f, false, baseChar = ch))
                    }
                    for (ch in "asdfghjklñ") {
                        val c = if (isShift) ch.uppercaseChar() else ch
                        keys.add(CanvasKey("ch_$ch", transformChar(c), 2, 1f, false, baseChar = ch))
                    }
                    keys.add(CanvasKey("shift", when { isCapsLock -> "⇪"; isShift -> "⬆"; else -> "⇧" }, 3, 1.4f, true, isAccentWhenActive = (isShift || isCapsLock), soundType = 1))
                    for (ch in "zxcvbnm") {
                        val c = if (isShift) ch.uppercaseChar() else ch
                        keys.add(CanvasKey("ch_$ch", transformChar(c), 3, 1f, false, baseChar = ch))
                    }
                    keys.add(CanvasKey("back", "⌫", 3, 1.4f, true, soundType = 2))
                }
                1 -> {
                    for (sym in listOf("1","2","3","4","5","6","7","8","9","0")) {
                        keys.add(CanvasKey("num_$sym", transformChar(sym[0]), 1, 1f, false, baseChar = sym[0]))
                    }
                    for (sym in listOf("@","#","$","_","&","-","+","(",")","/")) {
                        keys.add(CanvasKey("sym_$sym", sym, 2, 1f, false))
                    }
                    keys.add(CanvasKey("to_sym2", "=\\<", 3, 1.4f, true, soundType = 1))
                    for (sym in listOf("*","\"","'",":",";","!","?")) {
                        keys.add(CanvasKey("sym_$sym", sym, 3, 1f, false))
                    }
                    keys.add(CanvasKey("back", "⌫", 3, 1.4f, true, soundType = 2))
                }
                2 -> {
                    for (sym in listOf("~","`","|","•","√","π","÷","×","§","Δ")) {
                        keys.add(CanvasKey("sym2_$sym", sym, 1, 1f, false))
                    }
                    for (sym in listOf("£","¢","€","¥","^","°","=","{","}","\\")) {
                        keys.add(CanvasKey("sym2_$sym", sym, 2, 1f, false))
                    }
                    keys.add(CanvasKey("to_sym1", "?123", 3, 1.4f, true, soundType = 1))
                    for (sym in listOf("%","©","®","™","✓","[","]")) {
                        keys.add(CanvasKey("sym2_$sym", sym, 3, 1f, false))
                    }
                    keys.add(CanvasKey("back", "⌫", 3, 1.4f, true, soundType = 2))
                }
            }

            // Fila 4 estilo Gboard
            keys.add(CanvasKey("mode_toggle", if (currentLayer == 0) "?123" else "ABC", 4, 1.35f, true, soundType = 1))
            keys.add(CanvasKey("font_menu", fontLabels[currentFontMode], 4, 1.15f, true, isAccentWhenActive = (currentFontMode != 0), soundType = 1))
            keys.add(CanvasKey("space", "espacio", 4, 4.80f, false, soundType = 1))
            val rightP = if (currentLayer == 2) ">" else "."
            keys.add(CanvasKey("punct_r", rightP, 4, 0.95f, true, baseChar = rightP[0]))
            keys.add(CanvasKey("enter", "intro", 4, 1.75f, true, soundType = 1))

            if (currentLayer == 0 && !prefNumberRowEnabled) {
                keys.forEach { if (it.row > 0) it.row-- }
            }
            if (width > 0) layoutKeys(width)
        }

        private fun layoutKeys(totalW: Int) {
            if (totalW <= 0 || rowHeightPx <= 0) return
            var curY = 0f
            for (r in 0..4) {
                val rowKeys = keys.filter { it.row == r }
                val totalWeight = rowKeys.sumOf { it.weight.toDouble() }.toFloat()
                if (totalWeight <= 0f) continue
                val hasNumberRow = currentLayer == 2 || (currentLayer == 0 && prefNumberRowEnabled)
                val thisRowH = if (r == 0 && hasNumberRow) rowHeightPx * 0.80f else rowHeightPx * 0.90f
                var curX = 0f
                val topY = curY
                val botY = topY + thisRowH
                for (k in rowKeys) {
                    val kw = (k.weight / totalWeight) * totalW
                    k.rect.set(curX + marginX, topY + marginY, curX + kw - marginX, botY - marginY)
                    curX += kw
                }
                curY += thisRowH
            }
        }

        fun updateShiftLabelsOnly() {
            for (k in keys) {
                if (k.id == "shift") {
                    k.label = when { isCapsLock -> "⇪"; isShift -> "⬆"; else -> "⇧" }
                } else if (k.baseChar.isLetter()) {
                    val c = if (isShift) k.baseChar.uppercaseChar() else k.baseChar
                    k.label = transformChar(c)
                }
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val p = pal ?: return
            val shadowCol = applyAlpha(p.bgKeyShadow, alphaPercent)
            val normKeyCol = applyAlpha(p.bgKey, alphaPercent)
            val pressKeyCol = applyAlpha(p.bgKeyPressed, alphaPercent)
            val normActCol = applyAlpha(p.bgAction, alphaPercent)
            val pressActCol = applyAlpha(p.bgActionPressed, alphaPercent)
            val accentCol = Color.parseColor(p.accent)
            val textNormCol = Color.parseColor(p.textPrimary)
            val textAccCol = Color.parseColor(p.accentText)

            shadowPaint.color = shadowCol
            borderPaint.color = accentCol

            for (i in 0 until keys.size) {
                val k = keys[i]
                val r = k.rect
                if (r.isEmpty) continue

                val isAccentBtn = (k.id == "font_menu" && currentFontMode != 0)
                keyPaint.color = when {
                    isAccentBtn -> accentCol
                    k.isAction -> if (k.pressed) pressActCol else normActCol
                    else -> if (k.pressed) pressKeyCol else normKeyCol
                }

                if (cachedKeyShapeMode != 4) {
                    // Sombra inferior 1dp estilo iOS
                    canvas.drawRoundRect(r.left, r.top + dp(1), r.right, r.bottom + dp(1), cachedRadiusPx, cachedRadiusPx, shadowPaint)
                    canvas.drawRoundRect(r, cachedRadiusPx, cachedRadiusPx, keyPaint)
                    if (cachedNeonBorder) {
                        canvas.drawRoundRect(r, cachedRadiusPx, cachedRadiusPx, borderPaint)
                    }
                }

                textPaint.color = when {
                    isAccentBtn -> textAccCol
                    k.id == "shift" && isShift -> accentCol
                    cachedKeyShapeMode == 4 && k.pressed -> accentCol
                    else -> textNormCol
                }
                textPaint.textSize = sp(if (k.isAction && k.label.length > 2) 14f else if (k.id == "space") 15f else 21f)
                val baseline = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(k.label, r.centerX(), baseline, textPaint)
            }

            if (prefKeyEffect != 0 && activeEffects.isNotEmpty()) {
                val now = SystemClock.uptimeMillis()
                val duration = 340f
                val it = activeEffects.iterator()
                while (it.hasNext()) {
                    val ef = it.next()
                    val t = (now - ef.startMs) / duration
                    if (t >= 1f) {
                        it.remove()
                        continue
                    }
                    val inv = 1f - t
                    val alpha = (inv * 230).toInt().coerceIn(0, 255)
                    when (prefKeyEffect) {
                        1 -> { // Onda expansiva estilo Theme Park
                            fxPaint.style = Paint.Style.STROKE
                            fxPaint.strokeWidth = dp(3) * inv + 1f
                            fxPaint.color = Color.argb(alpha, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
                            canvas.drawCircle(ef.cx, ef.cy, dp(10) + dp(52) * t, fxPaint)
                        }
                        2 -> { // Chispas / particulas
                            fxPaint.style = Paint.Style.FILL
                            fxPaint.color = Color.argb(alpha, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
                            for (idx in 0 until 8) {
                                val ang = (idx * 45.0 + ef.seed) * Math.PI / 180.0
                                val dist = dp(8) + dp(44) * t
                                val px = ef.cx + (Math.cos(ang) * dist).toFloat()
                                val py = ef.cy + (Math.sin(ang) * dist).toFloat() - dp(12) * t
                                canvas.drawCircle(px, py, dp(3) * inv + 1f, fxPaint)
                            }
                        }
                        3 -> { // Aura neon en la tecla
                            fxPaint.style = Paint.Style.STROKE
                            fxPaint.strokeWidth = dp(4) * inv + 1f
                            fxPaint.color = Color.argb(alpha, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
                            val pad = dp(4) * t
                            canvas.drawRoundRect(ef.rect.left - pad, ef.rect.top - pad, ef.rect.right + pad, ef.rect.bottom + pad, cachedRadiusPx + pad, cachedRadiusPx + pad, fxPaint)
                        }
                        4 -> { // Estrellas y corazones flotantes
                            fxTextPaint.color = Color.argb(alpha, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
                            fxTextPaint.textSize = sp(13f + 4f * inv)
                            val sym = if (ef.seed % 2 == 0) "✦" else "♥"
                            val drift = ((ef.seed % 21) - 10) * t * 1.5f
                            canvas.drawText(sym, ef.cx + drift, ef.rect.top - dp(6) - dp(36) * t, fxTextPaint)
                        }
                    }
                }
                if (activeEffects.isNotEmpty()) postInvalidateOnAnimation()
            }

            if (prefKeyPopup && overlayLayer.childCount == 0) {
                for (st in activeTouch.values) {
                    val k = st.key
                    if (!k.isAction && k.id != "space" && !st.popupActive) {
                        val r = k.rect
                        val popW = (r.width() * 1.38f).coerceAtLeast(dp(42).toFloat())
                        val popH = r.height() * 1.25f
                        val cx = r.centerX().coerceIn(popW / 2f + dp(4), width - popW / 2f - dp(4))
                        val bottomY = r.top - dp(4)
                        val topY = (bottomY - popH).coerceAtLeast(dp(2).toFloat())
                        val popRect = RectF(cx - popW / 2f, topY, cx + popW / 2f, topY + popH)

                        canvas.drawRoundRect(popRect.left, popRect.top + dp(2), popRect.right, popRect.bottom + dp(2), dp(10).toFloat(), dp(10).toFloat(), shadowPaint)
                        keyPaint.color = Color.parseColor(if (darkTheme) "#3A3A3C" else "#FFFFFF")
                        canvas.drawRoundRect(popRect, dp(10).toFloat(), dp(10).toFloat(), keyPaint)
                        borderPaint.color = if (cachedNeonBorder) accentCol else Color.parseColor(if (darkTheme) "#636366" else "#C7C7CC")
                        canvas.drawRoundRect(popRect, dp(10).toFloat(), dp(10).toFloat(), borderPaint)

                        textPaint.color = textNormCol
                        textPaint.textSize = sp(28f)
                        val popBase = popRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                        canvas.drawText(k.label, popRect.centerX(), popBase, textPaint)
                    }
                }
            }
        }

        private fun findKey(x: Float, y: Float): CanvasKey? {
            for (i in 0 until keys.size) {
                val k = keys[i]
                if (x >= k.rect.left - marginX && x <= k.rect.right + marginX &&
                    y >= k.rect.top - marginY && y <= k.rect.bottom + marginY) {
                    return k
                }
            }
            return null
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val act = event.actionMasked
            if (act == MotionEvent.ACTION_DOWN) {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            val idx = event.actionIndex
            val pid = event.getPointerId(idx)

            when (act) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val x = event.getX(idx)
                    val y = event.getY(idx)
                    val hit = findKey(x, y) ?: return true
                    clearOverlay()
                    hit.pressed = true
                    invalidate()
                    handleKeyDown(pid, hit, x)
                }
                MotionEvent.ACTION_MOVE -> {
                    for (i in 0 until event.pointerCount) {
                        val id = event.getPointerId(i)
                        val st = activeTouch[id] ?: continue
                        handleKeyMove(st, event.getX(i))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val st = activeTouch.remove(pid)
                    if (st != null) {
                        st.key.pressed = false
                        invalidate()
                        handleKeyUp(st, false)
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    for (st in activeTouch.values) {
                        st.key.pressed = false
                        handleKeyUp(st, true)
                    }
                    activeTouch.clear()
                    invalidate()
                }
            }
            return true
        }

        private fun handleKeyDown(pid: Int, k: CanvasKey, x: Float) {
            playSound(k.soundType)
            triggerHaptic()
            if (prefKeyEffect != 0) {
                if (activeEffects.size > 24) activeEffects.removeAt(0)
            }
            val st = PointerState(k, x, x, wasShift = isShift)
            activeTouch[pid] = st

            when (k.id) {
                "shift" -> {
                    val now = SystemClock.uptimeMillis()
                    if (isCapsLock) {
                        isCapsLock = false
                        isShift = false
                    } else if (isShift && now - lastShiftTapMs < 320L) {
                        isCapsLock = true
                        isShift = true
                    } else {
                        isShift = !isShift
                    }
                    lastShiftTapMs = now
                    updateShiftLabelsOnly()
                }
                "back" -> {
                    val icCheck = currentInputConnection
                    val toRev = lastAutoCorrectedTo
                    val fromRev = lastAutoCorrectedFrom
                    val textBefore = if (toRev != null) {
                        icCheck?.getTextBeforeCursor(toRev.length + 8, 0)?.toString()
                    } else null
                    if (toRev != null && fromRev != null &&
                        textBefore?.trimEnd(' ')?.endsWith(toRev) == true
                    ) {
                        performDelete()
                        return
                    }
                    lastAutoCorrectedTo = null
                    performDelete()
                    val loop = object : Runnable {
                        override fun run() {
                            if (!st.isBackSwipe) {
                                performDelete()
                                mainHandler.postDelayed(this, 50)
                            }
                        }
                    }
                    st.timerTask = loop
                    mainHandler.postDelayed(loop, 310)
                }
                "space" -> {
                    processWordBeforeSeparator()
                    val lp = Runnable { st.isSpaceTrackpad = true }
                    st.timerTask = lp
                    mainHandler.postDelayed(lp, 260)
                }
                "enter" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                "mode_toggle" -> { currentLayer = if (currentLayer == 0) 1 else 0; renderKeyboard() }
                "to_sym2" -> { currentLayer = 2; renderKeyboard() }
                "to_sym1" -> { currentLayer = 1; renderKeyboard() }
                "font_menu" -> pal?.let { showFontMenuOverlay(k.rect, it, darkTheme) }
                "punct_l", "punct_r" -> {
                    processWordBeforeSeparator()
                    currentInputConnection?.commitText(k.label, 1)
                    st.committedLen = k.label.length
                    updatePredictionBar()
                    if (k.baseChar != '\u0000' && longPressMap.containsKey(k.baseChar)) {
                        scheduleLongPress(st, k)
                    }
                }
                else -> {
                    val out = k.label
                    currentInputConnection?.commitText(out, 1)
                    st.committedLen = out.length
                    updatePredictionBar()
                    if (isShift && !isCapsLock && k.baseChar.isLetter()) {
                        isShift = false
                        updateShiftLabelsOnly()
                    }
                    if (k.baseChar != '\u0000' && longPressMap.containsKey(k.baseChar)) {
                        scheduleLongPress(st, k)
                    }
                }
            }
        }

        private fun scheduleLongPress(st: PointerState, k: CanvasKey) {
            val lp = Runnable {
                val alts = longPressMap[k.baseChar] ?: return@Runnable
                val p = pal ?: return@Runnable
                st.popupActive = true
                st.selectedAltIdx = 0
                st.styledOptions = alts.map { item ->
                    if (item.length == 1 && item[0].isLetter()) {
                        val upOrLow = if (st.wasShift) item[0].uppercaseChar() else item[0]
                        transformChar(upOrLow)
                    } else item
                }
                st.pillViews = showAlternativesOverlay(k.rect, st.styledOptions, p, darkTheme)
            }
            st.timerTask = lp
            mainHandler.postDelayed(lp, 250)
        }

        private fun handleKeyMove(st: PointerState, curX: Float) {
            val dx = curX - st.lastX
            if (st.key.id == "space") {
                if (!st.isSpaceTrackpad && abs(curX - st.startX) > dp(16)) {
                    st.timerTask?.let { mainHandler.removeCallbacks(it) }
                    st.isSpaceTrackpad = true
                }
                if (st.isSpaceTrackpad && abs(dx) >= dp(9)) {
                    val steps = (dx / dp(9)).toInt()
                    if (steps != 0) {
                        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                        repeat(abs(steps)) { sendDownUpKeyEvents(code) }
                        st.lastX = curX
                    }
                }
                return
            }

            if (st.key.id == "back") {
                if (!st.isBackSwipe && (st.startX - curX) > dp(24)) {
                    st.timerTask?.let { mainHandler.removeCallbacks(it) }
                    st.isBackSwipe = true
                    deletePreviousWord()
                    st.lastX = curX
                } else if (st.isBackSwipe && (st.lastX - curX) > dp(22)) {
                    deletePreviousWord()
                    st.lastX = curX
                }
                return
            }

            if (st.popupActive && st.pillViews.isNotEmpty()) {
                val p = pal ?: return
                val viewLoc = IntArray(2)
                getLocationOnScreen(viewLoc)
                val rawX = viewLoc[0] + curX
                var newIdx = st.selectedAltIdx
                val pillLoc = IntArray(2)
                for (i in st.pillViews.indices) {
                    st.pillViews[i].getLocationOnScreen(pillLoc)
                    if (rawX >= pillLoc[0] && rawX <= pillLoc[0] + st.pillViews[i].width) {
                        newIdx = i
                        break
                    }
                }
                val firstLoc = IntArray(2).also { st.pillViews.first().getLocationOnScreen(it) }
                val lastLoc = IntArray(2).also { st.pillViews.last().getLocationOnScreen(it) }
                if (rawX < firstLoc[0]) newIdx = 0
                if (rawX > lastLoc[0] + st.pillViews.last().width) newIdx = st.pillViews.size - 1
                if (newIdx != st.selectedAltIdx) {
                    st.selectedAltIdx = newIdx
                    for (i in st.pillViews.indices) {
                        val tv = st.pillViews[i]
                        val isSel = (i == newIdx)
                        tv.setTextColor(Color.parseColor(if (isSel) p.accentText else p.textPrimary))
                        tv.background = GradientDrawable().apply {
                            setColor(if (isSel) Color.parseColor(p.accent) else Color.TRANSPARENT)
                            cornerRadius = dp(8).toFloat()
                        }
                    }
                }
            }
        }

        private fun handleKeyUp(st: PointerState, cancelled: Boolean) {
            st.timerTask?.let { mainHandler.removeCallbacks(it) }
            if (st.key.id == "space") {
                if (!st.isSpaceTrackpad && !cancelled) {
                    currentInputConnection?.commitText(" ", 1)
                    updatePredictionBar()
                }
                return
            }
            if (st.popupActive) {
                if (!cancelled && st.styledOptions.isNotEmpty()) {
                    currentInputConnection?.deleteSurroundingText(st.committedLen, 0)
                    currentInputConnection?.commitText(st.styledOptions[st.selectedAltIdx], 1)
                }
                clearOverlay()
            }
        }
    }

    private fun showAlternativesOverlay(anchorRect: RectF, options: List<String>, palette: ThemePalette, isDark: Boolean): List<TextView> {
        clearOverlay()
        val listViews = mutableListOf<TextView>()
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            elevation = dp(8).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isDark) "#2C2C2E" else "#FFFFFF"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor(if (isDark) "#545458" else "#C7C7CC"))
            }
        }
        for (i in options.indices) {
            val tv = TextView(this).apply {
                text = options[i]
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(dp(9), dp(5), dp(9), dp(5))
                setTextColor(Color.parseColor(if (i == 0) palette.accentText else palette.textPrimary))
                background = GradientDrawable().apply {
                    setColor(if (i == 0) Color.parseColor(palette.accent) else Color.TRANSPARENT)
                    cornerRadius = dp(8).toFloat()
                }
            }
            listViews.add(tv)
            strip.addView(tv)
        }
        strip.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val totalW = rootContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val isRightHalf = anchorRect.centerX() > totalW * 0.65f
        val leftX = if (isRightHalf) {
            (anchorRect.right.toInt() - strip.measuredWidth).coerceIn(dp(6), (totalW - strip.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        } else {
            (anchorRect.left.toInt()).coerceIn(dp(6), (totalW - strip.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        }
        val topY = (stripRow.height + anchorRect.top.toInt() - strip.measuredHeight - dp(2)).coerceAtLeast(dp(2))
        overlayLayer.addView(strip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = leftX; topMargin = topY
        })
        return listViews
    }

    private fun showFontMenuOverlay(anchorRect: RectF, palette: ThemePalette, isDark: Boolean) {
        if (overlayLayer.childCount > 0) {
            clearOverlay()
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isDark) "#2C2C2E" else "#FFFFFF"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor(if (isDark) "#545458" else "#C7C7CC"))
            }
        }
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        val quickTools = listOf(
            "😀" to { clearOverlay(); currentLayer = 3; renderKeyboard() },
            "📋" to { clearOverlay(); currentLayer = 4; renderKeyboard() },
            "🌐" to { clearOverlay(); try { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } catch (_: Exception) {} },
            "⚙️" to { clearOverlay(); try { startActivity(Intent(this, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) } catch (_: Exception) {} },
            "✕" to { clearOverlay() }
        )
        for ((icon, act) in quickTools) {
            val tBtn = TextView(this).apply {
                text = icon
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(palette.textPrimary))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (isDark) "#3A3A3C" else "#F2F2F7"))
                    cornerRadius = dp(9).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                setOnClickListener { playSound(1); act() }
            }
            toolsRow.addView(tBtn)
        }
        box.addView(toolsRow)

        for (rowIdx in fontLabels.indices step 3) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 3) {
                val idx = rowIdx + c
                if (idx < fontLabels.size) {
                    val isSel = (idx == currentFontMode)
                    val item = TextView(this).apply {
                        text = fontLabels[idx]
                        textSize = 17f
                        gravity = Gravity.CENTER
                        setTextColor(Color.parseColor(if (isSel) palette.accentText else palette.textPrimary))
                        background = GradientDrawable().apply {
                            setColor(if (isSel) Color.parseColor(palette.accent) else Color.parseColor(if (isDark) "#3A3A3C" else "#F2F2F7"))
                            cornerRadius = dp(9).toFloat()
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(66), dp(40)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
                        setOnClickListener {
                            playSound(1)
                            currentFontMode = idx
                            clearOverlay()
                            renderKeyboard()
                        }
                    }
                    row.addView(item)
                }
            }
            box.addView(row)
        }
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val totalW = rootContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val leftX = (anchorRect.centerX().toInt() - box.measuredWidth / 2).coerceIn(dp(6), (totalW - box.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        val topY = (stripRow.height + anchorRect.top.toInt() - box.measuredHeight - dp(4)).coerceAtLeast(dp(4))
        overlayLayer.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = leftX; topMargin = topY
        })
    }

    private fun renderEmojiPanel(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(4)) }
        for (i in emojiCategories.indices) {
            val isSel = (i == currentEmojiCat)
            val gd = GradientDrawable().apply {
                setColor(applyAlpha(if (isSel) palette.accent else palette.bgAction, alphaPct))
                cornerRadius = cachedRadiusPx
            }
            val tv = TextView(this).apply {
                text = emojiCategories[i].first
                textSize = 16f
                gravity = Gravity.CENTER
                background = gd
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                setOnClickListener { playSound(1); currentEmojiCat = i; renderKeyboard() }
            }
            catRow.addView(tv)
        }
        wrapper.addView(catRow)

        val panelHeight = dp((kHeight + 8) * 3 - 6)
        var swipeStartX = 0f; var swipeStartY = 0f
        val scroll = object : ScrollView(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { swipeStartX = ev.x; swipeStartY = ev.y }
                    MotionEvent.ACTION_UP -> {
                        val dx = ev.x - swipeStartX; val dy = ev.y - swipeStartY
                        if (abs(dx) > dp(52) && abs(dx) > abs(dy) * 1.4f) {
                            val total = emojiCategories.size
                            currentEmojiCat = if (dx < 0) (currentEmojiCat + 1) % total else (currentEmojiCat - 1 + total) % total
                            playSound(1); renderKeyboard(); return true
                        }
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, panelHeight) }

        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val emojis = emojiCategories[currentEmojiCat].second
        for (idx in emojis.indices step 8) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 8) {
                val tv = TextView(this).apply {
                    text = if (idx + c < emojis.size) emojis[idx + c] else ""
                    textSize = 23f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
                    if (text.isNotEmpty()) {
                        setOnClickListener { playSound(0); currentInputConnection?.commitText(text, 1) }
                    }
                }
                row.addView(tv)
            }
            grid.addView(row)
        }
        scroll.addView(grid)
        wrapper.addView(scroll)

        val bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
        bottomBar.addView(makePanelBtn("ABC", 1.8f, palette.bgAction, palette.textPrimary, kHeight, alphaPct) { currentLayer = 0; renderKeyboard() })
        bottomBar.addView(makePanelBtn("espacio", 5.2f, palette.bgKey, palette.textPrimary, kHeight, alphaPct) { currentInputConnection?.commitText(" ", 1) })
        bottomBar.addView(makeRepeatDeletePanelBtn(palette.bgAction, palette.textPrimary, kHeight, alphaPct))
        wrapper.addView(bottomBar)

        panelContainer.addView(wrapper)
    }

    private fun renderClipboardPanel(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val cur = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        if (!cur.isNullOrEmpty() && !clipHistory.contains(cur)) clipHistory.add(0, cur)

        val allItems = (pinnedClips.toList() + clipHistory.filter { !pinnedClips.contains(it) }).distinct()
        val panelHeight = dp((kHeight + 8) * 3 + 28)
        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, panelHeight) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(4)) }

        if (allItems.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Portapapeles vacio. Copia cualquier texto para verlo aqui."
                setTextColor(Color.parseColor(palette.textPrimary))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(32), dp(12), dp(32))
            })
        } else {
            for (item in allItems) {
                val isPinned = pinnedClips.contains(item)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(8), dp(8), dp(8))
                    background = GradientDrawable().apply {
                        setColor(applyAlpha(palette.bgKey, alphaPct))
                        cornerRadius = cachedRadiusPx
                        if (isPinned) setStroke(dp(1), Color.parseColor(palette.accent))
                    }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, dp(2), 0, dp(2))
                    }
                }
                val txtView = TextView(this).apply {
                    text = item
                    maxLines = 2
                    textSize = 14f
                    setTextColor(Color.parseColor(palette.textPrimary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { playSound(0); currentInputConnection?.commitText(item, 1) }
                }
                val pinView = TextView(this).apply {
                    text = if (isPinned) "📌" else "📍"
                    textSize = 16f
                    setPadding(dp(8), dp(4), dp(6), dp(4))
                    setOnClickListener {
                        playSound(1)
                        if (pinnedClips.contains(item)) pinnedClips.remove(item) else pinnedClips.add(item)
                        renderKeyboard()
                    }
                }
                row.addView(txtView)
                row.addView(pinView)
                list.addView(row)
            }
        }
        scroll.addView(list)
        wrapper.addView(scroll)

        val bottomBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
        bottomBar.addView(makePanelBtn("ABC", 2.0f, palette.bgAction, palette.textPrimary, kHeight, alphaPct) { currentLayer = 0; renderKeyboard() })
        bottomBar.addView(makePanelBtn("Limpiar historial", 4.5f, palette.bgAction, palette.textPrimary, kHeight, alphaPct) { clipHistory.clear(); renderKeyboard() })
        bottomBar.addView(makeRepeatDeletePanelBtn(palette.bgAction, palette.textPrimary, kHeight, alphaPct))
        wrapper.addView(bottomBar)

        panelContainer.addView(wrapper)
    }

    private fun makeRepeatDeletePanelBtn(bgHex: String, textHex: String, kHeight: Int, alphaPct: Int): TextView {
        val gd = GradientDrawable().apply { setColor(applyAlpha(bgHex, alphaPct)); cornerRadius = cachedRadiusPx }
        val repeatTask = object : Runnable { override fun run() { performDelete(); mainHandler.postDelayed(this, 55) } }
        return TextView(this).apply {
            text = "⌫"; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Color.parseColor(textHex)); background = gd
            layoutParams = LinearLayout.LayoutParams(0, dp(kHeight), 1.8f).apply { setMargins(dp(2), 0, dp(2), 0) }
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { v.isPressed = true; playSound(2); performDelete(); mainHandler.postDelayed(repeatTask, 300) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; mainHandler.removeCallbacks(repeatTask) }
                }
                true
            }
        }
    }

    private fun makePanelBtn(label: String, weight: Float, bgHex: String, textHex: String, kHeight: Int, alphaPct: Int, onClick: () -> Unit): TextView {
        val gd = GradientDrawable().apply {
            setColor(applyAlpha(bgHex, alphaPct))
            cornerRadius = cachedRadiusPx
        }
        return TextView(this).apply {
            text = label
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(textHex))
            background = gd
            layoutParams = LinearLayout.LayoutParams(0, dp(kHeight), weight).apply { setMargins(dp(2), 0, dp(2), 0) }
            setOnClickListener { playSound(1); onClick() }
        }
    }

    private var spellCheckerSession: SpellCheckerSession? = null
    private val systemSpellCache = HashMap<String, String>()

    private fun initSystemSpellChecker() {
        try {
            if (spellCheckerSession != null) return
            val tsm = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager ?: return
            spellCheckerSession = tsm.newSpellCheckerSession(null, Locale("es", "ES"), this, true)
                ?: tsm.newSpellCheckerSession(null, Locale.getDefault(), this, true)
        } catch (_: Exception) {}
    }

    private fun querySystemSpellChecker(word: String) {
        val clean = word.trim()
        if (clean.length < 2 || !clean.all { it.isLetter() }) return
        val lower = clean.lowercase()
        if (systemSpellCache.containsKey(lower) || dictRank.containsKey(lower)) return
        initSystemSpellChecker()
        try {
            @Suppress("DEPRECATION")
            spellCheckerSession?.getSuggestions(TextInfo(clean), 3)
        } catch (_: Exception) {}
    }

    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        if (results == null) return
        for (info in results) {
            if (info.suggestionsCount > 0) {
                val top = info.getSuggestionAt(0)?.trim() ?: continue
                if (top.isNotEmpty() && top.all { it.isLetter() }) {
                    val lastWord = currentInputConnection?.getTextBeforeCursor(28, 0)
                        ?.toString()?.takeLastWhile { it.isLetter() }?.lowercase()
                    if (!lastWord.isNullOrEmpty() && lastWord != top.lowercase()) {
                        systemSpellCache[lastWord] = top.lowercase()
                    }
                }
            }
        }
    }

    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
        if (results == null) return
        for (sInfo in results) {
            for (i in 0 until sInfo.suggestionsCount) {
                val info = sInfo.getSuggestionsInfoAt(i) ?: continue
                if (info.suggestionsCount > 0) {
                    val top = info.getSuggestionAt(0)?.trim() ?: continue
                    if (top.isNotEmpty() && top.all { it.isLetter() }) {
                        val lastWord = currentInputConnection?.getTextBeforeCursor(28, 0)
                            ?.toString()?.takeLastWhile { it.isLetter() }?.lowercase()
                        if (!lastWord.isNullOrEmpty() && lastWord != top.lowercase()) {
                            systemSpellCache[lastWord] = top.lowercase()
                        }
                    }
                }
            }
        }
    }

    private val learnedWordsCount = HashMap<String, Int>()
    private var lastAutoCorrectedFrom: String? = null
    private var lastAutoCorrectedTo: String? = null
    private var revertedWordBypass: String? = null

    private val autoAccentMap = mapOf(
        "tambien" to "también", "ademas" to "además", "despues" to "después", "atras" to "atrás",
        "aqui" to "aquí", "ahi" to "ahí", "alli" to "allí", "asi" to "así",
        "sera" to "será", "seran" to "serán", "estara" to "estará", "estaran" to "estarán",
        "esta" to "está", "estan" to "están", "tendra" to "tendrá", "podra" to "podrá",
        "hara" to "hará", "dira" to "dirá", "vendra" to "vendrá", "quedo" to "quedó",
        "paso" to "pasó", "llego" to "llegó", "salio" to "salió", "volvio" to "volvió",
        "funciono" to "funcionó", "termino" to "terminó", "empezo" to "empezó", "comenzo" to "comenzó",
        "envio" to "envió", "mando" to "mandó", "pidio" to "pidió",
        "dia" to "día",
            "qie" to "que", "qe" to "que", "porq" to "porque", "xq" to "porque",
            "tmb" to "también", "tambien" to "también", "intante" to "instante",
            "exquisites" to "exquisitez", "enserio" to "en serio", "osea" to "o sea",
            "haci" to "así", "asi" to "así", "aqui" to "aquí", "ahi" to "ahí",
            "alla" to "allá", "mas" to "más", "esta" to "está", "estan" to "están",
            "estoy" to "estoy", "cancion" to "canción", "corazon" to "corazón",
            "razon" to "razón", "perdon" to "perdón", "informacion" to "información",
            "aplicacion" to "aplicación", "configuracion" to "configuración",
            "telefono" to "teléfono", "numero" to "número", "pagina" to "página",
            "rapido" to "rápido", "facil" to "fácil", "dificil" to "difícil",
            "ultimo" to "último", "unico" to "único", "publico" to "público",
            "musica" to "música", "video" to "video", "codigo" to "código", "dias" to "días", "tio" to "tío", "tia" to "tía", "frio" to "frío",
        "vacio" to "vacío", "mio" to "mío", "mia" to "mía", "energia" to "energía",
        "todavia" to "todavía", "habia" to "había", "tenia" to "tenía", "sabia" to "sabía",
        "podia" to "podía", "queria" to "quería", "debia" to "debía", "venia" to "venía",
        "facil" to "fácil", "dificil" to "difícil", "util" to "útil", "inutil" to "inútil",
        "arbol" to "árbol", "azucar" to "azúcar", "lapiz" to "lápiz", "movil" to "móvil",
        "rapido" to "rápido", "rapida" to "rápida", "telefono" to "teléfono", "musica" to "música",
        "numero" to "número", "numeros" to "números", "ultimo" to "último", "ultima" to "última",
        "unico" to "único", "unica" to "única", "pagina" to "página", "codigo" to "código",
        "publico" to "público", "practico" to "práctico", "automatico" to "automático",
        "tecnico" to "técnico", "medico" to "médico", "basico" to "básico", "logico" to "lógico",
        "magico" to "mágico", "clasico" to "clásico", "optimo" to "óptimo", "minimo" to "mínimo",
        "maximo" to "máximo", "proximo" to "próximo", "sabado" to "sábado", "miercoles" to "miércoles",
        "corazon" to "corazón", "razon" to "razón", "camion" to "camión", "avion" to "avión",
        "balon" to "balón", "boton" to "botón", "limon" to "limón", "melocoton" to "melocotón",
        "jamon" to "jamón", "raton" to "ratón", "cajon" to "cajón", "sillon" to "sillón",
        "perdon" to "perdón", "adios" to "adiós", "ojala" to "ojalá", "quizas" to "quizás",
        "algun" to "algún", "ningun" to "ningún", "segun" to "según", "comun" to "común",
        "interes" to "interés", "ingles" to "inglés", "frances" to "francés", "japones" to "japonés",
        "portugues" to "portugués", "cafe" to "café", "bebe" to "bebé", "sofa" to "sofá",
        "papa" to "papá", "mama" to "mamá", "peru" to "Perú", "mexico" to "México"
    )

    private val dictRank = HashMap<String, Int>(12500)
    private val dictWordsList = ArrayList<String>(12500)
    private var dictLoaded = false

    private fun ensureDictionaryLoaded() {
        if (dictLoaded) return
        dictLoaded = true
        try {
            assets.open("es_dict.txt").bufferedReader().useLines { lines ->
                var idx = 0
                lines.forEach { raw ->
                    val w = raw.trim().lowercase()
                    if (w.isNotEmpty() && !dictRank.containsKey(w)) {
                        dictRank[w] = idx++
                        dictWordsList.add(w)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun stripAccents(str: String): String {
        return str
            .replace('á', 'a').replace('é', 'e').replace('í', 'i')
            .replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')
    }

    private fun isEditDistanceOne(a: String, b: String): Boolean {
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < la && j < lb) {
            if (a[i] == b[j]) {
                i++; j++
            } else {
                // Transposicion de dos letras adyacentes (ej. "ahroa" -> "ahora")
                if (edits == 0 && i + 1 < la && j + 1 < lb && a[i] == b[j + 1] && a[i + 1] == b[j]) {
                    edits++
                    i += 2; j += 2
                    continue
                }
                edits++
                if (edits > 1) return false
                if (la > lb) i++
                else if (lb > la) j++
                else { i++; j++ }
            }
        }
        if (i < la || j < lb) edits++
        return edits == 1
    }

    private val quickTyposMap = mapOf(
        "hol" to "hola", "hla" to "hola", "hoal" to "hola",
        "qie" to "que", "qe" to "que", "qu" to "que", "q" to "que",
        "porq" to "porque", "xq" to "porque", "pq" to "porque",
        "tmb" to "también", "tambien" to "también",
        "buens" to "buenas", "wenas" to "buenas",
        "grasias" to "gracias", "grcias" to "gracias",
        "haci" to "así", "asi" to "así", "aki" to "aquí", "aqui" to "aquí",
        "ahi" to "ahí", "alla" to "allá", "aya" to "allá",
        "intante" to "instante", "exquisites" to "exquisitez",
        "enserio" to "en serio", "osea" to "o sea", "aver" to "a ver",
        "estoi" to "estoy", "soi" to "soy", "voi" to "voy", "doi" to "doy",
        "acer" to "hacer", "hise" to "hice", "iso" to "hizo",
        "vien" to "bien", "vueno" to "bueno", "vuena" to "buena",
        "kiero" to "quiero", "kieres" to "quieres", "kiere" to "quiere",
        "kuando" to "cuando", "komo" to "como", "kosa" to "cosa",
        "despues" to "después", "ademas" to "además", "atras" to "atrás",
        "facil" to "fácil", "dificil" to "difícil", "rapido" to "rápido",
        "ultimo" to "último", "unico" to "único", "numero" to "número",
        "telefono" to "teléfono", "pagina" to "página", "musica" to "música",
        "codigo" to "código", "cancion" to "canción", "corazon" to "corazón",
        "razon" to "razón", "perdon" to "perdón", "accion" to "acción",
        "funcion" to "función", "opcion" to "opción", "atencion" to "atención"
    )

    private val invalidShortNoise = setOf("hol", "hla", "qie", "porq", "tmb", "wenas", "grasias", "haci", "estoi", "soi", "voi")

    private fun findBestLearnedCorrection(rawLower: String): String? {
        if (rawLower.length < 3) return null
        val matches = learnedWordsCount.entries.filter { (candidate, count) ->
            count >= 2 &&
                candidate != rawLower &&
                kotlin.math.abs(candidate.length - rawLower.length) <= 1 &&
                isEditDistanceOne(rawLower, candidate)
        }.map { it.key }
        return matches.singleOrNull()
    }

    private fun findBestGboardCorrection(rawLower: String): String? {
        if (rawLower.length < 2 || (learnedWordsCount[rawLower] ?: 0) >= 2) return null

        // 1. Correcciones rapidas garantizadas (hol -> hola, qie -> que, etc.)
        quickTyposMap[rawLower]?.let { return it }

        // 2. Diccionario de frecuencia en espanol (12.000 palabras)
        ensureDictionaryLoaded()
        if (!invalidShortNoise.contains(rawLower) && dictRank.containsKey(rawLower)) return null

        findBestLearnedCorrection(rawLower)?.let { return it }

        // 3. Sugerencia del SpellChecker nativo del sistema Android
        systemSpellCache[rawLower]?.let { sysCand ->
            if (sysCand != rawLower) return sysCand
        }

        if (dictWordsList.isEmpty()) return null
        val plain = stripAccents(rawLower)
        var bestWord: String? = null
        var bestRank = Int.MAX_VALUE

        val limit = minOf(dictWordsList.size, 8000)
        for (i in 0 until limit) {
            val cand = dictWordsList[i]
            if (invalidShortNoise.contains(cand)) continue
            if (kotlin.math.abs(cand.length - rawLower.length) > 1) continue
            if (stripAccents(cand) == plain && cand != rawLower) {
                return cand
            }
            if (rawLower.length >= 3 && isEditDistanceOne(rawLower, cand)) {
                if (i < bestRank) {
                    bestRank = i
                    bestWord = cand
                }
            }
        }
        return bestWord
    }

    private fun applyAutoAccentBeforeSeparator(): Boolean {
        val ic = currentInputConnection ?: return false
        val rawBefore = ic.getTextBeforeCursor(28, 0)?.toString() ?: return false
        val before = rawBefore.trimEnd()
        if (before.isEmpty() || !before.last().isLetter()) return false
        val trailingSpaces = rawBefore.length - before.length
        var start = before.length - 1
        while (start > 0 && before[start - 1].isLetter()) start--
        val rawWord = before.substring(start)
        if (rawWord.length < 2) return false
        val lower = rawWord.lowercase()
        val bypassedWord = revertedWordBypass
        revertedWordBypass = null
        if (bypassedWord == lower || (learnedWordsCount[lower] ?: 0) >= 2) return false

        val correctedLower = quickTyposMap[lower] ?: autoAccentMap[lower] ?: findBestGboardCorrection(lower) ?: when {
            lower.endsWith("cion") && lower.length >= 5 -> lower.dropLast(4) + "ción"
            lower.endsWith("sion") && lower.length >= 5 -> lower.dropLast(4) + "sión"
            else -> null
        } ?: return false
        if (correctedLower == lower) return false
        val cased = when {
            rawWord.all { it.isUpperCase() } -> correctedLower.uppercase()
            rawWord[0].isUpperCase() -> correctedLower.replaceFirstChar { it.uppercase() }
            else -> correctedLower
        }
        val styledOut = if (currentFontMode == 0) cased else cased.map { transformChar(it) }.joinToString("")
        ic.deleteSurroundingText(rawWord.length + trailingSpaces, 0)
        ic.commitText(styledOut + " ".repeat(trailingSpaces), 1)
        lastAutoCorrectedFrom = rawWord
        lastAutoCorrectedTo = styledOut
        return true
    }

    private fun processWordBeforeSeparator() {
        val rawWord = currentInputConnection?.getTextBeforeCursor(28, 0)
            ?.toString()?.takeLastWhile { it.isLetter() }.orEmpty()
        val wasBypassed = revertedWordBypass == rawWord.lowercase()
        val wasAutoCorrected = applyAutoAccentBeforeSeparator()
        if (rawWord.isNotEmpty() && !wasBypassed && !wasAutoCorrected) {
            recordTypedWordForLearning(rawWord)
        }
    }

    private fun recordTypedWordForLearning(word: String) {
        val clean = word.lowercase().trim()
        if (clean.length < 3 || !clean.all { it.isLetter() }) return
        val next = (learnedWordsCount[clean] ?: 0) + 1
        learnedWordsCount[clean] = next
        if (next == 2) {
            getSharedPreferences("keyboard_learning", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("learned_words", learnedWordsCount.filterValues { it >= 2 }.keys.toSet())
                .apply()
        }
    }

    private fun performDelete() {
        val ic = currentInputConnection ?: return
        val orig = lastAutoCorrectedFrom
        val corr = lastAutoCorrectedTo
        if (orig != null && corr != null) {
            val before = ic.getTextBeforeCursor(corr.length + 6, 0)?.toString() ?: ""
            val trimmed = before.trimEnd(' ')
            val trailingCount = before.length - trimmed.length
            if (trimmed.endsWith(corr)) {
                ic.deleteSurroundingText(corr.length + trailingCount, 0)
                ic.commitText(orig + " ".repeat(trailingCount), 1)
                recordTypedWordForLearning(orig)
                revertedWordBypass = orig.lowercase()
                lastAutoCorrectedFrom = null
                lastAutoCorrectedTo = null
                return
            } else {
                lastAutoCorrectedFrom = null
                lastAutoCorrectedTo = null
            }
        }
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        var deleteLen = 1
        if (before.isNotEmpty()) {
            val iterator = java.text.BreakIterator.getCharacterInstance(Locale.getDefault())
            iterator.setText(before)
            iterator.last()
            val start = iterator.previous()
            if (start != java.text.BreakIterator.DONE) deleteLen = before.length - start
        }
        ic.deleteSurroundingText(deleteLen, 0)
    }

    private fun deletePreviousWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0) ?: return
        if (before.isEmpty()) return
        var i = before.length - 1
        while (i >= 0 && before[i].isWhitespace()) i--
        while (i >= 0 && !before[i].isWhitespace()) i--
        val del = before.length - 1 - i
        if (del > 0) ic.deleteSurroundingText(del, 0)
    }

    private fun triggerHaptic() {
        if (!prefVibrateEnabled || prefVibrateMs <= 0) return
        val ms = prefVibrateMs.toLong()
        audioHandler.post {
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                } ?: return@post
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(ms)
                }
            } catch (_: Exception) {}
        }
    }

    private fun playSound(type: Int) {
        if (!prefSoundEnabled || prefSoundVol <= 0f) return
        val now = SystemClock.uptimeMillis()
        if (type == 0 && now - lastSoundTimeMs < 12L) return
        lastSoundTimeMs = now
        val sid = when (type) {
            1 -> if (spaceSoundId != 0) spaceSoundId else clickSoundId
            2 -> if (deleteSoundId != 0) deleteSoundId else clickSoundId
            else -> clickSoundId
        }
        if (sid != 0) {
            val vol = prefSoundVol
            val prio = when (type) { 2 -> 4; 1 -> 3; else -> 2 }
            val pitch = if (type == 0) (0.98f + (now % 5) * 0.01f) else 1.0f
            audioHandler.post { soundPool.play(sid, vol, vol, prio, 0, pitch) }
        }
    }

    private fun styleSingle(ch: Char): String = when (currentFontMode) {
        1 -> boldMap[ch] ?: ch.toString()
        2 -> scriptMap[ch] ?: ch.toString()
        3 -> monoMap[ch] ?: ch.toString()
        4 -> doubleMap[ch] ?: ch.toString()
        5 -> frakturMap[ch] ?: ch.toString()
        6 -> sansBoldMap[ch] ?: ch.toString()
        7 -> sansItalicMap[ch] ?: ch.toString()
        8 -> circledMap[ch] ?: ch.toString()
        else -> ch.toString()
    }

    private fun transformChar(c: Char): String {
        if (currentFontMode == 0) return c.toString()
        val direct = styleSingle(c)
        if (direct != c.toString()) return direct
        val nfd = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)
        if (nfd.length > 1) {
            return styleSingle(nfd[0]) + nfd.substring(1)
        }
        return c.toString()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    override fun onDestroy() {
        cancelAiOperation()
        try { spellCheckerSession?.close(); spellCheckerSession = null } catch (_: Exception) {}
        clipListener?.let {
            try { (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.removePrimaryClipChangedListener(it) } catch (_: Exception) {}
        }
        getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(keyboardPrefsListener)
        audioThread.quitSafely()
        soundPool.release()
        super.onDestroy()
    }
}
