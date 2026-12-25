package com.julio.nothinglauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.*
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class AppEntry(
    val label: String,
    val packageName: String
)

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var frameRoot: FrameLayout
    private lateinit var wallpaperImage: ImageView
    private lateinit var dimOverlay: View

    private lateinit var homeView: LinearLayout
    private lateinit var drawerView: LinearLayout

    // Top Dynamic Music Pill (pengganti Status Bar bawaan)
    private lateinit var statusBarRow: LinearLayout
    private lateinit var pillTimeText: TextView
    private lateinit var pillTrackText: TextView
    private lateinit var pillBatText: TextView

    // Home Widgets
    private lateinit var dotClockView: DotMatrixClockView
    private lateinit var widgetsRow: LinearLayout
    private lateinit var calHeaderText: TextView
    private lateinit var calGridText: TextView
    private lateinit var batteryPctText: TextView
    private lateinit var dotBatteryBar: DotMatrixBatteryBarView
    private lateinit var musicCard: LinearLayout
    private lateinit var musicCardTitle: TextView
    private lateinit var sysStatusDetailText: TextView
    private lateinit var quickRow: LinearLayout
    private lateinit var flashBtn: LinearLayout
    private lateinit var flashStatusText: TextView
    private lateinit var soundStatusText: TextView
    private lateinit var dockLayout: LinearLayout

    private lateinit var drawerCountText: TextView
    private lateinit var drawerGrid: GridLayout
    private lateinit var searchBox: EditText

    private var allApps: List<AppEntry> = emptyList()
    private var currentQuery: String = ""
    private var isDrawerOpen = false
    private var isFlashOn = false
    private var currentBattery = 85

    companion object {
        private const val REQ_PICK_WALLPAPER = 1001
    }

    private val handler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            try {
                val now = Date()
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
                dotClockView.setTime(timeStr)
                pillTimeText.text = timeStr
                updateCalendarWidget(now)
                updateSystemStatusWidget()
            } catch (_: Exception) {}
            handler.postDelayed(this, 8000)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            try {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                if (level >= 0) {
                    currentBattery = level
                    batteryPctText.text = "$level%"
                    pillBatText.text = "$level%"
                    dotBatteryBar.setLevel(level)
                }
            } catch (_: Exception) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("nothing_v10_prefs", Context.MODE_PRIVATE)

        frameRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        wallpaperImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        dimOverlay = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        loadApps()
        buildHomeView()
        buildDrawerView()

        frameRoot.addView(wallpaperImage)
        frameRoot.addView(dimOverlay)
        frameRoot.addView(homeView)
        frameRoot.addView(drawerView)

        setContentView(frameRoot)
        applyTheme()
        handler.post(timeRunnable)

        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(batteryReceiver, filter)
            }
        } catch (_: Exception) {}
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && prefs.getBoolean("hide_native_sb", true)) {
            hideSystemStatusBar()
        }
    }

    private fun hideSystemStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            )
        }
    }

    private fun showSystemStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.show(WindowInsets.Type.statusBars())
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    private fun sSp(sp: Float): Float = sp * prefs.getFloat("text_scale", 1.0f)

    private fun sendMediaKey(keyCode: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            val label = when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> "NEXT TRACK • PLAYING"
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "PREV TRACK • PLAYING"
                else -> "MEDIA TOGGLED"
            }
            musicCardTitle.text = label
            pillTrackText.text = "NOW PLAYING: $label"
        } catch (_: Exception) {
            Toast.makeText(this, "Tidak ada pemutar musik aktif", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateCalendarWidget(now: Date) {
        val cal = Calendar.getInstance().apply { time = now }
        calHeaderText.text = SimpleDateFormat("EEE\ndd MMM yyyy", Locale.ENGLISH).format(now).uppercase()
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val sb = StringBuilder()
        for (d in 1..maxDay) {
            if (d == today) sb.append("[$d]") else sb.append(if (d < 10) " $d " else "$d ")
            if (d % 7 == 0 && d != maxDay) sb.append("\n")
        }
        calGridText.text = sb.toString()
    }

    private fun buildHomeView() {
        homeView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 46, 42, 42)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // 01. TOP DYNAMIC MUSIC PILL (Pengganti Status Bar Bawaan)
        statusBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(30, 18, 30, 18)
            background = cardBg(46f, "#CC161618", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 38 }
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        }

        val eqIcon = TextView(this).apply {
            text = "ılılı"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 0, 18, 0)
        }

        val pillMid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        pillTimeText = TextView(this).apply {
            text = "21:40"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        pillTrackText = TextView(this).apply {
            text = "NOW PLAYING: NOTHING SOUNDS"
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = 8.5f
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        pillMid.addView(pillTimeText)
        pillMid.addView(pillTrackText)

        pillBatText = TextView(this).apply {
            text = "85%"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.MONOSPACE
        }

        statusBarRow.addView(eqIcon)
        statusBarRow.addView(pillMid)
        statusBarRow.addView(pillBatText)
        homeView.addView(statusBarRow)

        // JAM DOT-MATRIX BESAR DI TENGAH
        val clockHolder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 38 }
        }
        dotClockView = DotMatrixClockView(this).apply {
            layoutParams = FrameLayout.LayoutParams(620, 165, Gravity.CENTER)
        }
        clockHolder.addView(dotClockView)
        homeView.addView(clockHolder)

        // SCROLLABLE MODULAR WIDGET DECK
        val widgetScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val widgetDeck = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Row 1: Kalender Bulanan + Baterai Dot-Matrix
        widgetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 22 }
        }

        val dateCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 26, 26, 26)
            background = cardBg(42f, "#CC151517", "#343438")
            layoutParams = LinearLayout.LayoutParams(0, 310, 1f).apply { rightMargin = 11 }
        }
        calHeaderText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = sSp(11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, 0, 12)
        }
        calGridText = TextView(this).apply {
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(8.5f)
            typeface = Typeface.MONOSPACE
            setLineSpacing(4f, 1.1f)
        }
        dateCard.addView(calHeaderText)
        dateCard.addView(calGridText)

        val batCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(30, 26, 30, 26)
            background = cardBg(42f, "#CC151517", "#343438")
            layoutParams = LinearLayout.LayoutParams(0, 310, 1f).apply { leftMargin = 11 }
        }
        batteryPctText = TextView(this).apply {
            text = "85%"
            setTextColor(Color.WHITE)
            textSize = sSp(28f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, 0, 18)
        }
        dotBatteryBar = DotMatrixBatteryBarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 130)
        }
        batCard.addView(batteryPctText)
        batCard.addView(dotBatteryBar)

        widgetsRow.addView(dateCard)
        widgetsRow.addView(batCard)
        widgetDeck.addView(widgetsRow)

        // Row 2: Media Deck
        musicCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 24, 34, 24)
            background = cardBg(40f, "#CC151517", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }
        musicCardTitle = TextView(this).apply {
            text = "NOISE IN THE AIR"
            setTextColor(Color.WHITE)
            textSize = sSp(12f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            setPadding(0, 0, 0, 16)
        }
        val musicControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val prevBtn = TextView(this).apply {
            text = "⏮"; setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, 68, 1f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        }
        val playBtn = TextView(this).apply {
            text = "▶ / ⏸"; setTextColor(Color.BLACK); textSize = 12f
            typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER
            background = cardBg(36f, "#FFFFFF", "#FFFFFF")
            layoutParams = LinearLayout.LayoutParams(0, 68, 1.3f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        }
        val nextBtn = TextView(this).apply {
            text = "⏭"; setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, 68, 1f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        }
        musicControls.addView(prevBtn); musicControls.addView(playBtn); musicControls.addView(nextBtn)
        musicCard.addView(musicCardTitle)
        musicCard.addView(musicControls)
        widgetDeck.addView(musicCard)

        // Baris Status Ringkas
        sysStatusDetailText = TextView(this).apply {
            text = "• WIFI: --   VOL: --   BAT: --%"
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(9.5f)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 20)
        }
        widgetDeck.addView(sysStatusDetailText)

        // Row 3: 3 Quick Toggle Bulat (Flash / Sound / Wi-Fi)
        quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

        flashBtn = makeQuickCircle("flash", "FLASH") { toggleFlashlight() }
        flashStatusText = flashBtn.getChildAt(1) as TextView
        val soundBtn = makeQuickCircle("sound", "SOUND") { cycleSoundMode() }
        soundStatusText = soundBtn.getChildAt(1) as TextView
        val wifiBtn = makeQuickCircle("wifi", "WIFI") {
            try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) {}
        }
        quickRow.addView(flashBtn)
        quickRow.addView(soundBtn)
        quickRow.addView(wifiBtn)
        widgetDeck.addView(quickRow)

        widgetScroll.addView(widgetDeck)
        homeView.addView(widgetScroll)

        // Baris Tombol ALL APPS + Tombol Settings kecil
        val midRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8; bottomMargin = 22 }
        }
        val openDrawerBtn = TextView(this).apply {
            text = "▲  ALL APPS"
            setTextColor(Color.parseColor("#E5E5EA"))
            textSize = sSp(10.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            setPadding(42, 18, 42, 18)
            background = cardBg(50f, "#CC1C1C1E", "#3A3A3C")
            setOnClickListener { toggleDrawer(true) }
        }
        val settingsBtn = TextView(this).apply {
            text = "⚙"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            background = circleBg("#CC1C1C1E", "#3A3A3C")
            layoutParams = LinearLayout.LayoutParams(68, 68).apply { leftMargin = 16 }
            setOnClickListener { showSettingsDialog() }
        }
        midRow.addView(openDrawerBtn)
        midRow.addView(settingsBtn)
        homeView.addView(midRow)

        // Dock Bawah (4 Ikon Lingkaran Monokrom)
        dockLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(20, 22, 20, 22)
            background = cardBg(56f, "#CC161618", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        homeView.addView(dockLayout)
    }

    private fun makeQuickCircle(iconType: String, label: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = circleBg("#CC18181A", "#343438")
            layoutParams = LinearLayout.LayoutParams(0, 195, 1f).apply {
                leftMargin = 10; rightMargin = 10
            }
            setOnClickListener { onClick() }
            addView(MinimalIconView(this@MainActivity, iconType).apply {
                layoutParams = LinearLayout.LayoutParams(52, 52)
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                setTextColor(Color.parseColor("#AEAEB2"))
                textSize = sSp(9.5f)
                typeface = Typeface.MONOSPACE
                setPadding(0, 10, 0, 0)
            })
        }
    }

    private fun updateSystemStatusWidget() {
        val wifiText = try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) "CONNECTED" else "OFF"
        } catch (_: Exception) { "--" }

        val soundMode = try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            when (am.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "SILENT"
                AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                else -> "RING"
            }
        } catch (_: Exception) { "--" }

        sysStatusDetailText.text = "• WIFI: $wifiText   VOL: $soundMode   BAT: $currentBattery%"
        soundStatusText.text = soundMode
    }

    private fun toggleFlashlight() {
        try {
            val camManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList[0]
            isFlashOn = !isFlashOn
            camManager.setTorchMode(cameraId, isFlashOn)
            val accentHex = prefs.getString("accent_color", "#D71921") ?: "#D71921"
            flashBtn.background = if (isFlashOn) circleBg(accentHex, accentHex) else circleBg("#CC18181A", "#343438")
            flashStatusText.setTextColor(if (isFlashOn) Color.WHITE else Color.parseColor("#AEAEB2"))
            flashStatusText.text = if (isFlashOn) "ON" else "FLASH"
        } catch (_: Exception) {
            Toast.makeText(this, "Senter tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cycleSoundMode() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nextMode = when (am.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            am.ringerMode = nextMode
            updateSystemStatusWidget()
        } catch (_: Exception) {
            Toast.makeText(this, "Butuh izin Do Not Disturb untuk Silent", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildDrawerView() {
        drawerView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#F5080808"))
            setPadding(36, 72, 36, 36)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 0, 12, 20)
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "APPLICATIONS"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        })
        drawerCountText = TextView(this).apply {
            text = "${allApps.size} APPS"
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        titleCol.addView(drawerCountText)

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(82, 82)
            background = circleBg("#1E1E20", "#3A3A3C")
            setOnClickListener { toggleDrawer(false) }
        }
        header.addView(titleCol)
        header.addView(closeBtn)
        drawerView.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        drawerGrid = GridLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(drawerGrid)
        drawerView.addView(scroll)

        searchBox = EditText(this).apply {
            hint = "SEARCH APPS..."
            setHintTextColor(Color.parseColor("#777777"))
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setPadding(36, 22, 36, 22)
            background = cardBg(48f, "#161618", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
        }
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                currentQuery = s?.toString()?.trim()?.lowercase() ?: ""
                renderDrawerGrid()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        drawerView.addView(searchBox)
    }

    private fun toggleDrawer(open: Boolean) {
        isDrawerOpen = open
        homeView.visibility = if (open) View.GONE else View.VISIBLE
        drawerView.visibility = if (open) View.VISIBLE else View.GONE
        if (!open) searchBox.setText("")
    }

    override fun onBackPressed() {
        if (isDrawerOpen) toggleDrawer(false)
    }

    private fun loadApps() {
        try {
            val pm = packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            allApps = pm.queryIntentActivities(mainIntent, 0)
                .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                .filter { it.packageName != packageName }
                .sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            allApps = emptyList()
        }
    }

    private fun createNothingIconView(drawable: Drawable?, baseSizePx: Int): View {
        val iconStyle = prefs.getString("icon_style", "nothing") ?: "nothing"
        val iconScale = prefs.getFloat("icon_scale", 1.0f)
        val sizePx = (baseSizePx * iconScale).toInt().coerceAtLeast(64)

        val container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }
        val img = ImageView(this).apply {
            if (drawable != null) setImageDrawable(drawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        when (iconStyle) {
            "nothing" -> {
                container.background = circleBg("#1C1C1E", "#38383A")
                val pad = (sizePx * 0.23f).toInt()
                img.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply { setMargins(pad, pad, pad, pad) }
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.45f; val brightness = 28f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                )))
                img.colorFilter = ColorMatrixColorFilter(cm)
            }
            "mono" -> {
                img.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                img.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            else -> {
                img.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                img.colorFilter = null
            }
        }
        container.addView(img)
        return container
    }

    private fun applyTheme() {
        val accentHex = prefs.getString("accent_color", "#D71921") ?: "#D71921"
        val accentColor = Color.parseColor(accentHex)
        val hideNative = prefs.getBoolean("hide_native_sb", true)
        if (hideNative) hideSystemStatusBar() else showSystemStatusBar()

        statusBarRow.visibility = if (prefs.getBoolean("show_pill", true)) View.VISIBLE else View.GONE
        widgetsRow.visibility = if (prefs.getBoolean("w_cal_bat", true)) View.VISIBLE else View.GONE
        musicCard.visibility = if (prefs.getBoolean("w_music", true)) View.VISIBLE else View.GONE
        quickRow.visibility = if (prefs.getBoolean("w_quick", true)) View.VISIBLE else View.GONE

        dotClockView.setAccentColor(accentColor)
        dotBatteryBar.setAccentColor(accentColor)

        val wpMode = prefs.getString("wp_mode", "amoled") ?: "amoled"
        val wpFile = File(filesDir, "custom_wallpaper.jpg")
        if (wpMode == "gallery" && wpFile.exists()) {
            wallpaperImage.setImageBitmap(BitmapFactory.decodeFile(wpFile.absolutePath))
            wallpaperImage.visibility = View.VISIBLE
            dimOverlay.setBackgroundColor(Color.argb(120, 0, 0, 0))
        } else {
            wallpaperImage.visibility = View.GONE
            dimOverlay.setBackgroundColor(Color.BLACK)
        }

        updateSystemStatusWidget()
        renderDock()
        renderDrawerGrid()
    }

    private fun renderDock() {
        dockLayout.removeAllViews()
        val pm = packageManager
        for (app in allApps.take(4)) {
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { pm.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) } }
            }
            val drawable = try { pm.getApplicationIcon(app.packageName) } catch (_: Exception) { null }
            slot.addView(createNothingIconView(drawable, 124))
            dockLayout.addView(slot)
        }
    }

    private fun renderDrawerGrid() {
        drawerGrid.removeAllViews()
        val pm = packageManager
        val cols = prefs.getInt("grid_cols", 4)
        val showLabels = prefs.getBoolean("show_labels", true)
        val textScale = prefs.getFloat("text_scale", 1.0f)

        drawerGrid.columnCount = cols
        val filtered = if (currentQuery.isEmpty()) allApps else allApps.filter {
            it.label.lowercase().contains(currentQuery)
        }
        drawerCountText.text = "${filtered.size} APPS"

        val cellWidth = (resources.displayMetrics.widthPixels - 72) / cols
        for (app in filtered) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(6, 20, 6, 20)
                layoutParams = GridLayout.LayoutParams().apply { width = cellWidth }
                setOnClickListener { pm.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) } }
            }
            val drawable = try { pm.getApplicationIcon(app.packageName) } catch (_: Exception) { null }
            cell.addView(createNothingIconView(drawable, 114))
            if (showLabels) {
                cell.addView(TextView(this).apply {
                    text = app.label.uppercase()
                    setTextColor(Color.parseColor("#E0E0E0"))
                    textSize = 9.5f * textScale
                    typeface = Typeface.MONOSPACE
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding(4, 10, 4, 0)
                })
            }
            drawerGrid.addView(cell)
        }
    }

    private fun cardBg(radius: Float, fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = radius
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    private fun circleBg(fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    private fun showSettingsDialog() {
        val options = arrayOf(
            "1. Status Bar & Music Pill (Hide Native SB / ON-OFF)",
            "2. Home Screen & Widgets (Kalender / Media / Quick)",
            "3. Tata Letak Grid (4 / 5 / 6 Kolom)",
            "4. Ukuran Ikon (80% / 100% / 120%)",
            "5. Ukuran Tulisan (0.85x / 1.0x / 1.2x)",
            "6. Gaya Ikon & Nama Aplikasi",
            "7. Warna Aksen & Wallpaper HD"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("NOTHING × ONE UI 9.0 • STUDIO")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showStatusBarMenu()
                    1 -> showWidgetManagerMenu()
                    2 -> showGridColsPicker()
                    3 -> showIconScalePicker()
                    4 -> showTextScalePicker()
                    5 -> showIconStylePicker()
                    6 -> showWallpaperMenu()
                }
            }
            .setNegativeButton("APPLY & CLOSE", null)
            .show()
    }

    private fun showStatusBarMenu() {
        val showPill = prefs.getBoolean("show_pill", true)
        val hideNative = prefs.getBoolean("hide_native_sb", true)
        val items = arrayOf(
            "Music Pill di Atas: ${if (showPill) "ON" else "OFF"}",
            "Hide Native Status Bar: ${if (hideNative) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("STATUS BAR & MUSIC PILL")
            .setItems(items) { _, which ->
                if (which == 0) prefs.edit().putBoolean("show_pill", !showPill).apply()
                if (which == 1) prefs.edit().putBoolean("hide_native_sb", !hideNative).apply()
                applyTheme()
            }.show()
    }

    private fun showWidgetManagerMenu() {
        val wCal = prefs.getBoolean("w_cal_bat", true)
        val wMusic = prefs.getBoolean("w_music", true)
        val wQuick = prefs.getBoolean("w_quick", true)
        val items = arrayOf(
            "Kalender & Baterai: ${if (wCal) "ON" else "OFF"}",
            "Media Player: ${if (wMusic) "ON" else "OFF"}",
            "Quick Tools: ${if (wQuick) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("HOME SCREEN & WIDGETS")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> prefs.edit().putBoolean("w_cal_bat", !wCal).apply()
                    1 -> prefs.edit().putBoolean("w_music", !wMusic).apply()
                    2 -> prefs.edit().putBoolean("w_quick", !wQuick).apply()
                }
                applyTheme()
            }.show()
    }

    private fun showGridColsPicker() {
        val labels = arrayOf("4 Kolom", "5 Kolom", "6 Kolom")
        val values = intArrayOf(4, 5, 6)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("TATA LETAK GRID")
            .setItems(labels) { _, which ->
                prefs.edit().putInt("grid_cols", values[which]).apply()
                applyTheme()
            }.show()
    }

    private fun showIconScalePicker() {
        val labels = arrayOf("80%", "100%", "120%")
        val values = floatArrayOf(0.8f, 1.0f, 1.2f)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("UKURAN IKON")
            .setItems(labels) { _, which ->
                prefs.edit().putFloat("icon_scale", values[which]).apply()
                applyTheme()
            }.show()
    }

    private fun showTextScalePicker() {
        val labels = arrayOf("Kecil (0.85x)", "Sedang (1.0x)", "Besar (1.2x)")
        val values = floatArrayOf(0.85f, 1.0f, 1.2f)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("UKURAN TULISAN")
            .setItems(labels) { _, which ->
                prefs.edit().putFloat("text_scale", values[which]).apply()
                applyTheme()
            }.show()
    }

    private fun showIconStylePicker() {
        val showLabels = prefs.getBoolean("show_labels", true)
        val labels = arrayOf(
            "Nothing Circle Monochrome",
            "Hitam-Putih Polos",
            "Warna Asli",
            "Nama Aplikasi: ${if (showLabels) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("ICON PACK ENGINE")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> prefs.edit().putString("icon_style", "nothing").apply()
                    1 -> prefs.edit().putString("icon_style", "mono").apply()
                    2 -> prefs.edit().putString("icon_style", "original").apply()
                    3 -> prefs.edit().putBoolean("show_labels", !showLabels).apply()
                }
                applyTheme()
            }.show()
    }

    private fun showWallpaperMenu() {
        val items = arrayOf("Pilih Foto dari Galeri", "Layar Hitam Pekat (AMOLED)", "Ganti Warna Aksen")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("WALLPAPER & AKSEN")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> startActivityForResult(Intent(Intent.ACTION_PICK).apply { type = "image/*" }, REQ_PICK_WALLPAPER)
                    1 -> { prefs.edit().putString("wp_mode", "amoled").apply(); applyTheme() }
                    2 -> showColorPicker()
                }
            }.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    val input = contentResolver.openInputStream(uri)
                    val wpFile = File(filesDir, "custom_wallpaper.jpg")
                    val output = FileOutputStream(wpFile)
                    input?.copyTo(output)
                    input?.close(); output.close()
                    prefs.edit().putString("wp_mode", "gallery").apply()
                    applyTheme()
                } catch (_: Exception) {}
            }
        }
    }

    private fun showColorPicker() {
        val names = arrayOf("Merah (Nothing)", "Putih (Minimal)", "Hijau (Neon)", "Biru (One UI)")
        val hexes = arrayOf("#D71921", "#FFFFFF", "#00FF88", "#0088FF")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("ACCENT COLOR")
            .setItems(names) { _, which ->
                prefs.edit().putString("accent_color", hexes[which]).apply()
                applyTheme()
            }.show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }
}

