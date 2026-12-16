package com.example.cricketscore

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var keyField: EditText
    private lateinit var status: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cs", Context.MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        keyField = EditText(this).apply {
            hint = "Sportmonks API token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("token", ""))
        }
        val load = Button(this).apply {
            text = "Save token and load matches"
            setOnClickListener {
                prefs.edit().putString("token", keyField.text.toString().trim()).apply()
                loadMatches()
            }
        }
        val stop = Button(this).apply {
            text = "Stop status bar score"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScoreService::class.java))
                status.text = "Stopped"
            }
        }
        status = TextView(this).apply { setPadding(0, pad / 2, 0, pad / 2) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        root.addView(keyField)
        root.addView(load)
        root.addView(status)
        root.addView(ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(stop)
        setContentView(root)

        if (!keyField.text.isNullOrBlank()) loadMatches()
    }

    private fun loadMatches() {
        val token = keyField.text.toString().trim()
        if (token.isEmpty()) {
            status.text = "Enter your API token first"
            return
        }
        status.text = "Loading..."
        list.removeAllViews()
        Thread {
            try {
                val matches = Api.fetchLive(token)
                runOnUiThread {
                    status.text = if (matches.isEmpty()) "No live matches right now" else "Tap a match to follow it"
                    matches.forEach { m ->
                        list.addView(Button(this).apply {
                            text = "${m.title}\n${m.summary}"
                            isAllCaps = false
                            setOnClickListener { follow(m.id, m.title) }
                        })
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Failed: ${e.message}" }
            }
        }.start()
    }

    private fun follow(id: Int, title: String) {
        getSharedPreferences("cs", Context.MODE_PRIVATE).edit().putInt("fixture", id).apply()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, ScoreService::class.java))
        status.text = "Following $title"
    }
}
