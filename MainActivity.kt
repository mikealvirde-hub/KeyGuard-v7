package com.mike.keyguard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var vault: SecureLocalVault

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vault = SecureLocalVault(this)
        renderUI()
    }

    private fun renderUI() {
        val d = resources.displayMetrics.density
        val pad = (16 * d).toInt()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF0D1015.toInt())
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "KeyGuard IME v7.3"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Creador: Mike🐻 · 100% Offline y Privado (Cero recolección de datos)"
            textSize = 13f
            setTextColor(0xFF00F5D4.toInt())
            setPadding(0, (4 * d).toInt(), 0, (14 * d).toInt())
        })

        root.addView(Button(this).apply {
            text = "1. Activar KeyGuard en Ajustes del Sistema"
            setBackgroundColor(0xFF231C35.toInt())
            setTextColor(0xFFBB86FC.toInt())
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        })
        root.addView(Button(this).apply {
            text = "2. Seleccionar KeyGuard como Teclado Actual"
            setBackgroundColor(0xFF152832.toInt())
            setTextColor(0xFF4DD0E1.toInt())
            setOnClickListener {
                (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
            }
        })

        root.addView(TextView(this).apply {
            text = "Campo de Prueba en Vivo:"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 14f
            setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        })
        root.addView(EditText(this).apply {
            hint = "Toca aquí para probar tu teclado (ej. te veo al rato, mi mama)..."
            setHintTextColor(0xFF9AA0A6.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF1C2029.toInt())
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        })

        root.addView(TextView(this).apply {
            text = "Tema Visual (Actual: ${vault.themeId.uppercase()}):"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 14f
            setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        })
        val themes = listOf(
            "gboard" to "Gboard Oscuro",
            "morado" to "Morado Nocturno",
            "cian" to "Cian Tenue",
            "menta" to "Verde Menta",
            "gamer" to "Gamer Cyber-Neon",
            "crimson" to "Gamer Crimson",
            "ambar" to "Ámbar Nocturno"
        )
        for ((id, label) in themes) {
            root.addView(Button(this).apply {
                text = if (vault.themeId == id) "✓ $label" else label
                setBackgroundColor(if (vault.themeId == id) 0xFF282846.toInt() else 0xFF1A1E26.toInt())
                setTextColor(0xFFF1F3F4.toInt())
                setOnClickListener {
                    vault.themeId = id
                    renderUI()
                }
            })
        }

        root.addView(TextView(this).apply {
            text = "Ergonomía para Pulgares (20 ms):"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 14f
            setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        })
        root.addView(Button(this).apply {
            text = "Altura de Teclas: ${vault.keyHeightDp} dp (46 / 52 / 58)"
            setOnClickListener {
                vault.keyHeightDp = when (vault.keyHeightDp) { 46 -> 52; 52 -> 58; else -> 46 }
                renderUI()
            }
        })
        root.addView(Button(this).apply {
            text = "Separación entre Filas: ${vault.rowGapDp} dp (9 / 12 / 15)"
            setOnClickListener {
                vault.rowGapDp = when (vault.rowGapDp) { 9 -> 12; 12 -> 15; else -> 9 }
                renderUI()
            }
        })

        root.addView(TextView(this).apply {
            text = "Correcciones y Escritura Inteligente:"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 14f
            setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        })
        root.addView(Switch(this).apply {
            text = "Autocorrección y tildes Español (México)"
            setTextColor(0xFFF1F3F4.toInt())
            isChecked = vault.autoCorrect
            setOnCheckedChangeListener { _, checked -> vault.autoCorrect = checked }
        })
        root.addView(Switch(this).apply {
            text = "Mayúsculas automáticas"
            setTextColor(0xFFF1F3F4.toInt())
            isChecked = vault.autoCaps
            setOnCheckedChangeListener { _, checked -> vault.autoCaps = checked }
        })
        root.addView(Switch(this).apply {
            text = "Doble espacio inserta punto (. )"
            setTextColor(0xFFF1F3F4.toInt())
            isChecked = vault.doubleSpacePeriod
            setOnCheckedChangeListener { _, checked -> vault.doubleSpacePeriod = checked }
        })
        root.addView(Switch(this).apply {
            text = "Apertura automática de ¿ y ¡"
            setTextColor(0xFFF1F3F4.toInt())
            isChecked = vault.autoOpenPunctuation
            setOnCheckedChangeListener { _, checked -> vault.autoOpenPunctuation = checked }
        })

        root.addView(TextView(this).apply {
            text = "Diccionario Personal y Atajos Rápidos:"
            setTextColor(0xFF8AB4F8.toInt())
            textSize = 14f
            setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        })
        val inputShortcut = EditText(this).apply {
            hint = "Atajo (ej. @@ o saludo1)"
            setHintTextColor(0xFF9AA0A6.toInt())
            setTextColor(0xFFFFFFFF.toInt())
        }
        val inputExpansion = EditText(this).apply {
            hint = "Texto completo (ej. mike.alvirde@gmail.com)"
            setHintTextColor(0xFF9AA0A6.toInt())
            setTextColor(0xFFFFFFFF.toInt())
        }
        root.addView(inputShortcut)
        root.addView(inputExpansion)
        root.addView(Button(this).apply {
            text = "+ Guardar Atajo en Memoria Privada"
            setOnClickListener {
                val s = inputShortcut.text.toString()
                val e = inputExpansion.text.toString()
                if (s.isNotBlank() && e.isNotBlank()) {
                    vault.addShortcut(s, e)
                    Toast.makeText(this@MainActivity, "Atajo guardado", Toast.LENGTH_SHORT).show()
                    renderUI()
                }
            }
        })

        for ((k, v) in vault.getShortcuts()) {
            root.addView(Button(this).apply {
                text = "✕ $k → $v"
                setOnClickListener {
                    vault.removeShortcut(k)
                    renderUI()
                }
            })
        }

        scroll.addView(root)
        setContentView(scroll)
    }
}
