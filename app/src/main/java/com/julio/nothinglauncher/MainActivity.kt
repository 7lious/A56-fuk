package com.julio.nothinglauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

data class AppItem(
    val label: String,
    val packageName: String
)

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var rootLayout: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var dividerDot: TextView
    private lateinit var redDot: View
    private lateinit var searchBox: EditText
    private lateinit var appListLayout: LinearLayout
    private var allApps: List<AppItem> = emptyList()
    private var currentQuery: String = ""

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
        prefs = getSharedPreferences("nothing_prefs", Context.MODE_PRIVATE)

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(64, 120, 64, 32)
        }

        // Baris Paling Atas: Jam + Titik Aksen + Tombol Settings
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val clockGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        timeText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 52f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }

        redDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(24, 24).apply {
                leftMargin = 18
            }
        }

        clockGroup.addView(timeText)
        clockGroup.addView(redDot)

        val settingsBtn = TextView(this).apply {
            text = "SETTINGS"
            setTextColor(Color.parseColor("#888888"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
            setPadding(24, 14, 24, 14)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141414"))
                cornerRadius = 16f
                setStroke(2, Color.parseColor("#2E2E2E"))
            }
            setOnClickListener { showSettingsDialog() }
        }

        topBar.addView(clockGroup)
        topBar.addView(settingsBtn)
        rootLayout.addView(topBar)

        // Sub-header: Tanggal & Baterai
        val infoLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 40)
        }

        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }

        dividerDot = TextView(this).apply {
            text = "  •  "
            textSize = 13f
        }

        batteryText = TextView(this).apply {
            text = "BAT --%"
            setTextColor(Color.parseColor("#9E9E9E"))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }

        infoLayout.addView(dateText)
        infoLayout.addView(dividerDot)
        infoLayout.addView(batteryText)
        rootLayout.addView(infoLayout)

        // Kolom Pencarian
        searchBox = EditText(this).apply {
            hint = "SEARCH APPS..."
            setHintTextColor(Color.parseColor("#666666"))
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setPadding(36, 22, 36, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141414"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#2A2A2A"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 32
            }
        }
        rootLayout.addView(searchBox)

        // Daftar Aplikasi
        val scrollView = ScrollView(this)
        appListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(appListLayout)
        rootLayout.addView(
            scrollView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        // Muat daftar aplikasi
        loadApps()
        applyTheme()

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                currentQuery = s?.toString()?.trim()?.lowercase() ?: ""
                renderApps()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        setContentView(rootLayout)
        handler.post(timeRunnable)
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun loadApps() {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        allApps = pm.queryIntentActivities(mainIntent, 0)
            .map { AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun applyTheme() {
        val accentHex = prefs.getString("accent_color", "#D71921") ?: "#D71921"
        val showSearch = prefs.getBoolean("show_search", true)

        val accentColor = Color.parseColor(accentHex)
        redDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accentColor)
        }
        dividerDot.setTextColor(accentColor)
        searchBox.visibility = if (showSearch) View.VISIBLE else View.GONE

        renderApps()
    }

    private fun renderApps() {
        appListLayout.removeAllViews()
        val pm = packageManager
        val isUppercase = prefs.getBoolean("uppercase", true)
        val showIcons = prefs.getBoolean("show_icons", true)
        val fontSize = prefs.getFloat("font_size", 17f)

        val filtered = if (currentQuery.isEmpty()) allApps else allApps.filter {
            it.label.lowercase().contains(currentQuery)
        }

        val bwMatrix = ColorMatrix().apply { setSaturation(0f) }
        val bwFilter = ColorMatrixColorFilter(bwMatrix)

        for (app in filtered) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 22, 0, 22)
                setOnClickListener {
                    pm.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
                }
            }

            if (showIcons) {
                val iconView = ImageView(this).apply {
                    try {
                        val icon = pm.getApplicationIcon(app.packageName)
                        setImageDrawable(icon)
                        colorFilter = bwFilter // Ikon dibuat hitam-putih ala Nothing
                    } catch (_: Exception) {}
                    layoutParams = LinearLayout.LayoutParams(68, 68).apply {
                        rightMargin = 32
                    }
                }
                row.addView(iconView)
            }

            val labelView = TextView(this).apply {
                text = if (isUppercase) app.label.uppercase() else app.label
                setTextColor(Color.parseColor("#E8E8E8"))
                textSize = fontSize
                typeface = Typeface.MONOSPACE
                letterSpacing = 0.05f
            }

            row.addView(labelView)
            appListLayout.addView(row)
        }
    }

    private fun showSettingsDialog() {
        val showIcons = prefs.getBoolean("show_icons", true)
        val isUppercase = prefs.getBoolean("uppercase", true)
        val showSearch = prefs.getBoolean("show_search", true)

        val options = arrayOf(
            "Warna Aksen (Titik Jam)",
            "Ukuran Huruf (Kecil / Normal / Besar)",
            "Ikon Aplikasi Hitam-Putih: ${if (showIcons) "ON" else "OFF"}",
            "Gaya Huruf: ${if (isUppercase) "KAPITAL SEMUA" else "Normal"}",
            "Kolom Pencarian: ${if (showSearch) "TAMPIL" else "SEMBUNYI"}"
        )

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("LAUNCHER SETTINGS")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showColorPicker()
                    1 -> showFontSizePicker()
                    2 -> {
                        prefs.edit().putBoolean("show_icons", !showIcons).apply()
                        applyTheme()
                    }
                    3 -> {
                        prefs.edit().putBoolean("uppercase", !isUppercase).apply()
                        applyTheme()
                    }
                    4 -> {
                        prefs.edit().putBoolean("show_search", !showSearch).apply()
                        applyTheme()
                    }
                }
            }
            .setNegativeButton("TUTUP", null)
            .show()
    }

    private fun showColorPicker() {
        val names = arrayOf("Merah (Nothing)", "Putih (Minimal)", "Hijau (Neon)", "Biru (Cyan)")
        val hexes = arrayOf("#D71921", "#FFFFFF", "#00FF88", "#00D4FF")

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("PILIH WARNA AKSEN")
            .setItems(names) { _, which ->
                prefs.edit().putString("accent_color", hexes[which]).apply()
                applyTheme()
            }
            .show()
    }

    private fun showFontSizePicker() {
        val names = arrayOf("Kecil (14)", "Normal (17)", "Besar (21)")
        val sizes = floatArrayOf(14f, 17f, 21f)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("UKURAN HURUF")
            .setItems(names) { _, which ->
                prefs.edit().putFloat("font_size", sizes[which]).apply()
                applyTheme()
            }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {}
    }
}
