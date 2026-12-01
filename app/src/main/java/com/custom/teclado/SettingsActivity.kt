package com.custom.teclado

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : AppCompatActivity() {
    private val PICK_IMAGE_REQ = 101
    private val PICK_AUDIO_REQ = 102
    private lateinit var statusImageText: TextView
    private lateinit var statusAudioText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#F4F6F9")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }

        root.addView(TextView(this).apply {
            text = "Teclado Custom"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1A1C1E"))
        })
        root.addView(TextView(this).apply {
            text = "Personalización, formas, temas y sonido estilo iOS"
            textSize = 14f
            setTextColor(Color.parseColor("#5F6368"))
            setPadding(0, dp(2), 0, dp(18))
        })

        // Tarjeta 1: Activación
        val card1 = createCard()
        card1.addView(cardTitle("1. Activación rápida"))
        card1.addView(createPillButton("Activar en Ajustes de Android", "#1A73E8", "#FFFFFF") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        card1.addView(createPillButton("Seleccionar teclado activo", "#E8F0FE", "#1A73E8") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(card1)

        // Tarjeta 2: Temas y Galería
        val card2 = createCard()
        card2.addView(cardTitle("2. Apariencia y fondo"))
        val themeGroup = RadioGroup(this)
        val themes = listOf(
            "Automático (Gboard Claro/Oscuro)",
            "Blanco Clásico",
            "Negro OLED",
            "Azul Océano",
            "Rosa Pastel",
            "Morado Nocturno",
            "Foto de Galería"
        )
        val savedTheme = prefs.getInt("theme_mode", 0)
        themes.forEachIndexed { index, label ->
            themeGroup.addView(RadioButton(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.parseColor("#202124"))
                setPadding(dp(6), dp(8), 0, dp(8))
                id = 100 + index
                isChecked = (savedTheme == index)
            })
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("theme_mode", checkedId - 100).apply()
        }
        card2.addView(themeGroup)

        card2.addView(createPillButton("Elegir foto desde Galería", "#E8F0FE", "#1A73E8") {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            startActivityForResult(Intent.createChooser(intent, "Elige una imagen"), PICK_IMAGE_REQ)
        })
        statusImageText = TextView(this).apply {
            val hasBg = File(filesDir, "custom_bg.jpg").exists()
            text = if (hasBg) "Fondo: Imagen personalizada cargada" else "Fondo: Sin imagen seleccionada"
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
            setPadding(0, dp(4), 0, dp(12))
        }
        card2.addView(statusImageText)

        val alphaLabel = TextView(this).apply {
            text = "Opacidad de teclas sobre foto: ${prefs.getInt("key_alpha", 85)}%"
            textSize = 14f
            setTextColor(Color.parseColor("#202124"))
        }
        card2.addView(alphaLabel)
        card2.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("key_alpha", 85)
            setPadding(0, dp(8), 0, dp(8))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val safeP = p.coerceAtLeast(25)
                    alphaLabel.text = "Opacidad de teclas sobre foto: $safeP%"
                    prefs.edit().putInt("key_alpha", safeP).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        root.addView(card2)

        // Tarjeta 3: Forma de las teclas
        val cardShape = createCard()
        cardShape.addView(cardTitle("3. Forma de las teclas"))
        val shapeGroup = RadioGroup(this)
        val shapes = listOf(
            "Estándar (Gboard)",
            "Cuadradas",
            "Ovaladas (Cápsula)",
            "Redondas"
        )
        val savedShape = prefs.getInt("key_shape", 0)
        shapes.forEachIndexed { index, label ->
            shapeGroup.addView(RadioButton(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.parseColor("#202124"))
                setPadding(dp(6), dp(8), 0, dp(8))
                id = 300 + index
                isChecked = (savedShape == index)
            })
        }
        shapeGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("key_shape", checkedId - 300).apply()
        }
        cardShape.addView(shapeGroup)
        root.addView(cardShape)

        // Tarjeta 4: Sonido estilo iPhone
        val card3 = createCard()
        card3.addView(cardTitle("4. Sonido de teclas"))
        card3.addView(Switch(this).apply {
            text = "Sonido al escribir"
            textSize = 15f
            setTextColor(Color.parseColor("#202124"))
            isChecked = prefs.getBoolean("sound_enabled", true)
            setPadding(0, dp(4), 0, dp(12))
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("sound_enabled", isChecked).apply()
            }
        })

        val volLabel = TextView(this).apply {
            text = "Volumen: ${prefs.getInt("sound_volume", 85)}%"
            textSize = 14f
            setTextColor(Color.parseColor("#202124"))
        }
        card3.addView(volLabel)
        card3.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sound_volume", 85)
            setPadding(0, dp(8), 0, dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    volLabel.text = "Volumen: $p%"
                    prefs.edit().putInt("sound_volume", p).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        card3.addView(createPillButton("Cargar audio propio (.wav / .ogg)", "#E8F0FE", "#1A73E8") {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*" }
            startActivityForResult(Intent.createChooser(intent, "Elige sonido de tecla"), PICK_AUDIO_REQ)
        })
        statusAudioText = TextView(this).apply {
            val hasAudio = File(filesDir, "custom_click.audio").exists()
            text = if (hasAudio) "Audio: Archivo personalizado" else "Audio: Clic estilo iPhone integrado"
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
            setPadding(0, dp(4), 0, dp(8))
        }
        card3.addView(statusAudioText)

        card3.addView(createPillButton("Restaurar sonido integrado", "#F1F3F4", "#3C4043") {
            File(filesDir, "custom_click.audio").delete()
            statusAudioText.text = "Audio: Clic estilo iPhone integrado"
            Toast.makeText(this@SettingsActivity, "Sonido restaurado", Toast.LENGTH_SHORT).show()
        })
        root.addView(card3)

        // Tarjeta 5: Corrección y altura
        val card4 = createCard()
        card4.addView(cardTitle("5. Corrección y altura"))
        card4.addView(Switch(this).apply {
            text = "Barra de sugerencias ortográficas"
            textSize = 15f
            setTextColor(Color.parseColor("#202124"))
            isChecked = prefs.getBoolean("suggestions_enabled", true)
            setPadding(0, dp(4), 0, dp(10))
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("suggestions_enabled", isChecked).apply()
            }
        })
        card4.addView(Switch(this).apply {
            text = "Autocorregir al presionar Espacio"
            textSize = 15f
            setTextColor(Color.parseColor("#202124"))
            isChecked = prefs.getBoolean("auto_correct_space", false)
            setPadding(0, dp(4), 0, dp(14))
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("auto_correct_space", isChecked).apply()
            }
        })

        val heightGroup = RadioGroup(this)
        val heights = listOf("Compacta", "Normal (Gboard)", "Grande")
        val savedHeight = prefs.getInt("key_height", 1)
        heights.forEachIndexed { index, label ->
            heightGroup.addView(RadioButton(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.parseColor("#202124"))
                setPadding(dp(6), dp(6), 0, dp(6))
                id = 200 + index
                isChecked = (savedHeight == index)
            })
        }
        heightGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("key_height", checkedId - 200).apply()
        }
        card4.addView(heightGroup)
        root.addView(card4)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun createCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), Color.parseColor("#E0E4E8"))
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, dp(16))
        }
    }

    private fun cardTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 17f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1A73E8"))
        setPadding(0, 0, 0, dp(12))
    }

    private fun createPillButton(label: String, bgHex: String, textHex: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor(textHex))
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(24).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply {
            setMargins(0, dp(4), 0, dp(6))
        }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri: Uri = data.data!!
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (requestCode == PICK_IMAGE_REQ) {
            copyUriToInternalFile(uri, "custom_bg.jpg")
            prefs.edit().putInt("theme_mode", 6).apply()
            statusImageText.text = "Fondo: Imagen personalizada cargada"
            Toast.makeText(this, "Foto aplicada", Toast.LENGTH_SHORT).show()
        } else if (requestCode == PICK_AUDIO_REQ) {
            copyUriToInternalFile(uri, "custom_click.audio")
            statusAudioText.text = "Audio: Archivo personalizado"
            Toast.makeText(this, "Sonido actualizado", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUriToInternalFile(uri: Uri, filename: String) {
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(File(filesDir, filename)).use { output -> input.copyTo(output) }
        }
    }
}