class DotMatrixClockView(context: Context) : View(context) {
    private var timeStr = "21:40"
    private var accentColor = Color.parseColor("#D71921")
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor; style = Paint.Style.FILL }
    private val glyphs = mapOf(
        '0' to arrayOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
        '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("01110", "10000", "11110", "10001", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        ':' to arrayOf("000", "000", "010", "000", "010", "000", "000")
    )

    fun setTime(newTime: String) {
        if (timeStr != newTime) {
            timeStr = newTime
            invalidate()
        }
    }

    fun setAccentColor(color: Int) {
        accentColor = color
        accentPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rows = 7
        val dotSpacing = height / (rows + 0.5f)
        val radius = dotSpacing * 0.36f
        var xOffset = (width - (26f * dotSpacing)) / 2f
        if (xOffset < radius) xOffset = radius
        for (ch in timeStr) {
            val grid = glyphs[ch] ?: continue
            val cols = grid[0].length
            val paint = if (ch == ':') accentPaint else whitePaint
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (grid[r][c] == '1') {
                        canvas.drawCircle(xOffset + c * dotSpacing, (r + 0.6f) * dotSpacing, radius, paint)
                    }
                }
            }
            xOffset += (cols + 1.0f) * dotSpacing
        }
    }
}

class DotMatrixBatteryBarView(context: Context) : View(context) {
    private var level = 85
    private var accentColor = Color.parseColor("#D71921")
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2C2C2E") }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }

