package com.custom.teclado

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        // Botones rápidos de activación Android
        layout.addView(TextView(this).apply {
            text = "1. Activación en Android"
            textSize = 18f
            setPadding(0, 0, 0, 16)
        })
        layout.addView(Button(this).apply {
            text = "Activar teclado en Ajustes del sistema"
            setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        })
        layout.addView(Button(this).apply {
            text = "Seleccionar como teclado activo"
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        })

        // Selector de Tema
        layout.addView(TextView(this).apply {
            text = "\n2. Tema visual (Estilo Gboard)"
            textSize = 18f
            setPadding(0, 16, 0, 8)
        })
        val themeGroup = RadioGroup(this)
        val themes = listOf("Automático (según el sistema)", "Claro (Blanco)", "Oscuro (Negro)")
        val savedTheme = prefs.getInt("theme_mode", 0)
        themes.forEachIndexed { index, label ->
            val rb = RadioButton(this).apply {
                text = label
                id = 100 + index
                isChecked = (savedTheme == index)
            }
            themeGroup.addView(rb)
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("theme_mode", checkedId - 100).apply()
        }
        layout.addView(themeGroup)

        // Sonido y Volumen
        layout.addView(TextView(this).apply {
            text = "\n3. Sonido y respuesta táctil"
            textSize = 18f
            setPadding(0, 16, 0, 8)
        })
        val soundSwitch = Switch(this).apply {
            text = "Activar sonido al escribir"
            isChecked = prefs.getBoolean("sound_enabled", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("sound_enabled", isChecked).apply()
            }
        }
        layout.addView(soundSwitch)

        val volLabel = TextView(this).apply {
            text = "Volumen del sonido: ${prefs.getInt("sound_volume", 80)}%"
            setPadding(0, 16, 0, 4)
        }
        layout.addView(volLabel)
        val volSeek = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sound_volume", 80)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    volLabel.text = "Volumen del sonido: $p%"
                    prefs.edit().putInt("sound_volume", p).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        layout.addView(volSeek)

        // Altura de teclas
        layout.addView(TextView(this).apply {
            text = "\n4. Altura del teclado"
            textSize = 18f
            setPadding(0, 16, 0, 8)
        })
        val heightGroup = RadioGroup(this)
        val heights = listOf("Compacta", "Normal (Gboard)", "Alta")
        val savedHeight = prefs.getInt("key_height", 1)
        heights.forEachIndexed { index, label ->
            val rb = RadioButton(this).apply {
                text = label
                id = 200 + index
                isChecked = (savedHeight == index)
            }
            heightGroup.addView(rb)
        }
        heightGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("key_height", checkedId - 200).apply()
        }
        layout.addView(heightGroup)

        scroll.addView(layout)
        setContentView(scroll)
    }
}
