package com.custom.teclado

import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

class CustomKeyboardService : InputMethodService() {
    private lateinit var soundPool: SoundPool
    private var clickSoundId: Int = 0
    private var currentFontMode = 0
    private var isShift = false
    private val keyButtons = mutableListOf<Button>()

    private val boldMap = mapOf(
        'a' to "𝐚", 'b' to "𝐛", 'c' to "𝐜", 'd' to "𝐝", 'e' to "𝐞", 'f' to "𝐟", 'g' to "𝐠", 'h' to "𝐡", 'i' to "𝐢", 'j' to "𝐣", 'k' to "𝐤", 'l' to "𝐥", 'm' to "𝐦",
        'n' to "𝐧", 'o' to "𝐨", 'p' to "𝐩", 'q' to "𝐪", 'r' to "𝐫", 's' to "𝐬", 't' to "𝐭", 'u' to "𝐮", 'v' to "𝐯", 'w' to "𝐰", 'x' to "𝐱", 'y' to "𝐲", 'z' to "𝐳",
        'A' to "𝐀", 'B' to "𝐁", 'C' to "𝐂", 'D' to "𝐃", 'E' to "𝐄", 'F' to "𝐅", 'G' to "𝐆", 'H' to "𝐇", 'I' to "𝐈", 'J' to "𝐉", 'K' to "𝐊", 'L' to "𝐋", 'M' to "𝐌",
        'N' to "𝐍", 'O' to "𝐎", 'P' to "𝐏", 'Q' to "𝐐", 'R' to "𝐑", 'S' to "𝐒", 'T' to "𝐓", 'U' to "𝐔", 'V' to "𝐕", 'W' to "𝐖", 'X' to "𝐗", 'Y' to "𝐘", 'Z' to "𝐙"
    )
    private val scriptMap = mapOf(
        'a' to "𝒶", 'b' to "𝒷", 'c' to "𝒸", 'd' to "𝒹", 'e' to "ℯ", 'f' to "𝒻", 'g' to "ℊ", 'h' to "𝒽", 'i' to "𝒾", 'j' to "𝒿", 'k' to "𝓀", 'l' to "𝓁", 'm' to "𝓂",
        'n' to "𝓃", 'o' to "ℴ", 'p' to "𝓅", 'q' to "𝓆", 'r' to "𝓇", 's' to "𝓈", 't' to "𝓉", 'u' to "𝓊", 'v' to "𝓋", 'w' to "𝓌", 'x' to "𝓍", 'y' to "𝓎", 'z' to "𝓏",
        'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ", 'G' to "𝒢", 'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ", 'M' to "ℳ",
        'N' to "𝒩", 'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ", 'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰", 'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳", 'Y' to "𝒴", 'Z' to "𝒵"
    )
    private val monoMap = mapOf(
        'a' to "𝚊", 'b' to "𝚋", 'c' to "𝚌", 'd' to "𝚍", 'e' to "𝚎", 'f' to "𝚏", 'g' to "𝚐", 'h' to "𝚑", 'i' to "𝚒", 'j' to "𝚓", 'k' to "𝚔", 'l' to "𝚕", 'm' to "𝚖",
        'n' to "𝚗", 'o' to "𝚘", 'p' to "𝚙", 'q' to "𝚚", 'r' to "𝚛", 's' to "𝚜", 't' to "𝚝", 'u' to "𝚞", 'v' to "𝚟", 'w' to "𝚠", 'x' to "𝚡", 'y' to "𝚢", 'z' to "𝚣",
        'A' to "𝙰", 'B' to "𝙱", 'C' to "𝙲", 'D' to "𝙳", 'E' to "𝙴", 'F' to "𝙵", 'G' to "𝙶", 'H' to "𝙷", 'I' to "𝙸", 'J' to "𝙹", 'K' to "𝙺", 'L' to "𝙻", 'M' to "𝙼",
        'N' to "𝙽", 'O' to "𝙾", 'P' to "𝙿", 'Q' to "𝚀", 'R' to "𝚁", 'S' to "𝚂", 'T' to "𝚃", 'U' to "𝚄", 'V' to "𝚅", 'W' to "𝚆", 'X' to "𝚇", 'Y' to "𝚈", 'Z' to "𝚉"
    )

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        clickSoundId = soundPool.load(this, R.raw.key_click, 1)
    }

    override fun onCreateInputView(): View {
        keyButtons.clear()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 12, 8, 16)
            setBackgroundColor(0xFFD1D5DB.toInt())
        }
        val fontBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Normal", "𝐍𝐞𝐠𝐫𝐢𝐭𝐚", "𝒞𝓊𝓇𝓈𝒾𝓋𝒶", "𝙼𝚘𝚗𝚘").forEachIndexed { idx, label ->
            fontBar.addView(Button(this).apply {
                text = label
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { currentFontMode = idx }
            })
        }
        root.addView(fontBar)

        val rows = listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (ch in row) {
                val btn = Button(this).apply {
                    text = ch.toString()
                    isAllCaps = false
                    setPadding(0, 8, 0, 8)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        playClick()
                        val rawChar = if (isShift) ch.uppercaseChar() else ch
                        currentInputConnection?.commitText(transformChar(rawChar), 1)
                        if (isShift) { isShift = false; updateKeyLabels() }
                    }
                }
                keyButtons.add(btn)
                rowLayout.addView(btn)
            }
            root.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bottomRow.addView(Button(this).apply {
            text = "⇧"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { playClick(); isShift = !isShift; updateKeyLabels() }
        })
        bottomRow.addView(Button(this).apply {
            text = "Espacio"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f)
            setOnClickListener { playClick(); currentInputConnection?.commitText(" ", 1) }
        })
        bottomRow.addView(Button(this).apply {
            text = "⌫"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { playClick(); currentInputConnection?.deleteSurroundingText(1, 0) }
        })
        root.addView(bottomRow)
        return root
    }

    private fun updateKeyLabels() {
        keyButtons.forEach { btn ->
            val t = btn.text.toString()
            btn.text = if (isShift) t.uppercase() else t.lowercase()
        }
    }

    private fun playClick() {
        if (clickSoundId != 0) soundPool.play(clickSoundId, 1f, 1f, 1, 0, 1f)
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