    fun setLevel(newLevel: Int) {
        level = newLevel.coerceIn(0, 100)
        invalidate()
    }

    fun setAccentColor(color: Int) {
        accentColor = color
        fillPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cols = 14
        val rows = 7
        val stepX = width.toFloat() / cols
        val stepY = height.toFloat() / rows
        val radius = minOf(stepX, stepY) * 0.33f
        val totalDots = cols * rows
        val filledDots = (totalDots * level / 100f).toInt()
        var index = 0
        for (r in rows - 1 downTo 0) {
            for (c in 0 until cols) {
                val p = if (index < filledDots) fillPaint else bgPaint
                canvas.drawCircle(stepX * (c + 0.5f), stepY * (r + 0.5f), radius, p)
                index++
            }
        }
    }
}

class MinimalIconView(context: Context, private val type: String) : View(context) {
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E5EA")
        style = Paint.Style.STROKE
        strokeWidth = 4.0f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E5EA")
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        when (type) {
            "flash" -> {
                val path = Path().apply {
                    moveTo(cx - w * 0.18f, h * 0.16f)
                    lineTo(cx + w * 0.18f, h * 0.16f)
                    lineTo(cx + w * 0.18f, h * 0.34f)
                    lineTo(cx + w * 0.10f, h * 0.44f)
                    lineTo(cx + w * 0.10f, h * 0.84f)
                    lineTo(cx - w * 0.10f, h * 0.84f)
                    lineTo(cx - w * 0.10f, h * 0.44f)
                    lineTo(cx - w * 0.18f, h * 0.34f)
                    close()
                }
                canvas.drawPath(path, fillPaint)
            }
            "sound" -> {
                canvas.drawRoundRect(RectF(cx - w * 0.14f, h * 0.22f, cx + w * 0.14f, h * 0.78f), 8f, 8f, strokePaint)
                canvas.drawLine(cx - w * 0.28f, h * 0.35f, cx - w * 0.28f, h * 0.65f, strokePaint)
                canvas.drawLine(cx + w * 0.28f, h * 0.35f, cx + w * 0.28f, h * 0.65f, strokePaint)
            }
            "wifi" -> {
                canvas.drawCircle(cx, h * 0.76f, w * 0.06f, fillPaint)
                canvas.drawArc(RectF(cx - w * 0.18f, h * 0.52f, cx + w * 0.18f, h * 0.88f), 220f, 100f, false, strokePaint)
                canvas.drawArc(RectF(cx - w * 0.33f, h * 0.34f, cx + w * 0.33f, h * 1.00f), 220f, 100f, false, strokePaint)
                canvas.drawArc(RectF(cx - w * 0.48f, h * 0.16f, cx + w * 0.48f, h * 1.12f), 220f, 100f, false, strokePaint)
            }
        }
    }
}
