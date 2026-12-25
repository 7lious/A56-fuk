package com.julio.nothinglauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var appListLayout: LinearLayout
    private var allApps: List<Pair<String, String>> = emptyList()

    private val handler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            timeText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            dateText.text = SimpleDateFormat("EEE, dd MMM", Locale.ENGLISH).format(now).uppercase()
            handler.postDelayed(this, 10000)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            if (level >= 0) {
                batteryText.text = "BAT $level%"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(64, 120, 64, 32)
        }

        // Header: Jam + Titik Merah
        val headerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        timeText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 54f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }

        val redDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(26, 26).apply {
                leftMargin = 20
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#D71921"))
            }
        }

        headerLayout.addView(timeText)
        headerLayout.addView(redDot)
        rootLayout.addView(headerLayout)

        // Sub-header: Tanggal & Baterai
        val infoLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 48)
        }

        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }

        val divider = TextView(this).apply {
            text = "  •  "
            setTextColor(Color.parseColor("#D71921"))
            textSize = 14f
        }

        batteryText = TextView(this).apply {
            text = "BAT --%"
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }

        infoLayout.addView(dateText)
        infoLayout.addView(divider)
        infoLayout.addView(batteryText)
        rootLayout.addView(infoLayout)

        // Kolom Pencarian Minimalis
        val searchBox = EditText(this).apply {
            hint = "SEARCH APPS..."
            setHintTextColor(Color.parseColor("#666666"))
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setPadding(36, 24, 36, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141414"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#2A2A2A"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 40
            }
        }
        rootLayout.addView(searchBox)

        // Daftar Aplikasi
        val scrollView = ScrollView(this)
        appListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(appListLayout)
        rootLayout.addView(scrollView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        // Muat daftar aplikasi
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        allApps = pm.queryIntentActivities(mainIntent, 0)
            .map { Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.second != packageName }
            .sortedBy { it.first.lowercase() }

        renderApps(allApps)

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim()?.lowercase() ?: ""
                val filtered = if (query.isEmpty()) allApps else allApps.filter {
                    it.first.lowercase().contains(query)
                }
                renderApps(filtered)
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        setContentView(rootLayout)
        handler.post(timeRunnable)
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun renderApps(apps: List<Pair<String, String>>) {
        appListLayout.removeAllViews()
        val pm = packageManager
        for ((appName, pkgName) in apps) {
            val appView = TextView(this).apply {
                text = appName.uppercase()
                setTextColor(Color.parseColor("#E8E8E8"))
                textSize = 18f
                typeface = Typeface.MONOSPACE
                letterSpacing = 0.06f
                setPadding(0, 26, 0, 26)
                setOnClickListener {
                    pm.getLaunchIntentForPackage(pkgName)?.let { startActivity(it) }
                }
            }
            appListLayout.addView(appView)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {}
    }
}
