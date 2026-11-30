package com.benja.boost

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private val scales = intArrayOf(100, 90, 80, 70, 60, 50)
    private var lastPkg: String? = null
    private var applied = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val pm = packageManager
        @Suppress("DEPRECATION")
        val games = pm.getInstalledApplications(0)
            .filter { it.category == ApplicationInfo.CATEGORY_GAME || (it.flags and ApplicationInfo.FLAG_IS_GAME) != 0 }
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 64, 32, 32) }
        root.addView(TextView(this).apply { text = "Benja Boost"; textSize = 26f })
        root.addView(Button(this).apply { text = "Restaurar pantalla"; setOnClickListener { restore(true) } })
        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, games.map { it.first })
        list.setOnItemClickListener { _, _, i, _ -> options(games[i].first, games[i].second) }
        root.addView(list)
        setContentView(root)
    }

    // Al volver al launcher (saliste del juego) se restaura todo
    override fun onResume() { super.onResume(); if (applied) restore(false) }

    private fun options(name: String, pkg: String) {
        val seek = SeekBar(this).apply { max = scales.size - 1 }
        val label = TextView(this).apply { text = "Resolución: 100%" }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { label.text = "Resolución: ${scales[p]}%" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        val perf = CheckBox(this).apply { text = "Modo rendimiento del sistema"; isChecked = true }
        val anim = CheckBox(this).apply { text = "Quitar animaciones del sistema"; isChecked = true }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 0)
            addView(label); addView(seek); addView(perf); addView(anim)
        }
        AlertDialog.Builder(this).setTitle(name).setView(box)
            .setPositiveButton("Jugar") { _, _ -> play(pkg, scales[seek.progress], perf.isChecked, anim.isChecked) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun play(pkg: String, scale: Int, perf: Boolean, anim: Boolean) {
        val b = windowManager.currentWindowMetrics.bounds
        val w = maxOf(b.width(), b.height()); val h = minOf(b.width(), b.height())
        val cmds = mutableListOf<String>()
        if (scale < 100) cmds += "wm size ${h * scale / 100}x${w * scale / 100}"
        if (perf) cmds += "cmd game mode performance $pkg"
        if (anim) cmds += listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .map { "settings put global $it 0" }
        lastPkg = pkg
        Thread {
            val ok = sh(cmds.joinToString("; "))
            runOnUiThread {
                if (ok) { applied = true }
                else AlertDialog.Builder(this).setTitle("Sin permisos de shell")
                    .setMessage("Sin root no puedo aplicar los ajustes. Por ADB podés correr:\n\n" + cmds.joinToString("\n") +
                        "\n\nLuego restaurá con: wm size reset")
                    .setPositiveButton("OK", null).show()
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            }
        }.start()
    }

    private fun restore(toast: Boolean) {
        val cmds = mutableListOf("wm size reset")
        lastPkg?.let { cmds += "cmd game mode standard $it" }
        cmds += listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .map { "settings put global $it 1" }
        Thread {
            sh(cmds.joinToString("; "))
            if (toast) runOnUiThread { Toast.makeText(this, "Restaurado", Toast.LENGTH_SHORT).show() }
        }.start()
        applied = false
    }

    private fun sh(c: String) = try {
        Runtime.getRuntime().exec(arrayOf("su", "-c", c)).waitFor() == 0
    } catch (e: Exception) { false }
}
