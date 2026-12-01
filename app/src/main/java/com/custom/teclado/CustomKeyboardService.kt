package com.custom.teclado

import android.content.ClipboardManager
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
import android.os.HandlerThread
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.io.File
import kotlin.math.abs

class CustomKeyboardService : InputMethodService() {
    private lateinit var soundPool: SoundPool
    private var clickSoundId = 0; private var spaceSoundId = 0; private var deleteSoundId = 0
    private var loadedCustomAudioTime = -1L
    private var currentFontMode = 0; private var currentLayer = 0; private var currentEmojiCat = 0; private var isShift = false
    private lateinit var frameWrapper: FrameLayout; private lateinit var touchRoot: MultiTouchRootLayout; private lateinit var overlayLayer: FrameLayout
    private val letterKeys = mutableListOf<Pair<TextView, Char>>()
    private var shiftKeyView: TextView? = null
    private var prefSoundEnabled = true; private var prefSoundVol = 0.85f; private var cachedRadiusPx = 15f; private var cachedKeyHeightDp = 46; private var cachedThemeMode = 0; private var cachedKeyAlpha = 85; private var cachedNeonBorder = false; private var cachedCustomBg = "#121212"; private var cachedCustomKey = "#262626"; private var cachedCustomAccent = "#00E5FF"; private val mainHandler = Handler(Looper.getMainLooper())
    private val audioThread = HandlerThread("KeyAudioThread", android.os.Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val audioHandler by lazy { Handler(audioThread.looper) }
    private var activePalette: ThemePalette? = null; private var cachedBgDrawable: BitmapDrawable? = null; private var cachedBgTime = -1L
    private val clipboardHistory = mutableListOf<String>(); private val pinnedClips = mutableSetOf<String>()
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    data class ThemePalette(val bgRoot: String, val bgKey: String, val bgKeyShadow: String, val bgKeyPressed: String, val bgAction: String, val bgActionPressed: String, val textPrimary: String, val accent: String, val accentText: String)
    private fun cp(vararg codes: Int): List<String> = codes.map { String(Character.toChars(it)) }
    private val emojiCategories by lazy {
        listOf(
            "\uD83D\uDE00" to cp(0x1F600,0x1F603,0x1F604,0x1F601,0x1F606,0x1F605,0x1F923,0x1F602,0x1F642,0x1F643,0x1F609,0x1F60A,0x1F607,0x1F970,0x1F60D,0x1F929,0x1F618,0x1F617,0x1F61A,0x1F619,0x1F972,0x1F60B,0x1F61B,0x1F61C,0x1F92A,0x1F61D,0x1F911,0x1F917,0x1F92D,0x1F92B,0x1F914,0x1F910,0x1F928,0x1F610,0x1F611,0x1F636,0x1F60F,0x1F612,0x1F644,0x1F62C,0x1F925,0x1F60C,0x1F614,0x1F62A,0x1F924,0x1F634,0x1F637,0x1F912,0x1F915,0x1F922,0x1F92E,0x1F927,0x1F975,0x1F976,0x1F974,0x1F635,0x1F92F,0x1F920,0x1F973,0x1F978,0x1F60E,0x1F913,0x1F9D0,0x1F615,0x1F61F,0x1F641,0x1F62E,0x1F62F,0x1F632,0x1F633,0x1F97A,0x1F626,0x1F627,0x1F628,0x1F630,0x1F625,0x1F622,0x1F62D,0x1F631,0x1F616,0x1F623,0x1F61E,0x1F613,0x1F629,0x1F62B,0x1F971,0x1F624,0x1F621,0x1F620,0x1F92C,0x1F608,0x1F47F,0x1F480,0x1F4A9,0x1F921,0x1F47B,0x1F47D,0x1F916),
            "\uD83D\uDC4B" to cp(0x1F44B,0x1F91A,0x1F590,0x270B,0x1F596,0x1F44C,0x1F90C,0x1F90F,0x270C,0x1F91E,0x1F91F,0x1F918,0x1F919,0x1F448,0x1F449,0x1F446,0x1F595,0x1F447,0x261D,0x1F44D,0x1F44E,0x270A,0x1F44A,0x1F91B,0x1F91C,0x1F44F,0x1F64C,0x1F450,0x1F932,0x1F91D,0x1F64F,0x270D,0x1F485,0x1F933,0x1F4AA,0x1F9BE,0x1F9BF,0x1F9B5,0x1F9B6,0x1F442,0x1F443,0x1F9E0,0x1F440,0x1F441,0x1F445,0x1F444,0x1F476,0x1F9D2,0x1F466,0x1F467,0x1F9D1,0x1F468,0x1F469,0x1F9D3,0x1F474,0x1F475),
            "\u2764" to cp(0x2764,0x1F9E1,0x1F49B,0x1F49A,0x1F499,0x1F49C,0x1F5A4,0x1F90D,0x1F90E,0x1F494,0x2763,0x1F495,0x1F49E,0x1F493,0x1F497,0x1F496,0x1F498,0x1F49D,0x1F49F,0x1F4AF,0x1F4A2,0x1F4A5,0x1F4AB,0x1F4A6,0x1F4A8,0x1F525,0x2728,0x1F31F,0x2B50,0x1F308,0x2600,0x1F319,0x26A1,0x2744,0x1F30A,0x2705,0x274C,0x2757,0x2753,0x1F389,0x1F38A,0x1F381,0x1F388,0x1F3C6,0x1F947,0x1F3B5,0x1F3B6),
            "\uD83D\uDC36" to cp(0x1F436,0x1F431,0x1F42D,0x1F439,0x1F430,0x1F98A,0x1F43B,0x1F43C,0x1F428,0x1F42F,0x1F981,0x1F42E,0x1F437,0x1F438,0x1F435,0x1F648,0x1F649,0x1F64A,0x1F412,0x1F414,0x1F427,0x1F426,0x1F424,0x1F986,0x1F985,0x1F989,0x1F987,0x1F43A,0x1F417,0x1F434,0x1F984,0x1F41D,0x1F98B,0x1F40C,0x1F41E,0x1F41C,0x1F422,0x1F40D,0x1F98E,0x1F996,0x1F995,0x1F419,0x1F991,0x1F990,0x1F980,0x1F421,0x1F420,0x1F41F,0x1F42C,0x1F433,0x1F40B,0x1F988,0x1F40A,0x1F405,0x1F406,0x1F993,0x1F98D,0x1F418,0x1F98F,0x1F42B,0x1F992,0x1F998,0x1F404,0x1F40E,0x1F416,0x1F411,0x1F999,0x1F410,0x1F98C,0x1F415,0x1F408),
            "\uD83C\uDF54" to cp(0x1F34F,0x1F34E,0x1F350,0x1F34A,0x1F34B,0x1F34C,0x1F349,0x1F347,0x1F353,0x1F348,0x1F352,0x1F351,0x1F96D,0x1F34D,0x1F965,0x1F95D,0x1F345,0x1F346,0x1F951,0x1F966,0x1F952,0x1F336,0x1F33D,0x1F955,0x1F954,0x1F360,0x1F950,0x1F35E,0x1F956,0x1F9C0,0x1F95A,0x1F373,0x1F95E,0x1F9C7,0x1F953,0x1F969,0x1F357,0x1F356,0x1F32D,0x1F354,0x1F35F,0x1F355,0x1F96A,0x1F32E,0x1F32F,0x1F957,0x1F35D,0x1F35C,0x1F372,0x1F35B,0x1F363,0x1F371,0x1F35A,0x1F366,0x1F367,0x1F368,0x1F369,0x1F36A,0x1F382,0x1F370,0x1F9C1,0x1F36B,0x1F36C,0x1F36D,0x1F37F,0x2615,0x1F375,0x1F9C3,0x1F964,0x1F37A,0x1F37B,0x1F942,0x1F377,0x1F378,0x1F379),
            "\u26BD" to cp(0x26BD,0x1F3C0,0x1F3C8,0x26BE,0x1F94E,0x1F3BE,0x1F3D0,0x1F3C9,0x1F3B1,0x1F3D3,0x1F3F8,0x1F3D2,0x1F94A,0x1F94B,0x26F3,0x1F3A3,0x1F3BF,0x1F3C2,0x1F3CB,0x1F6B4,0x1F3AE,0x1F579,0x1F3B2,0x265F,0x1F3AF,0x1F3B3,0x1F3A8,0x1F3AC,0x1F3A4,0x1F3A7,0x1F3B8,0x1F3B9,0x1F941,0x1F3BA,0x1F3BB,0x1F4F1,0x1F4BB,0x2328,0x1F5A5,0x1F5A8,0x1F4F7,0x1F4F9,0x1F4FA,0x1F4FB,0x23F0,0x1F50B,0x1F50C,0x1F4A1,0x1F526,0x1F4B5,0x1F4B0,0x1F4B3,0x1F48E,0x1F527,0x1F528,0x1F6E0,0x1F512,0x1F511,0x1F4CC,0x1F4CE,0x2702,0x1F4DD,0x1F4DA)
        )
    }
    private val longPressMap = mapOf(
        'q' to listOf("1"), 'w' to listOf("2"), 'e' to listOf("3", "é", "è", "ë", "ê"),
        'r' to listOf("4"), 't' to listOf("5"), 'y' to listOf("6", "ý"),
        'u' to listOf("7", "ú", "ù", "ü", "û"), 'i' to listOf("8", "í", "ì", "ï", "î"),
        'o' to listOf("9", "ó", "ò", "ö", "ô", "õ", "ø"), 'p' to listOf("0"),
        'a' to listOf("@", "á", "à", "ä", "â", "ã", "å", "æ"), 's' to listOf("#", "ß", "ś", "š"),
        'd' to listOf("$", "ð"), 'f' to listOf("_"), 'g' to listOf("&"),
        'h' to listOf("-"), 'j' to listOf("+"), 'k' to listOf("("), 'l' to listOf(")"),
        'ñ' to listOf("/"), 'z' to listOf("*"), 'x' to listOf("\""),
        'c' to listOf("'", "ç", "ć", "č"), 'v' to listOf(":"), 'b' to listOf(";"),
        'n' to listOf("!", "¡", "ń"), 'm' to listOf("?", "¿")
    )
    private fun styledDigits(zeroBase: Int): Map<Char, String> =
        (0..9).associate { ('0'.code + it).toChar() to String(Character.toChars(zeroBase + it)) }
    private fun styledAlphabet(base: Int, capBase: Int): Map<Char, String> {
        val m = mutableMapOf<Char, String>()
        for (i in 0 until 26) {
            m[('a'.code + i).toChar()] = String(Character.toChars(base + i))
            m[('A'.code + i).toChar()] = String(Character.toChars(capBase + i))
        }
        return m
    }
    private val boldMap by lazy { styledAlphabet(0x1D41A, 0x1D400) + styledDigits(0x1D7CE) + mapOf('ñ' to String(Character.toChars(0x1D427)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D40D)) + "\u0303") }
    private val scriptMap by lazy { styledAlphabet(0x1D4B6, 0x1D49C) + mapOf('e' to "\u212F", 'g' to "\u210A", 'o' to "\u2134", 'B' to "\u212C", 'E' to "\u2130", 'F' to "\u2131", 'H' to "\u210B", 'I' to "\u2110", 'L' to "\u2112", 'M' to "\u2133", 'R' to "\u211B", 'ñ' to String(Character.toChars(0x1D4C3)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D4A9)) + "\u0303") }
    private val monoMap by lazy { styledAlphabet(0x1D68A, 0x1D670) + styledDigits(0x1D7F6) + mapOf('ñ' to String(Character.toChars(0x1D697)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D67D)) + "\u0303") }
    private val doubleMap by lazy { styledAlphabet(0x1D552, 0x1D538) + styledDigits(0x1D7D8) + mapOf('C' to "\u2102", 'H' to "\u210D", 'N' to "\u2115", 'P' to "\u2119", 'Q' to "\u211A", 'R' to "\u211D", 'Z' to "\u2124", 'ñ' to String(Character.toChars(0x1D55F)) + "\u0303", 'Ñ' to "\u2115\u0303") }
    private val frakturMap by lazy { styledAlphabet(0x1D586, 0x1D56C) + mapOf('ñ' to String(Character.toChars(0x1D593)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D579)) + "\u0303") }
    private val sansBoldMap by lazy { styledAlphabet(0x1D5EE, 0x1D5D4) + styledDigits(0x1D7EC) + mapOf('ñ' to String(Character.toChars(0x1D5FB)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D5E1)) + "\u0303") }
    private val sansItalicMap by lazy { styledAlphabet(0x1D622, 0x1D608) + mapOf('ñ' to String(Character.toChars(0x1D62F)) + "\u0303", 'Ñ' to String(Character.toChars(0x1D615)) + "\u0303") }
    private val circledMap by lazy { styledAlphabet(0x24D0, 0x24B6) + mapOf('0' to "\u24EA", 'ñ' to "\u24DD\u0303", 'Ñ' to "\u24C3\u0303") + (1..9).associate { ('0'.code + it).toChar() to String(Character.toChars(0x2460 + it - 1)) } }

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        soundPool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attrs).build()
        refreshCache(); reloadSounds(); loadClipboardState(); setupClipboardWatcher()
    }
    private fun loadClipboardState() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        pinnedClips.clear(); pinnedClips.addAll(prefs.getStringSet("pinned_clips", emptySet()) ?: emptySet())
        val savedHist = prefs.getString("clip_history", "") ?: ""
        clipboardHistory.clear()
        if (savedHist.isNotEmpty()) clipboardHistory.addAll(savedHist.split("\u001E").filter { it.isNotBlank() })
        pinnedClips.forEach { if (!clipboardHistory.contains(it)) clipboardHistory.add(0, it) }
    }
    private fun saveClipboardState() {
        getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE).edit().putStringSet("pinned_clips", pinnedClips.toSet()).putString("clip_history", clipboardHistory.take(15).joinToString("\u001E")).apply()
    }
    private fun setupClipboardWatcher() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        captureCurrentClip(cm)
        clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureCurrentClip(cm) }
        cm.addPrimaryClipChangedListener(clipListener)
    }
    private fun captureCurrentClip(cm: ClipboardManager) {
        val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim() ?: return
        if (txt.isEmpty()) return
        clipboardHistory.remove(txt); clipboardHistory.add(0, txt)
        while (clipboardHistory.size > 15) {
            val last = clipboardHistory.last()
            if (!pinnedClips.contains(last)) clipboardHistory.removeAt(clipboardHistory.lastIndex) else break
        }
        saveClipboardState()
        if (currentLayer == 4 && ::touchRoot.isInitialized) renderKeyboard()
    }
    private fun refreshCache() {
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        prefSoundEnabled = prefs.getBoolean("sound_enabled", true); prefSoundVol = prefs.getInt("sound_volume", 85) / 100f
        val dpVal = when (prefs.getInt("key_shape", 0)) { 1 -> 1; 2 -> 16; 3 -> 50; else -> 5 }
        cachedRadiusPx = dp(dpVal).toFloat()
        cachedKeyHeightDp = when (prefs.getInt("key_height", 1)) { 0 -> 41; 2 -> 53; else -> 46 }
        cachedThemeMode = prefs.getInt("theme_mode", 0)
        cachedKeyAlpha = prefs.getInt("key_alpha", 85)
        cachedNeonBorder = prefs.getBoolean("neon_border", false)
        cachedCustomBg = prefs.getString("custom_bg_hex", "#121212") ?: "#121212"
        cachedCustomKey = prefs.getString("custom_key_hex", "#262626") ?: "#262626"
        cachedCustomAccent = prefs.getString("custom_accent_hex", "#00E5FF") ?: "#00E5FF"
    }
    private fun reloadSounds() {
        val customAudio = File(filesDir, "custom_click.audio")
        if (customAudio.exists()) {
            if (loadedCustomAudioTime != customAudio.lastModified()) {
                clickSoundId = soundPool.load(customAudio.absolutePath, 1); spaceSoundId = clickSoundId; deleteSoundId = clickSoundId; loadedCustomAudioTime = customAudio.lastModified()
            }
        } else if (loadedCustomAudioTime != 0L) {
            clickSoundId = soundPool.load(this, R.raw.key_click, 1)
            spaceSoundId = try { soundPool.load(this, R.raw.key_space, 1) } catch (_: Exception) { clickSoundId }
            deleteSoundId = try { soundPool.load(this, R.raw.key_delete, 1) } catch (_: Exception) { clickSoundId }
            loadedCustomAudioTime = 0L
        }
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting); refreshCache(); reloadSounds()
        (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.let { captureCurrentClip(it) }
        if (::touchRoot.isInitialized) { if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); renderKeyboard() }
    }
    override fun onWindowShown() {
        super.onWindowShown()
        activePalette?.let { p -> syncSystemNavigationBar(Color.parseColor(p.bgRoot), p.bgRoot != "#D1D5DB" && p.bgRoot != "#F9D5E5" && p.bgRoot != "#D8F3DC") }
    }
    private var lastNavColor = 0
    private fun syncSystemNavigationBar(bgColor: Int, isDark: Boolean) {
        if (bgColor == lastNavColor) return
        lastNavColor = bgColor
        val win = window?.window ?: return
        win.navigationBarColor = bgColor
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) win.isNavigationBarContrastEnforced = false
        val decor = win.decorView
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            decor.windowInsetsController?.setSystemBarsAppearance(if (isDark) 0 else mask, mask)
        } else {
            @Suppress("DEPRECATION")
            var flags = decor.systemUiVisibility
            @Suppress("DEPRECATION")
            flags = if (isDark) flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv() else flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            decor.systemUiVisibility = flags
        }
    }
    override fun onCreateInputView(): View {
        frameWrapper = FrameLayout(this)
        touchRoot = MultiTouchRootLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(3), dp(4), dp(3), dp(8)) }
        overlayLayer = FrameLayout(this).apply { isClickable = false; isFocusable = false }
        frameWrapper.addView(touchRoot, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        frameWrapper.addView(overlayLayer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        renderKeyboard()
        return frameWrapper
    }
    inner class MultiTouchRootLayout(context: Context) : LinearLayout(context) {
        private val activePointers = mutableMapOf<Int, KeyActionHandler>()
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            val act = ev.actionMasked
            if (act == MotionEvent.ACTION_DOWN) {
                if (overlayLayer.childCount > 0) {
                    val hitOverlay = findKeyAt(overlayLayer, ev.getX(0), ev.getY(0))
                    if (hitOverlay != null) {
                        (hitOverlay.tag as? KeyActionHandler)?.onPointerDown(hitOverlay, ev.getRawX(0))
                        return true
                    }
                    overlayLayer.removeAllViews()
                }
                if ((currentLayer == 3 || currentLayer == 4) && findKeyAt(this, ev.getX(0), ev.getY(0)) == null) return false
                return true
            }
            return true
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val action = event.actionMasked; val index = event.actionIndex; val pointerId = event.getPointerId(index)
            when (action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val target = findKeyAt(this, event.getX(index), event.getY(index))
                    val handler = target?.tag as? KeyActionHandler
                    if (handler != null) { activePointers[pointerId] = handler; handler.onPointerDown(target, event.getRawX(index)) }
                }
                MotionEvent.ACTION_MOVE -> { for (i in 0 until event.pointerCount) activePointers[event.getPointerId(i)]?.onPointerMove(event.getRawX(i)) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> activePointers.remove(pointerId)?.onPointerUp(false)
                MotionEvent.ACTION_CANCEL -> { activePointers.values.forEach { it.onPointerUp(true) }; activePointers.clear() }
            }
            return true
        }
        private fun findKeyAt(parent: ViewGroup, x: Float, y: Float): View? {
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                if (child.visibility != View.VISIBLE) continue
                if (x >= child.left && x <= child.right && y >= child.top && y <= child.bottom) {
                    if (child is ViewGroup) {
                        val found = findKeyAt(child, x - child.left + child.scrollX, y - child.top + child.scrollY)
                        if (found != null) return found
                    }
                    if (child.tag is KeyActionHandler) return child
                }
            }
            return null
        }
    }
    interface KeyActionHandler { fun onPointerDown(view: View, rawX: Float); fun onPointerMove(rawX: Float); fun onPointerUp(cancelled: Boolean) }
    private fun getActivePalette(): Triple<ThemePalette, Boolean, Int> {
        val mode = cachedThemeMode; val alphaPct = cachedKeyAlpha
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
            7 -> Triple(ThemePalette("#000000", "#141414", "#000000", "#262626", "#0D0D0D", "#1F1F1F", "#FFFFFF", "#00E5FF", "#000000"), true, 100)
            8 -> Triple(ThemePalette("#0A1F18", "#14382C", "#05120E", "#1E5240", "#0F2B22", "#184234", "#E8F5E9", "#00E676", "#0A1F18"), true, 100)
            9 -> Triple(ThemePalette("#24120B", "#3D1F14", "#140905", "#592E1E", "#2E170F", "#472417", "#FFF3E0", "#FF7043", "#24120B"), true, 100)
            10 -> Triple(ThemePalette("#141416", "#232329", "#09090A", "#35353D", "#1B1B20", "#292930", "#F5F5F7", "#FF1744", "#FFFFFF"), true, 100)
            11 -> Triple(ThemePalette("#D8F3DC", "#FFFFFF", "#95D5B2", "#E8F8EC", "#B7E4C7", "#95D5B2", "#1B4332", "#2D6A4F", "#FFFFFF"), false, 100)
            12 -> Triple(ThemePalette("#12110E", "#24211B", "#080705", "#383329", "#1B1814", "#2B2720", "#FFF8E7", "#FFD54F", "#12110E"), true, 100)
            13 -> Triple(ThemePalette(cachedCustomBg, cachedCustomKey, "#000000", cachedCustomKey, cachedCustomKey, cachedCustomAccent, "#FFFFFF", cachedCustomAccent, "#000000"), true, 100)
            else -> Triple(if (systemDark) iosDark else iosLight, systemDark, 100)
        }
    }
    private fun applyAlpha(hex: String, alphaPct: Int): Int {
        val c = Color.parseColor(hex)
        return if (alphaPct >= 100) c else Color.argb((255 * (alphaPct / 100f)).toInt().coerceIn(45, 255), Color.red(c), Color.green(c), Color.blue(c))
    }
    private fun getKeyHeightDp(): Int = cachedKeyHeightDp
    private fun updateShiftFast() {
        val p = activePalette ?: return
        for (i in 0 until letterKeys.size) { val (tv, baseCh) = letterKeys[i]; tv.text = transformChar(if (isShift) baseCh.uppercaseChar() else baseCh) }
        shiftKeyView?.text = if (isShift) "\u2B06" else "\u21E7"
        shiftKeyView?.setTextColor(Color.parseColor(if (isShift) p.accent else p.textPrimary))
    }
    private fun renderUtilityStrip(palette: ThemePalette, keyAlpha: Int) {
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), 0, dp(2), dp(3)) }
        for ((icon, layerIdx) in listOf("\u2328" to 0, "\uD83D\uDE00" to 3, "\uD83D\uDCCB" to 4)) {
            val active = (currentLayer == layerIdx) || (layerIdx == 0 && (currentLayer == 1 || currentLayer == 2))
            val btn = TextView(this).apply {
                text = icon; textSize = 15f; gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply { setColor(if (active) Color.parseColor(palette.accent) else applyAlpha(palette.bgAction, keyAlpha)); cornerRadius = dp(12).toFloat() }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply { setMargins(dp(2), 0, dp(4), 0) }
            }
            btn.tag = object : KeyActionHandler {
                override fun onPointerDown(view: View, rawX: Float) { playSound(1); currentLayer = layerIdx; renderKeyboard() }
                override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {}
            }
            strip.addView(btn)
        }
        strip.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        val settingsBtn = TextView(this).apply {
            text = "\u2699"; textSize = 15f; gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply { setColor(applyAlpha(palette.bgAction, keyAlpha)); cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply { setMargins(dp(2), 0, dp(2), 0) }
        }
        settingsBtn.tag = object : KeyActionHandler {
            override fun onPointerDown(view: View, rawX: Float) {
                playSound(1); try { startActivity(Intent(this@CustomKeyboardService, SettingsActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) } catch (_: Exception) {}
            }
            override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {}
        }
        strip.addView(settingsBtn); touchRoot.addView(strip)
    }
    private fun renderKeyboard() {
        touchRoot.removeAllViews(); if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); letterKeys.clear()
        val (palette, isDark, keyAlpha) = getActivePalette(); activePalette = palette
        val bgFile = File(filesDir, "custom_bg.jpg")
        if (cachedThemeMode == 6 && bgFile.exists()) {
            val mod = bgFile.lastModified()
            if (cachedBgDrawable == null || cachedBgTime != mod) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val bmp = BitmapFactory.decodeFile(bgFile.absolutePath, opts)
                if (bmp != null) { cachedBgDrawable = BitmapDrawable(resources, bmp); cachedBgTime = mod }
            }
            if (cachedBgDrawable != null) touchRoot.background = cachedBgDrawable else touchRoot.setBackgroundColor(Color.parseColor(palette.bgRoot))
        } else touchRoot.setBackgroundColor(Color.parseColor(palette.bgRoot))
        syncSystemNavigationBar(Color.parseColor(palette.bgRoot), isDark)
        renderUtilityStrip(palette, keyAlpha)
        val kHeight = getKeyHeightDp()
        when (currentLayer) {
            0 -> renderLetters(palette, kHeight, isDark, keyAlpha)
            1 -> renderNumbers(palette, kHeight, keyAlpha)
            2 -> renderSymbols(palette, kHeight, keyAlpha)
            3 -> { renderEmojiPanel(palette, kHeight, keyAlpha); return }
            4 -> { renderClipboardPanel(palette, kHeight, keyAlpha); return }
        }
        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, 0) }
        bottomRow.addView(createInstantKey(if (currentLayer == 0) "?123" else "ABC", 1.35f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, keyAlpha, 1, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentLayer = if (currentLayer == 0) 1 else 0; renderKeyboard()
        }))
        val fontLabels = listOf(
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
        lateinit var fontBtn: TextView
        fontBtn = createInstantKey(fontLabels[currentFontMode], 1.15f, if (currentFontMode == 0) palette.bgAction else palette.accent, palette.bgKeyShadow, palette.bgActionPressed, if (currentFontMode == 0) palette.textPrimary else palette.accentText, 14f, kHeight, keyAlpha, 1, onDown = {
            showFontMenuOverlay(fontBtn, fontLabels, palette, isDark)
        })
        bottomRow.addView(fontBtn)
        val leftPunct = if (currentLayer == 2) "<" else ","
        bottomRow.addView(createInstantKey(leftPunct, 0.95f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 18f, kHeight, keyAlpha, 0, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(leftPunct, 1)
        }))
        bottomRow.addView(createGestureSpaceKey(palette, kHeight, keyAlpha))
        val rightPunct = if (currentLayer == 2) ">" else "."
        bottomRow.addView(createInstantKey(rightPunct, 0.95f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 18f, kHeight, keyAlpha, 0, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(rightPunct, 1)
        }))
        bottomRow.addView(createInstantKey("intro", 1.75f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, keyAlpha, 1, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }))
        touchRoot.addView(bottomRow)
    }

    private fun showFontMenuOverlay(anchor: View, labels: List<String>, palette: ThemePalette, isDark: Boolean) {
        if (overlayLayer.childCount > 0) {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews()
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
        for (rowIdx in labels.indices step 3) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 3) {
                val idx = rowIdx + c
                if (idx < labels.size) {
                    val isSel = (idx == currentFontMode)
                    val item = TextView(this).apply {
                        text = labels[idx]
                        textSize = 17f
                        gravity = Gravity.CENTER
                        setPadding(dp(14), dp(8), dp(14), dp(8))
                        setTextColor(Color.parseColor(if (isSel) palette.accentText else palette.textPrimary))
                        background = GradientDrawable().apply {
                            setColor(if (isSel) Color.parseColor(palette.accent) else Color.parseColor(if (isDark) "#3A3A3C" else "#F2F2F7"))
                            cornerRadius = dp(9).toFloat()
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(64), dp(40)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
                    }
                    item.tag = object : KeyActionHandler {
                        override fun onPointerDown(view: View, rawX: Float) {
                            playSound(1)
                            currentFontMode = idx
                            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews()
                            renderKeyboard()
                        }
                        override fun onPointerMove(rawX: Float) {}
                        override fun onPointerUp(cancelled: Boolean) {}
                    }
                    row.addView(item)
                }
            }
            box.addView(row)
        }
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val totalW = touchRoot.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val rowView = anchor.parent as? View
        val leftX = (anchor.left + (anchor.width - box.measuredWidth) / 2).coerceIn(dp(6), (totalW - box.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        val topY = ((rowView?.top ?: 0) - box.measuredHeight - dp(4)).coerceAtLeast(dp(4))
        overlayLayer.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = leftX; topMargin = topY
        })
    }

    private fun createGestureSpaceKey(palette: ThemePalette, kHeight: Int, alphaPct: Int): TextView {
        val tv = buildBaseTextView("espacio", 4.5f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 15f, kHeight, alphaPct)
        val handler = mainHandler
        val stepPx = dp(11).toFloat(); var startX = 0f; var lastStepX = 0f; var movedCursor = false; var pickerShown = false
        val pickerTask = Runnable { if (!movedCursor) { pickerShown = true; try { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } catch (_: Exception) {} } }
        tv.tag = object : KeyActionHandler {
            override fun onPointerDown(view: View, rawX: Float) { if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); view.isPressed = true; startX = rawX; lastStepX = rawX; movedCursor = false; pickerShown = false; handler.postDelayed(pickerTask, 450) }
            override fun onPointerMove(rawX: Float) {
                if (!movedCursor && abs(rawX - startX) > stepPx * 1.3f) { movedCursor = true; handler.removeCallbacks(pickerTask); tv.text = "<  cursor  >" }
                if (movedCursor) {
                    val steps = ((rawX - lastStepX) / stepPx).toInt()
                    if (steps != 0) { lastStepX += steps * stepPx; val kc = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT; repeat(abs(steps)) { sendDownUpKeyEvents(kc) } }
                }
            }
            override fun onPointerUp(cancelled: Boolean) { tv.isPressed = false; handler.removeCallbacks(pickerTask); tv.text = "espacio"; if (!cancelled && !movedCursor && !pickerShown) { playSound(1); currentInputConnection?.commitText(" ", 1) } }
        }
        return tv
    }
    private fun renderEmojiPanel(palette: ThemePalette, kHeight: Int, keyAlpha: Int) {
        val panelHeight = dp(kHeight * 3 + 24)
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(dp(2), dp(2), dp(2), dp(4)) }
        emojiCategories.forEachIndexed { idx, (icon, _) ->
            val tab = TextView(this).apply {
                text = icon; textSize = 18f; gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(if (idx == currentEmojiCat) Color.parseColor(palette.accent) else Color.TRANSPARENT); cornerRadius = dp(10).toFloat() }
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            }
            tab.tag = object : KeyActionHandler { override fun onPointerDown(view: View, rawX: Float) { playSound(0); currentEmojiCat = idx; renderKeyboard() }; override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {} }
            catRow.addView(tab)
        }
        touchRoot.addView(catRow)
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
        val gridContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(4)) }
        val emojis = emojiCategories[currentEmojiCat].second
        for (rowIdx in emojis.indices step 8) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 8) {
                val eIdx = rowIdx + c
                if (eIdx < emojis.size) {
                    val em = emojis[eIdx]
                    val cell = TextView(this).apply { text = em; textSize = 24f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f) }
                    cell.tag = object : KeyActionHandler { override fun onPointerDown(view: View, rawX: Float) { playSound(0); currentInputConnection?.commitText(em, 1) }; override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {} }
                    row.addView(cell)
                } else row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f) })
            }
            gridContainer.addView(row)
        }
        scroll.addView(gridContainer); touchRoot.addView(scroll)
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
        bottom.addView(createInstantKey("ABC", 2.0f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 15f, kHeight, keyAlpha, 1, onDown = { currentLayer = 0; renderKeyboard() }))
        bottom.addView(createGestureSpaceKey(palette, kHeight, keyAlpha))
        bottom.addView(createBackspaceKey(palette, kHeight, keyAlpha))
        touchRoot.addView(bottom)
    }
    private fun renderClipboardPanel(palette: ThemePalette, kHeight: Int, keyAlpha: Int) {
        val panelHeight = dp(kHeight * 3 + 30)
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
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(4)) }
        val ordered = clipboardHistory.sortedByDescending { pinnedClips.contains(it) }
        if (ordered.isEmpty()) {
            listLayout.addView(TextView(this).apply { text = "Historial vacio. Copia cualquier texto para verlo aqui."; textSize = 14f; gravity = Gravity.CENTER; setTextColor(Color.parseColor(palette.textPrimary)); setPadding(dp(12), dp(36), dp(12), dp(36)) })
        } else {
            for (clip in ordered) {
                val isPinned = pinnedClips.contains(clip)
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(8), dp(8), dp(8))
                    background = GradientDrawable().apply { setColor(applyAlpha(palette.bgKey, keyAlpha)); cornerRadius = dp(10).toFloat(); if (isPinned) setStroke(dp(1), Color.parseColor(palette.accent)) }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(3), 0, dp(3)) }
                }
                val tvText = TextView(this).apply { text = (if (isPinned) "\uD83D\uDCCC " else "") + clip; maxLines = 2; textSize = 14f; setTextColor(Color.parseColor(palette.textPrimary)); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                tvText.tag = object : KeyActionHandler { override fun onPointerDown(view: View, rawX: Float) { playSound(0); currentInputConnection?.commitText(clip, 1) }; override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {} }
                val pinBtn = TextView(this).apply { text = if (isPinned) "\u2605" else "\u2606"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Color.parseColor(if (isPinned) palette.accent else palette.textPrimary)); setPadding(dp(10), dp(4), dp(10), dp(4)) }
                pinBtn.tag = object : KeyActionHandler { override fun onPointerDown(view: View, rawX: Float) { playSound(1); if (pinnedClips.contains(clip)) pinnedClips.remove(clip) else pinnedClips.add(clip); saveClipboardState(); renderKeyboard() }; override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) {} }
                card.addView(tvText); card.addView(pinBtn); listLayout.addView(card)
            }
        }
        scroll.addView(listLayout); touchRoot.addView(scroll)
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
        bottom.addView(createInstantKey("ABC", 2.0f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 15f, kHeight, keyAlpha, 1, onDown = { currentLayer = 0; renderKeyboard() }))
        bottom.addView(createInstantKey("Limpiar no fijados", 4.5f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 14f, kHeight, keyAlpha, 1, onDown = { clipboardHistory.retainAll { pinnedClips.contains(it) }; saveClipboardState(); renderKeyboard() }))
        bottom.addView(createBackspaceKey(palette, kHeight, keyAlpha))
        touchRoot.addView(bottom)
    }
    private fun renderLetters(palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        for (row in listOf("qwertyuiop", "asdfghjklñ")) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in row) addLetterKey(rowLayout, ch, palette, kHeight, isDark, alphaPct)
            touchRoot.addView(rowLayout)
        }
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sBtn = createInstantKey(if (isShift) "\u2B06" else "\u21E7", 1.4f, if (isShift) palette.bgKey else palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, if (isShift) palette.accent else palette.textPrimary, 18f, kHeight, alphaPct, 1, onDown = { isShift = !isShift; updateShiftFast() })
        shiftKeyView = sBtn; row3.addView(sBtn)
        for (ch in "zxcvbnm") addLetterKey(row3, ch, palette, kHeight, isDark, alphaPct)
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        touchRoot.addView(row3)
    }
    private fun addLetterKey(parent: LinearLayout, baseCh: Char, palette: ThemePalette, kHeight: Int, isDark: Boolean, alphaPct: Int) {
        val tvKey = buildBaseTextView(transformChar(if (isShift) baseCh.uppercaseChar() else baseCh), 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct)
        letterKeys.add(Pair(tvKey, baseCh))
        val handler = mainHandler
        var popupActive = false; var selectedIdx = 0; var styledOptions: List<String> = emptyList(); var pillViews: List<TextView> = emptyList(); var committedLen = 0
        val longPressTask = Runnable {
            val rawAlts = longPressMap[baseCh]
            if (!rawAlts.isNullOrEmpty()) {
                popupActive = true; selectedIdx = 0
                styledOptions = rawAlts.map { s -> if (s.length == 1) transformChar(if (isShift && s[0].isLetter()) s[0].uppercaseChar() else s[0]) else s }
                pillViews = showAlternativesOverlay(tvKey, styledOptions, palette, isDark)
            }
        }
        tvKey.tag = object : KeyActionHandler {
            override fun onPointerDown(view: View, rawX: Float) {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); popupActive = false; view.isPressed = true; playSound(0)
                val styledCh = transformChar(if (isShift) baseCh.uppercaseChar() else baseCh)
                currentInputConnection?.commitText(styledCh, 1); committedLen = styledCh.length
                if (isShift) { isShift = false; updateShiftFast() }
                if (longPressMap.containsKey(baseCh)) handler.postDelayed(longPressTask, 260)
            }
            override fun onPointerMove(rawX: Float) {
                if (popupActive && pillViews.isNotEmpty()) {
                    var newIdx = selectedIdx; val loc = IntArray(2)
                    for (i in pillViews.indices) { pillViews[i].getLocationOnScreen(loc); if (rawX >= loc[0] && rawX <= loc[0] + pillViews[i].width) { newIdx = i; break } }
                    val firstLoc = IntArray(2).also { pillViews.first().getLocationOnScreen(it) }
                    val lastLoc = IntArray(2).also { pillViews.last().getLocationOnScreen(it) }
                    if (rawX < firstLoc[0]) newIdx = 0
                    if (rawX > lastLoc[0] + pillViews.last().width) newIdx = pillViews.size - 1
                    if (newIdx != selectedIdx) {
                        selectedIdx = newIdx
                        for (i in pillViews.indices) {
                            val tv = pillViews[i]; val isSel = (i == selectedIdx)
                            tv.setTextColor(Color.parseColor(if (isSel) palette.accentText else palette.textPrimary))
                            tv.background = GradientDrawable().apply { setColor(if (isSel) Color.parseColor(palette.accent) else Color.TRANSPARENT); cornerRadius = dp(8).toFloat() }
                        }
                    }
                }
            }
            override fun onPointerUp(cancelled: Boolean) {
                tvKey.isPressed = false; handler.removeCallbacks(longPressTask)
                if (popupActive) { if (!cancelled && styledOptions.isNotEmpty()) { currentInputConnection?.deleteSurroundingText(committedLen, 0); currentInputConnection?.commitText(styledOptions[selectedIdx], 1) }; if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); popupActive = false }
            }
        }
        parent.addView(tvKey)
    }
    private fun showAlternativesOverlay(anchor: View, options: List<String>, palette: ThemePalette, isDark: Boolean): List<TextView> {
        if (overlayLayer.childCount > 0) overlayLayer.removeAllViews()
        val listViews = mutableListOf<TextView>()
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(6), dp(5), dp(6), dp(5)); elevation = dp(8).toFloat(); background = GradientDrawable().apply { setColor(Color.parseColor(if (isDark) "#2C2C2E" else "#FFFFFF")); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.parseColor(if (isDark) "#545458" else "#C7C7CC")) } }
        for (i in options.indices) {
            val tv = TextView(this).apply { text = options[i]; textSize = 22f; gravity = Gravity.CENTER; setPadding(dp(12), dp(5), dp(12), dp(5)); setTextColor(Color.parseColor(if (i == 0) palette.accentText else palette.textPrimary)); background = GradientDrawable().apply { setColor(if (i == 0) Color.parseColor(palette.accent) else Color.TRANSPARENT); cornerRadius = dp(8).toFloat() } }
            listViews.add(tv); strip.addView(tv)
        }
        strip.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val totalW = touchRoot.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val leftX = (anchor.left + (anchor.width - strip.measuredWidth) / 2).coerceIn(dp(6), (totalW - strip.measuredWidth - dp(6)).coerceAtLeast(dp(6)))
        val topY = (((anchor.parent as? View)?.top ?: 0) - strip.measuredHeight - dp(2)).coerceAtLeast(dp(2))
        overlayLayer.addView(strip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = leftX; topMargin = topY })
        return listViews
    }
    private fun renderNumbers(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val r1 = listOf("1","2","3","4","5","6","7","8","9","0")
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (sym in r1) {
            val disp = transformChar(sym[0])
            row1.addView(createInstantKey(disp, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(transformChar(sym[0]), 1)
            }))
        }
        touchRoot.addView(row1)

        val r2 = listOf("@","#","$","_","&","-","+","(",")","/")
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (sym in r2) {
            row2.addView(createInstantKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(sym, 1)
            }))
        }
        touchRoot.addView(row2)

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createInstantKey("=\\<", 1.4f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct, 1, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentLayer = 2; renderKeyboard()
        }))
        for (sym in listOf("*","\"","'",":",";","!","?")) {
            row3.addView(createInstantKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 21f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(sym, 1)
            }))
        }
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        touchRoot.addView(row3)
    }

    private fun renderSymbols(palette: ThemePalette, kHeight: Int, alphaPct: Int) {
        val r1 = listOf("~","`","|","\u2022","\u221A","\u03C0","\u00F7","\u00D7","\u00A7","\u0394")
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (sym in r1) {
            row1.addView(createInstantKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(sym, 1)
            }))
        }
        touchRoot.addView(row1)

        val r2 = listOf("\u00A3","\u00A2","\u20AC","\u00A5","^","\u00B0","=","{","}","\\")
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (sym in r2) {
            row2.addView(createInstantKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(sym, 1)
            }))
        }
        touchRoot.addView(row2)

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(createInstantKey("?123", 1.4f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 14f, kHeight, alphaPct, 1, onDown = {
            if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentLayer = 1; renderKeyboard()
        }))
        for (sym in listOf("%","\u00A9","\u00AE","\u2122","\u2713","[","]")) {
            row3.addView(createInstantKey(sym, 1f, palette.bgKey, palette.bgKeyShadow, palette.bgKeyPressed, palette.textPrimary, 20f, kHeight, alphaPct, 0, onDown = {
                if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); currentInputConnection?.commitText(sym, 1)
            }))
        }
        row3.addView(createBackspaceKey(palette, kHeight, alphaPct))
        touchRoot.addView(row3)
    }

    private fun createBackspaceKey(palette: ThemePalette, kHeight: Int, alphaPct: Int): TextView {
        val tv = buildBaseTextView("\u232B", 1.4f, palette.bgAction, palette.bgKeyShadow, palette.bgActionPressed, palette.textPrimary, 18f, kHeight, alphaPct)
        val handler = mainHandler
        val wordStepPx = dp(24).toFloat(); var startX = 0f; var lastWordX = 0f; var swipeDeleting = false
        val deleteLoop = object : Runnable { override fun run() { if (!swipeDeleting) { performDelete(); handler.postDelayed(this, 55) } } }
        tv.tag = object : KeyActionHandler {
            override fun onPointerDown(view: View, rawX: Float) { if (overlayLayer.childCount > 0) overlayLayer.removeAllViews(); view.isPressed = true; startX = rawX; lastWordX = rawX; swipeDeleting = false; playSound(2); performDelete(); handler.postDelayed(deleteLoop, 320) }
            override fun onPointerMove(rawX: Float) {
                if (!swipeDeleting && (startX - rawX) > wordStepPx) { swipeDeleting = true; handler.removeCallbacks(deleteLoop); lastWordX = rawX; performDeleteWord() }
                else if (swipeDeleting && (lastWordX - rawX) >= wordStepPx) { lastWordX = rawX; playSound(2); performDeleteWord() }
            }
            override fun onPointerUp(cancelled: Boolean) { tv.isPressed = false; swipeDeleting = false; handler.removeCallbacks(deleteLoop) }
        }
        return tv
    }
    private fun performDeleteWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var idx = before.length - 1
        while (idx >= 0 && before[idx].isWhitespace()) idx--
        while (idx >= 0 && !before[idx].isWhitespace()) idx--
        val delCount = before.length - 1 - idx
        if (delCount > 0) ic.deleteSurroundingText(delCount, 0)
    }
    private fun performDelete() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(4, 0)
        var deleteLen = 1
        if (!before.isNullOrEmpty()) {
            var idx = before.length - 1; var count = 0
            if (Character.getType(before[idx]) == Character.NON_SPACING_MARK.toInt() && idx > 0) { count++; idx-- }
            if (idx >= 1 && Character.isLowSurrogate(before[idx]) && Character.isHighSurrogate(before[idx - 1])) count += 2 else count += 1
            deleteLen = count
        }
        ic.deleteSurroundingText(deleteLen, 0)
    }
    private fun createInstantKey(label: CharSequence, weight: Float, bgHex: String, shadowHex: String, pressedHex: String, textColorHex: String, textSizeSp: Float, heightDp: Int, alphaPct: Int, soundType: Int, onDown: () -> Unit, onLong: (() -> Unit)? = null): TextView {
        val tv = buildBaseTextView(label, weight, bgHex, shadowHex, pressedHex, textColorHex, textSizeSp, heightDp, alphaPct)
        val handler = mainHandler; var longTriggered = false
        val lpTask = Runnable { longTriggered = true; onLong?.invoke() }
        tv.tag = object : KeyActionHandler {
            override fun onPointerDown(view: View, rawX: Float) { longTriggered = false; view.isPressed = true; playSound(soundType); if (onLong != null) handler.postDelayed(lpTask, 350) else onDown() }
            override fun onPointerMove(rawX: Float) {}; override fun onPointerUp(cancelled: Boolean) { tv.isPressed = false; handler.removeCallbacks(lpTask); if (onLong != null && !longTriggered && !cancelled) onDown() }
        }
        return tv
    }
    private fun buildBaseTextView(label: CharSequence, weight: Float, bgHex: String, shadowHex: String, pressedHex: String, textColorHex: String, textSizeSp: Float, heightDp: Int, alphaPct: Int): TextView {
        val strokeColor = if (cachedNeonBorder) activePalette?.let { Color.parseColor(it.accent) } ?: 0 else 0
        val normGd = GradientDrawable().apply {
            setColor(applyAlpha(bgHex, alphaPct))
            cornerRadius = cachedRadiusPx
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }
        val pressGd = GradientDrawable().apply {
            setColor(applyAlpha(pressedHex, alphaPct))
            cornerRadius = cachedRadiusPx
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressGd)
            addState(intArrayOf(), normGd)
        }
        return TextView(this).apply {
            text = label; textSize = textSizeSp; typeface = Typeface.SANS_SERIF
            setTextColor(Color.parseColor(textColorHex)); background = states
            gravity = Gravity.CENTER; includeFontPadding = false; isSoundEffectsEnabled = false
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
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
        if (sid != 0) {
            val vol = prefSoundVol
            val prio = when (type) { 2 -> 4; 1 -> 3; else -> 2 }
            audioHandler.post { soundPool.play(sid, vol, vol, prio, 0, 1.0f) }
        }
    }
    private fun transformChar(c: Char): String = when (currentFontMode) {
        1 -> boldMap[c] ?: c.toString()
        2 -> scriptMap[c] ?: c.toString()
        3 -> monoMap[c] ?: c.toString()
        4 -> doubleMap[c] ?: c.toString()
        5 -> frakturMap[c] ?: c.toString()
        6 -> sansBoldMap[c] ?: c.toString()
        7 -> sansItalicMap[c] ?: c.toString()
        8 -> circledMap[c] ?: c.toString()
        else -> c.toString()
    }
    override fun onFinishInputView(finishingInput: Boolean) {
        mainHandler.removeCallbacksAndMessages(null)
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() { (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.let { cm -> clipListener?.let { cm.removePrimaryClipChangedListener(it) } }; audioThread.quitSafely(); soundPool.release(); super.onDestroy() }
}
