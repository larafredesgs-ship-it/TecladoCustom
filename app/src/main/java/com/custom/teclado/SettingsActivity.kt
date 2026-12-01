package com.custom.teclado

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        layout.addView(sectionTitle("1. Activación en Android"))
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

        layout.addView(sectionTitle("2. Temas de colores"))
        val themeGroup = RadioGroup(this)
        val themes = listOf(
            "Automático (Gboard Claro/Oscuro)",
            "Blanco Clásico",
            "Negro OLED",
            "Azul Océano",
            "Rosa Pastel",
            "Morado Nocturno",
            "Personalizado con Foto de Galería"
        )
        val savedTheme = prefs.getInt("theme_mode", 0)
        themes.forEachIndexed { index, label ->
            themeGroup.addView(RadioButton(this).apply {
                text = label
                id = 100 + index
                isChecked = (savedTheme == index)
            })
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("theme_mode", checkedId - 100).apply()
        }
        layout.addView(themeGroup)

        layout.addView(Button(this).apply {
            text = "Seleccionar foto de fondo desde Galería"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
                startActivityForResult(Intent.createChooser(intent, "Elige una imagen"), PICK_IMAGE_REQ)
            }
        })
        statusImageText = TextView(this).apply {
            val hasBg = File(filesDir, "custom_bg.jpg").exists()
            text = if (hasBg) "Fondo actual: Imagen cargada" else "Fondo actual: Ninguna imagen seleccionada"
            setPadding(0, 4, 0, 12)
        }
        layout.addView(statusImageText)

        val alphaLabel = TextView(this).apply {
            text = "Opacidad de teclas sobre foto: ${prefs.getInt("key_alpha", 85)}%"
        }
        layout.addView(alphaLabel)
        layout.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("key_alpha", 85)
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

        layout.addView(sectionTitle("3. Sonido estilo iPhone"))
        layout.addView(Switch(this).apply {
            text = "Activar sonido al presionar teclas"
            isChecked = prefs.getBoolean("sound_enabled", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("sound_enabled", isChecked).apply()
            }
        })

        val volLabel = TextView(this).apply {
            text = "Volumen del clic: ${prefs.getInt("sound_volume", 85)}%"
            setPadding(0, 12, 0, 4)
        }
        layout.addView(volLabel)
        layout.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sound_volume", 85)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    volLabel.text = "Volumen del clic: $p%"
                    prefs.edit().putInt("sound_volume", p).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        layout.addView(Button(this).apply {
            text = "Cargar archivo de sonido propio (.wav / .ogg)"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*" }
                startActivityForResult(Intent.createChooser(intent, "Elige sonido de tecla"), PICK_AUDIO_REQ)
            }
        })
        statusAudioText = TextView(this).apply {
            val hasAudio = File(filesDir, "custom_click.audio").exists()
            text = if (hasAudio) "Audio activo: Archivo personalizado" else "Audio activo: Clic estilo iPhone integrado"
            setPadding(0, 4, 0, 8)
        }
        layout.addView(statusAudioText)

        layout.addView(Button(this).apply {
            text = "Restaurar sonido integrado"
            setOnClickListener {
                File(filesDir, "custom_click.audio").delete()
                statusAudioText.text = "Audio activo: Clic estilo iPhone integrado"
                Toast.makeText(this@SettingsActivity, "Sonido restaurado", Toast.LENGTH_SHORT).show()
            }
        })

        layout.addView(sectionTitle("4. Corrección y tamaño"))
        layout.addView(Switch(this).apply {
            text = "Mostrar barra de sugerencias ortográficas"
            isChecked = prefs.getBoolean("suggestions_enabled", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("suggestions_enabled", isChecked).apply()
            }
        })

        val heightGroup = RadioGroup(this)
        val heights = listOf("Altura Compacta", "Altura Normal (Gboard)", "Altura Grande")
        val savedHeight = prefs.getInt("key_height", 1)
        heights.forEachIndexed { index, label ->
            heightGroup.addView(RadioButton(this).apply {
                text = label
                id = 200 + index
                isChecked = (savedHeight == index)
            })
        }
        heightGroup.setOnCheckedChangeListener { _, checkedId ->
            prefs.edit().putInt("key_height", checkedId - 200).apply()
        }
        layout.addView(heightGroup)

        scroll.addView(layout)
        setContentView(scroll)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri: Uri = data.data!!
        val prefs = getSharedPreferences("keyboard_prefs", Context.MODE_PRIVATE)
        if (requestCode == PICK_IMAGE_REQ) {
            copyUriToInternalFile(uri, "custom_bg.jpg")
            prefs.edit().putInt("theme_mode", 6).apply()
            statusImageText.text = "Fondo actual: Imagen cargada (Tema 7 activo)"
            Toast.makeText(this, "Foto guardada como fondo de teclado", Toast.LENGTH_SHORT).show()
        } else if (requestCode == PICK_AUDIO_REQ) {
            copyUriToInternalFile(uri, "custom_click.audio")
            statusAudioText.text = "Audio activo: Archivo personalizado"
            Toast.makeText(this, "Sonido actualizado", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUriToInternalFile(uri: Uri, filename: String) {
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(File(filesDir, filename)).use { output -> input.copyTo(output) }
        }
    }

    private fun sectionTitle(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 18f
        setPadding(0, 28, 0, 12)
    }
}
