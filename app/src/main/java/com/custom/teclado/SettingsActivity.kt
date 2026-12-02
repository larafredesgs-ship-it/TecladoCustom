package com.custom.teclado

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.annotation.IdRes
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : Activity() {

    private val PICK_IMAGE = 101
    private val PICK_AUDIO = 102
    private lateinit var themeRadioGroup: RadioGroup
    private val themeIdByRadioButtonId = HashMap<Int, Int>()
    @IdRes
    private var customThemeRadioButtonId = View.NO_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#F2F2F7")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(32))
        }
        scroll.addView(root)

        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "LaraClicks - Personalizacion"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1C1C1E"))
            setPadding(0, 0, 0, dp(16))
        })

        val setupCard = createCard()
        setupCard.addView(sectionTitle("1. Activacion del Teclado"))
        setupCard.addView(actionButton("Activar en Ajustes del Sistema", "#007AFF") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        setupCard.addView(actionButton("Seleccionar LaraClicks como Principal", "#34C759") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        root.addView(setupCard)

        val themeCard = createCard()
        themeCard.addView(sectionTitle("2. Color y Estilo del Teclado"))
        themeCard.addView(TextView(this).apply {
            text = "Los temas translucidos afectan solo el fondo y las teclas del teclado; el texto de la aplicacion permanece nitido."
            textSize = 13f
            setTextColor(Color.parseColor("#3A3A3C"))
            setPadding(0, 0, 0, dp(8))
        })

        val themes = listOf(
            14 to "Cobalto & Plata (Combinado)",
            0 to "Automatico (Segun Sistema)",
            1 to "iOS Claro Clasico",
            2 to "iOS Oscuro Clasico",
            7 to "AMOLED Negro Puro + Cian",
            8 to "Verde Esmeralda Oscuro",
            9 to "Naranja Atardecer",
            10 to "Grafito & Rojo Carmesi",
            15 to "Dorado & Carbon",
            3 to "Azul Profundo",
            5 to "Morado Noche",
            17 to "Lavanda Clara",
            18 to "Cielo Claro",
            19 to "Arena Suave",
            20 to "Morado Medianoche",
            21 to "Azul Petroleo Oscuro",
            22 to "Bosque Nocturno",
            6 to "Imagen Personalizada de Galeria",
            16 to "Color Personalizado (Hex)"
        )

        val radioGroup = RadioGroup(this).also { themeRadioGroup = it }
        val currentMode = prefs.getInt("theme_mode", 0)
        for ((id, label) in themes) {
            val rb = RadioButton(this).apply {
                this.id = View.generateViewId()
                text = label
                setTextColor(Color.parseColor("#1C1C1E"))
                buttonTintList = ColorStateList.valueOf(Color.parseColor("#007AFF"))
                textSize = 15f
                setPadding(dp(8), dp(6), dp(8), dp(6))
            }
            themeIdByRadioButtonId[rb.id] = id
            if (id == 6) customThemeRadioButtonId = rb.id
            radioGroup.addView(rb)
            if (id == currentMode) radioGroup.check(rb.id)
        }
        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            themeIdByRadioButtonId[checkedId]?.let { themeId ->
                prefs.edit().putInt("theme_mode", themeId).apply()
            }
        }
        themeCard.addView(radioGroup)

        val neonSwitch = Switch(this).apply {
            text = "Borde neon iluminado en teclas"
            setTextColor(Color.parseColor("#1C1C1E"))
            textSize = 15f
            isChecked = prefs.getBoolean("neon_border", false)
            setPadding(0, dp(12), 0, dp(8))
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("neon_border", isChecked).apply()
            }
        }
        themeCard.addView(neonSwitch)

        themeCard.addView(TextView(this).apply {
            text = "Colores para modo 'Color Personalizado (Hex)':"
            setTextColor(Color.parseColor("#3A3A3C"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(4))
        })

        val etBg = hexInput("Fondo (ej. #121212)", prefs.getString("custom_bg_hex", "#121212") ?: "#121212")
        val etKey = hexInput("Teclas (ej. #262626)", prefs.getString("custom_key_hex", "#262626") ?: "#262626")
        val etAcc = hexInput("Acento / Neon (ej. #00E5FF)", prefs.getString("custom_accent_hex", "#00E5FF") ?: "#00E5FF")
        themeCard.addView(etBg)
        themeCard.addView(etKey)
        themeCard.addView(etAcc)

        themeCard.addView(actionButton("Guardar Colores Personalizados", "#5856D6") {
            val bg = sanitizeHex(etBg.text.toString(), "#121212")
            val ky = sanitizeHex(etKey.text.toString(), "#262626")
            val ac = sanitizeHex(etAcc.text.toString(), "#00E5FF")
            prefs.edit()
                .putString("custom_bg_hex", bg)
                .putString("custom_key_hex", ky)
                .putString("custom_accent_hex", ac)
                .putInt("theme_mode", 16)
                .apply()
            radioGroup.check(1016)
            Toast.makeText(this, "Colores aplicados", Toast.LENGTH_SHORT).show()
        })

        themeCard.addView(actionButton("Elegir Imagen de Fondo (Galeria)", "#FF9500") {
            val i = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
            startActivityForResult(i, PICK_IMAGE)
        })

        themeCard.addView(TextView(this).apply {
            text = "Transparencia de teclas sobre foto: ${prefs.getInt("key_alpha", 85)}%"
            setTextColor(Color.parseColor("#3A3A3C"))
            setPadding(0, dp(10), 0, dp(4))
        })
        val alphaSeek = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("key_alpha", 85)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    prefs.edit().putInt("key_alpha", p.coerceAtLeast(25)).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        themeCard.addView(alphaSeek)
        root.addView(themeCard)

        val shapeCard = createCard()
        shapeCard.addView(sectionTitle("3. Forma, Altura y Sonido"))

        val shapeSpinner = Spinner(this)
        val shapes = listOf(
            "Bordes Suaves (iOS)",
            "Rectangulares",
            "Muy Redondeados",
            "Capsula / Ovalados",
            "Sin forma (solo letras)"
        )
        shapeSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, shapes)
        shapeSpinner.setSelection(prefs.getInt("key_shape", 0))
        shapeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                prefs.edit().putInt("key_shape", pos).apply()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        shapeCard.addView(shapeSpinner)

        val heightSpinner = Spinner(this)
        val heights = listOf("Altura Compacta", "Altura Normal", "Altura Grande")
        heightSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, heights)
        heightSpinner.setSelection(prefs.getInt("key_height", 1))
        heightSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                prefs.edit().putInt("key_height", pos).apply()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        shapeCard.addView(heightSpinner)

        val soundSwitch = Switch(this).apply {
            text = "Sonido al pulsar teclas"
            setTextColor(Color.parseColor("#1C1C1E"))
            isChecked = prefs.getBoolean("sound_enabled", true)
            setPadding(0, dp(10), 0, dp(6))
            setOnCheckedChangeListener { _, isChecked -> prefs.edit().putBoolean("sound_enabled", isChecked).apply() }
        }
        shapeCard.addView(soundSwitch)

        val volSeek = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sound_volume", 85)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) { prefs.edit().putInt("sound_volume", p).apply() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        shapeCard.addView(volSeek)

        shapeCard.addView(actionButton("Subir Audio Personalizado (.mp3 / .ogg)", "#007AFF") {
            val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*" }
            startActivityForResult(i, PICK_AUDIO)
        })

        val vibSwitch = android.widget.Switch(this).apply {
            text = "Vibración al pulsar teclas"
            textSize = 15f
            isChecked = prefs.getBoolean("vibrate_enabled", true)
            setPadding(0, dp(14), 0, dp(6))
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("vibrate_enabled", checked).apply()
            }
        }
        shapeCard.addView(vibSwitch)

        val currentVibMs = prefs.getInt("vibrate_duration", 18).coerceIn(5, 60)
        val vibLabel = TextView(this).apply {
            text = "Intensidad de vibración: ${currentVibMs} ms"
            textSize = 14f
            setPadding(0, dp(4), 0, dp(4))
        }
        shapeCard.addView(vibLabel)

        val vibSeek = SeekBar(this).apply {
            max = 55
            progress = currentVibMs - 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val ms = p + 5
                    vibLabel.text = "Intensidad de vibración: ${ms} ms"
                    prefs.edit().putInt("vibrate_duration", ms).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val ms = (sb?.progress ?: 13) + 5
                    val vib = getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        val amp = ((ms / 60.0) * 255).toInt().coerceIn(30, 255)
                        vib?.vibrate(android.os.VibrationEffect.createOneShot(ms.toLong(), amp))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(ms.toLong())
                    }
                }
            })
        }
        shapeCard.addView(vibSeek)
        val numberRowSwitch = android.widget.Switch(this).apply {
            text = "Fila numérica en el teclado principal"
            textSize = 15f
            isChecked = prefs.getBoolean("number_row_enabled", true)
            setPadding(0, dp(14), 0, dp(6))
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("number_row_enabled", checked).apply()
            }
        }
        shapeCard.addView(numberRowSwitch)
        shapeCard.addView(TextView(this).apply {
            text = "Al desactivarla, los números siguen disponibles en el teclado de símbolos."
            textSize = 13f
            setTextColor(Color.parseColor("#3A3A3C"))
        })
        val predSwitch = android.widget.Switch(this).apply {
            text = "Barra de texto predictivo"
            textSize = 15f
            isChecked = prefs.getBoolean("predictive_enabled", true)
            setPadding(0, dp(14), 0, dp(6))
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("predictive_enabled", checked).apply()
            }
        }
        shapeCard.addView(predSwitch)
        shapeCard.addView(TextView(this).apply {
            text = "La correccion automatica sigue activa aunque ocultes esta barra."
            textSize = 13f
            setTextColor(Color.parseColor("#3A3A3C"))
        })
        root.addView(shapeCard)

        val testInput = EditText(this).apply {
            hint = "Toca aqui para probar tu teclado..."
            setHintTextColor(Color.parseColor("#8E8E93"))
            setTextColor(Color.parseColor("#1C1C1E"))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#D1D1D6"))
            }
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        root.addView(testInput)
    }

    private fun sanitizeHex(raw: String, fallback: String): String {
        val clean = if (raw.trim().startsWith("#")) raw.trim() else "#${raw.trim()}"
        return try { Color.parseColor(clean); clean } catch (_: Exception) { fallback }
    }

    private fun hexInput(hintTxt: String, initial: String): EditText = EditText(this).apply {
        hint = hintTxt
        setText(initial)
        setHintTextColor(Color.parseColor("#8E8E93"))
        setTextColor(Color.parseColor("#1C1C1E"))
        textSize = 14f
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#F2F2F7"))
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), Color.parseColor("#D1D1D6"))
        }
        setPadding(dp(10), dp(8), dp(10), dp(8))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(3), 0, dp(3))
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri: Uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (requestCode == PICK_IMAGE) {
            contentResolver.openInputStream(uri)?.use { input ->
                val bmp = BitmapFactory.decodeStream(input) ?: return
                FileOutputStream(File(filesDir, "custom_bg.jpg")).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                prefs.edit().putInt("theme_mode", 6).apply()
                themeRadioGroup.check(customThemeRadioButtonId)
                Toast.makeText(this, "Fondo guardado", Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == PICK_AUDIO) {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(File(filesDir, "custom_click.audio")).use { out -> input.copyTo(out) }
                Toast.makeText(this, "Sonido personalizado aplicado", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun createCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#E5E5EA"))
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, dp(14))
        }
    }

    private fun sectionTitle(txt: String): TextView = TextView(this).apply {
        text = txt
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#007AFF"))
        setPadding(0, 0, 0, dp(8))
    }

    private fun actionButton(txt: String, colorHex: String, onClick: () -> Unit): Button = Button(this).apply {
        text = txt
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(10).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(5), 0, dp(5))
        }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
