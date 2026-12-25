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

    // Custom Status Bar / Music Pill (One UI 9.0 Style)
    private lateinit var statusBarRow: LinearLayout
    private lateinit var musicPill: LinearLayout
    private lateinit var musicPillDot: View
    private lateinit var musicPillText: TextView

    // Home Widgets
    private lateinit var dotClockView: DotMatrixClockView
    private lateinit var accentDot: View
    private lateinit var widgetsRow: LinearLayout
    private lateinit var dateDayText: TextView
    private lateinit var dateFullText: TextView
    private lateinit var batteryPctText: TextView
    private lateinit var dotBatteryBar: DotMatrixBatteryBarView
    private lateinit var musicCard: LinearLayout
    private lateinit var musicCardTitle: TextView
    private lateinit var sysCard: LinearLayout
    private lateinit var sysStatusDot: View
    private lateinit var sysStatusDetailText: TextView
    private lateinit var quickRow: LinearLayout
    private lateinit var flashBtn: LinearLayout
    private lateinit var flashStatusText: TextView
    private lateinit var soundStatusText: TextView
    private lateinit var dockLayout: LinearLayout

    private lateinit var drawerGrid: GridLayout
    private lateinit var searchBox: EditText

    private var allApps: List<AppEntry> = emptyList()
    private var currentQuery: String = ""
    private var isDrawerOpen = false
    private var isFlashOn = false

    companion object {
        private const val REQ_PICK_WALLPAPER = 1001
    }

    private val handler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            dotClockView.setTime(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now))
            dateDayText.text = SimpleDateFormat("EEEE", Locale.ENGLISH).format(now).uppercase()
            dateFullText.text = SimpleDateFormat("dd MMM\nyyyy", Locale.ENGLISH).format(now).uppercase()
            updateSystemStatusWidget()
            handler.postDelayed(this, 8000)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            if (level >= 0) {
                batteryPctText.text = "$level%"
                dotBatteryBar.setLevel(level)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("nothing_v9_prefs", Context.MODE_PRIVATE)

        frameRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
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
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun sDp(px: Int): Int {
        val dpiScale = prefs.getFloat("dpi_scale", 1.0f)
        return (px * dpiScale).toInt().coerceAtLeast(1)
    }

    private fun sSp(sp: Float): Float {
        val textScale = prefs.getFloat("text_scale", 1.0f)
        return sp * textScale
    }

    private fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        musicCardTitle.text = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> "NEXT TRACK • PLAYING"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "PREV TRACK • PLAYING"
            else -> "MEDIA TOGGLED"
        }
    }

    private fun buildHomeView() {
        homeView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 86, 48, 48)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Custom Status Bar Pill (Ala One UI 9.0 - posisi bisa digeser)
        statusBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }

        musicPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 12, 24, 12)
            background = cardBg(50f, "#CC18181A", "#3A3A3C")
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        }
        musicPillDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(16, 16).apply { rightMargin = 14 }
        }
        musicPillText = TextView(this).apply {
            text = "NOW PLAYING  •  TAP"
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }
        musicPill.addView(musicPillDot)
        musicPill.addView(musicPillText)
        statusBarRow.addView(musicPill)
        homeView.addView(statusBarRow)

        // Top Bar: Dot-Matrix Clock + Glowing Red Dot + Settings
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val clockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        dotClockView = DotMatrixClockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(510, 140)
        }

        accentDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(32, 32).apply {
                leftMargin = 14
                bottomMargin = 10
            }
        }

        clockContainer.addView(dotClockView)
        clockContainer.addView(accentDot)

        val settingsBtn = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(116, 116)
            background = circleBg("#CC1C1C1E", "#3A3A3C")
            setOnClickListener { showSettingsDialog() }
        }
        val settingsIcon = MinimalIconView(this, "settings").apply {
            layoutParams = FrameLayout.LayoutParams(52, 52, Gravity.CENTER)
        }
        settingsBtn.addView(settingsIcon)

        topBar.addView(clockContainer)
        topBar.addView(settingsBtn)
        homeView.addView(topBar)

        homeView.addView(Space(this), LinearLayout.LayoutParams(0, 36))

        // Modular Widget Deck (Scrollable agar bisa pasang banyak widget)
        val widgetScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val widgetDeck = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Row 1: Calendar & Battery
        widgetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24 }
        }

        val dateCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 32, 32, 32)
            background = cardBg(48f, "#CC171719", "#343438")
            layoutParams = LinearLayout.LayoutParams(0, 260, 1f).apply { rightMargin = 12 }
        }
        dateDayText = TextView(this).apply {
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = sSp(11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        dateFullText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = sSp(20f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 12, 0, 0)
        }
        dateCard.addView(dateDayText)
        dateCard.addView(dateFullText)

        val batCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 32, 36, 32)
            background = cardBg(48f, "#CC171719", "#343438")
            layoutParams = LinearLayout.LayoutParams(0, 260, 1f).apply { leftMargin = 12 }
        }
        val batTitle = TextView(this).apply {
            text = "BATTERY"
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = sSp(11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        batteryPctText = TextView(this).apply {
            text = "--%"
            setTextColor(Color.WHITE)
            textSize = sSp(26f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 6, 0, 20)
        }
        dotBatteryBar = DotMatrixBatteryBarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 34
            )
        }
        batCard.addView(batTitle)
        batCard.addView(batteryPctText)
        batCard.addView(dotBatteryBar)

        widgetsRow.addView(dateCard)
        widgetsRow.addView(batCard)
        widgetDeck.addView(widgetsRow)

        // Widget Baru: Music Player Deck (Ala One UI 9.0)
        musicCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 28, 40, 28)
            background = cardBg(46f, "#CC171719", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24 }
        }
        val musicHeader = TextView(this).apply {
            text = "MEDIA DECK"
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = sSp(11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        musicCardTitle = TextView(this).apply {
            text = "READY TO PLAY"
            setTextColor(Color.WHITE)
            textSize = sSp(14f)
            typeface = Typeface.MONOSPACE
            setPadding(0, 10, 0, 20)
        }
        val musicControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val prevBtn = TextView(this).apply {
            text = "⏮"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, 76, 1f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        }
        val playBtn = TextView(this).apply {
            text = "▶ / ⏸"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            background = cardBg(36f, "#262628", "#48484A")
            layoutParams = LinearLayout.LayoutParams(0, 76, 1.4f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        }
        val nextBtn = TextView(this).apply {
            text = "⏭"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, 76, 1f)
            setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        }
        musicControls.addView(prevBtn)
        musicControls.addView(playBtn)
        musicControls.addView(nextBtn)
        musicCard.addView(musicHeader)
        musicCard.addView(musicCardTitle)
        musicCard.addView(musicControls)
        widgetDeck.addView(musicCard)

        // Widget: System Status Card
        sysCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 28, 40, 28)
            background = cardBg(46f, "#CC171719", "#343438")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24 }
        }
        val sysHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sysTitle = TextView(this).apply {
            text = "SYSTEM STATUS"
            setTextColor(Color.parseColor("#8E8E93"))
            textSize = sSp(11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        sysStatusDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(16, 16).apply { rightMargin = 10 }
        }
        val sysActiveLabel = TextView(this).apply {
            text = "ACTIVE"
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
        }
        sysHeader.addView(sysTitle)
        sysHeader.addView(sysStatusDot)
        sysHeader.addView(sysActiveLabel)

        sysStatusDetailText = TextView(this).apply {
            text = "WIFI: --  •  SOUND: --"
            setTextColor(Color.WHITE)
            textSize = sSp(12f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            setPadding(0, 14, 0, 0)
        }
        sysCard.addView(sysHeader)
        sysCard.addView(sysStatusDetailText)
        widgetDeck.addView(sysCard)

        // Widget: Quick Tools
        quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

        flashBtn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = circleBg("#CC1C1C1E", "#38383A")
            layoutParams = LinearLayout.LayoutParams(0, 210, 1f).apply { rightMargin = 12 }
            setOnClickListener { toggleFlashlight() }
        }
        val flashIconView = MinimalIconView(this, "flash").apply {
            layoutParams = LinearLayout.LayoutParams(56, 56)
        }
        flashStatusText = TextView(this).apply {
            text = "FLASH"
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(10f)
            typeface = Typeface.MONOSPACE
            setPadding(0, 12, 0, 0)
        }
        flashBtn.addView(flashIconView)
        flashBtn.addView(flashStatusText)

        val soundBtn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardBg(62f, "#CC1C1C1E", "#38383A")
            layoutParams = LinearLayout.LayoutParams(0, 210, 1f).apply {
                leftMargin = 12
                rightMargin = 12
            }
            setOnClickListener { cycleSoundMode() }
        }
        val soundIcon = MinimalIconView(this, "sound").apply {
            layoutParams = LinearLayout.LayoutParams(56, 56)
        }
        soundStatusText = TextView(this).apply {
            text = "SOUND"
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(10f)
            typeface = Typeface.MONOSPACE
            setPadding(0, 12, 0, 0)
        }
        soundBtn.addView(soundIcon)
        soundBtn.addView(soundStatusText)

        val wifiBtn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardBg(62f, "#CC1C1C1E", "#38383A")
            layoutParams = LinearLayout.LayoutParams(0, 210, 1f).apply { leftMargin = 12 }
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) {}
            }
        }
        val wifiIcon = MinimalIconView(this, "wifi").apply {
            layoutParams = LinearLayout.LayoutParams(56, 56)
        }
        val wifiLabel = TextView(this).apply {
            text = "WIFI"
            setTextColor(Color.parseColor("#AEAEB2"))
            textSize = sSp(10f)
            typeface = Typeface.MONOSPACE
            setPadding(0, 12, 0, 0)
        }
        wifiBtn.addView(wifiIcon)
        wifiBtn.addView(wifiLabel)

        quickRow.addView(flashBtn)
        quickRow.addView(soundBtn)
        quickRow.addView(wifiBtn)
        widgetDeck.addView(quickRow)

        widgetScroll.addView(widgetDeck)
        homeView.addView(widgetScroll)

        // Pill Button: ▲ ALL APPS
        val openDrawerBtn = TextView(this).apply {
            text = "▲  ALL APPS"
            setTextColor(Color.parseColor("#E5E5EA"))
            textSize = sSp(11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
            setPadding(44, 20, 44, 20)
            background = cardBg(50f, "#CC1C1C1E", "#3A3A3C")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = 12
                bottomMargin = 24
            }
            setOnClickListener { toggleDrawer(true) }
        }
        homeView.addView(openDrawerBtn)

        // Frosted Glass Dock
        dockLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            background = cardBg(58f, "#CC1A1A1C", "#3A3A3C")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        homeView.addView(dockLayout)
    }

    private fun updateSystemStatusWidget() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val isWifiOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val soundMode = when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "SILENT"
            AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            else -> "RING"
        }

        sysStatusDetailText.text = "WIFI: ${if (isWifiOn) "ON" else "OFF"}  •  SOUND: $soundMode"
        soundStatusText.text = soundMode
    }

    private fun toggleFlashlight() {
        try {
            val camManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList[0]
            isFlashOn = !isFlashOn
            camManager.setTorchMode(cameraId, isFlashOn)
            val accentHex = prefs.getString("accent_color", "#D71921") ?: "#D71921"
            flashBtn.background = if (isFlashOn) circleBg(accentHex, accentHex) else circleBg("#CC1C1C1E", "#38383A")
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
            setBackgroundColor(Color.parseColor("#F2080808"))
            setPadding(40, 96, 40, 40)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 0, 16, 24)
        }
        val title = TextView(this).apply {
            text = "APPLICATIONS"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(92, 92)
            background = circleBg("#1E1E20", "#3A3A3C")
            setOnClickListener { toggleDrawer(false) }
        }
        header.addView(title)
        header.addView(closeBtn)
        drawerView.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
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
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setPadding(40, 26, 40, 26)
            background = cardBg(48f, "#18181A", "#3A3A3C")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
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
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        allApps = pm.queryIntentActivities(mainIntent, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != packageName }
            .sortedBy { it.label.lowercase() }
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

                val cm = ColorMatrix()
                cm.setSaturation(0f)
                val contrast = 1.45f
                val brightness = 28f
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
        val wpMode = prefs.getString("wp_mode", "amoled") ?: "amoled"
        val wpDim = prefs.getInt("wp_dim", 110)
        val wpMono = prefs.getBoolean("wp_mono", false)

        // Terapkan Status Bar / Music Pill Position
        val pillPos = prefs.getString("pill_pos", "center") ?: "center"
        val showPill = prefs.getBoolean("show_pill", true)
        statusBarRow.visibility = if (showPill) View.VISIBLE else View.GONE
        statusBarRow.gravity = when (pillPos) {
            "left" -> Gravity.START
            "right" -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }

        // Terapkan Visibilitas Widget Modular
        widgetsRow.visibility = if (prefs.getBoolean("w_cal_bat", true)) View.VISIBLE else View.GONE
        musicCard.visibility = if (prefs.getBoolean("w_music", true)) View.VISIBLE else View.GONE
        sysCard.visibility = if (prefs.getBoolean("w_status", true)) View.VISIBLE else View.GONE
        quickRow.visibility = if (prefs.getBoolean("w_quick", true)) View.VISIBLE else View.GONE

        // Terapkan Aksen Warna
        accentDot.background = circleBg(accentHex, accentHex)
        musicPillDot.background = circleBg(accentHex, accentHex)
        sysStatusDot.background = circleBg(accentHex, accentHex)
        dotBatteryBar.setAccentColor(accentColor)

        // Wallpaper
        val wpFile = File(filesDir, "custom_wallpaper.jpg")
        when (wpMode) {
            "gallery" -> {
                if (wpFile.exists()) {
                    wallpaperImage.setImageBitmap(BitmapFactory.decodeFile(wpFile.absolutePath))
                    wallpaperImage.visibility = View.VISIBLE
                    dimOverlay.setBackgroundColor(Color.argb(wpDim, 0, 0, 0))
                } else {
                    wallpaperImage.visibility = View.GONE
                    dimOverlay.setBackgroundColor(Color.BLACK)
                }
            }
            "system" -> {
                wallpaperImage.visibility = View.GONE
                dimOverlay.setBackgroundColor(Color.argb(wpDim, 0, 0, 0))
            }
            else -> {
                wallpaperImage.visibility = View.GONE
                dimOverlay.setBackgroundColor(Color.BLACK)
            }
        }
        wallpaperImage.colorFilter = if (wpMono && wallpaperImage.visibility == View.VISIBLE) {
            ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        } else null

        updateSystemStatusWidget()
        renderDock()
        renderDrawerGrid()
    }

    private fun renderDock() {
        dockLayout.removeAllViews()
        val pm = packageManager
        val dockApps = allApps.take(4)

        for (app in dockApps) {
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    pm.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
                }
            }
            val drawable = try { pm.getApplicationIcon(app.packageName) } catch (_: Exception) { null }
            slot.addView(createNothingIconView(drawable, 128))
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

        val screenWidth = resources.displayMetrics.widthPixels - 80
        val cellWidth = screenWidth / cols

        for (app in filtered) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(6, 22, 6, 22)
                layoutParams = GridLayout.LayoutParams().apply { width = cellWidth }
                setOnClickListener {
                    pm.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
                }
            }

            val drawable = try { pm.getApplicationIcon(app.packageName) } catch (_: Exception) { null }
            cell.addView(createNothingIconView(drawable, 120))

            if (showLabels) {
                val labelView = TextView(this).apply {
                    text = app.label.uppercase()
                    setTextColor(Color.parseColor("#E0E0E0"))
                    textSize = 10f * textScale
                    typeface = Typeface.MONOSPACE
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding(4, 12, 4, 0)
                }
                cell.addView(labelView)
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
            "1. Status Bar & Music Pill (Posisi & ON/OFF)",
            "2. Modular Widget Deck (Pilih Widget Home)",
            "3. Tata Letak Grid (4 / 5 / 6 Kolom)",
            "4. Ukuran Ikon (80% / 100% / 120%)",
            "5. Ukuran Tulisan (Kecil / Sedang / Besar)",
            "6. DPI Layar Virtual (360 / 411 / 450 dp)",
            "7. Gaya Ikon & Nama Aplikasi",
            "8. Wallpaper HD & Warna Aksen"
        )

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("V9 STUDIO SETTINGS")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showStatusBarMenu()
                    1 -> showWidgetManagerMenu()
                    2 -> showGridColsPicker()
                    3 -> showIconScalePicker()
                    4 -> showTextScalePicker()
                    5 -> showDpiPicker()
                    6 -> showIconStylePicker()
                    7 -> showWallpaperMenu()
                }
            }
            .setNegativeButton("SIMPAN & TUTUP", null)
            .show()
    }

    private fun showStatusBarMenu() {
        val showPill = prefs.getBoolean("show_pill", true)
        val items = arrayOf(
            "Tampilkan Status Music Pill: ${if (showPill) "ON" else "OFF"}",
            "Posisi: Kiri (Left)",
            "Posisi: Tengah (Center - One UI 9)",
            "Posisi: Kanan (Right)"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("STATUS BAR & MUSIC PILL")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> prefs.edit().putBoolean("show_pill", !showPill).apply()
                    1 -> prefs.edit().putString("pill_pos", "left").apply()
                    2 -> prefs.edit().putString("pill_pos", "center").apply()
                    3 -> prefs.edit().putString("pill_pos", "right").apply()
                }
                applyTheme()
            }
            .show()
    }

    private fun showWidgetManagerMenu() {
        val wCal = prefs.getBoolean("w_cal_bat", true)
        val wMusic = prefs.getBoolean("w_music", true)
        val wStatus = prefs.getBoolean("w_status", true)
        val wQuick = prefs.getBoolean("w_quick", true)
        val items = arrayOf(
            "Kalender & Baterai Dot-Matrix: ${if (wCal) "ON" else "OFF"}",
            "Media Deck (Music Player): ${if (wMusic) "ON" else "OFF"}",
            "System Status Card: ${if (wStatus) "ON" else "OFF"}",
            "Quick Tools (Flash/Sound/Wi-Fi): ${if (wQuick) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("MODULAR WIDGET DECK")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> prefs.edit().putBoolean("w_cal_bat", !wCal).apply()
                    1 -> prefs.edit().putBoolean("w_music", !wMusic).apply()
                    2 -> prefs.edit().putBoolean("w_status", !wStatus).apply()
                    3 -> prefs.edit().putBoolean("w_quick", !wQuick).apply()
                }
                applyTheme()
            }
            .show()
    }

    private fun showGridColsPicker() {
        val labels = arrayOf("4 Kolom (Standar)", "5 Kolom (Rapat)", "6 Kolom (Padat)")
        val values = intArrayOf(4, 5, 6)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("TATA LETAK GRID")
            .setItems(labels) { _, which ->
                prefs.edit().putInt("grid_cols", values[which]).apply()
                applyTheme()
            }
            .show()
    }

    private fun showIconScalePicker() {
        val labels = arrayOf("Kecil (80%)", "Normal (100%)", "Besar (120%)")
        val values = floatArrayOf(0.8f, 1.0f, 1.2f)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("UKURAN IKON")
            .setItems(labels) { _, which ->
                prefs.edit().putFloat("icon_scale", values[which]).apply()
                applyTheme()
            }
            .show()
    }

    private fun showTextScalePicker() {
        val labels = arrayOf("Kecil (0.85x)", "Sedang (1.0x)", "Besar (1.2x)")
        val values = floatArrayOf(0.85f, 1.0f, 1.2f)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("UKURAN TULISAN")
            .setItems(labels) { _, which ->
                prefs.edit().putFloat("text_scale", values[which]).apply()
                applyTheme()
            }
            .show()
    }

    private fun showDpiPicker() {
        val labels = arrayOf("360 dp (Padat / Besar)", "411 dp (Standar A56)", "450 dp (Lega / Tajam)")
        val values = floatArrayOf(1.1f, 1.0f, 0.9f)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("DPI LAYAR VIRTUAL")
            .setItems(labels) { _, which ->
                prefs.edit().putFloat("dpi_scale", values[which]).apply()
                Toast.makeText(this, "DPI virtual diperbarui!", Toast.LENGTH_SHORT).show()
                applyTheme()
            }
            .show()
    }

    private fun showIconStylePicker() {
        val showLabels = prefs.getBoolean("show_labels", true)
        val labels = arrayOf(
            "Nothing OS (Lingkaran Gelap Monokrom)",
            "Hitam-Putih Biasa",
            "Warna Asli Play Store",
            "Nama Aplikasi di Grid: ${if (showLabels) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("GAYA IKON")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> prefs.edit().putString("icon_style", "nothing").apply()
                    1 -> prefs.edit().putString("icon_style", "mono").apply()
                    2 -> prefs.edit().putString("icon_style", "original").apply()
                    3 -> prefs.edit().putBoolean("show_labels", !showLabels).apply()
                }
                applyTheme()
            }
            .show()
    }

    private fun showWallpaperMenu() {
        val wpMono = prefs.getBoolean("wp_mono", false)
        val items = arrayOf(
            "Pilih Foto HD dari Galeri HP",
            "Gunakan Wallpaper Bawaan / Live Wallpaper",
            "Layar Hitam Pekat (AMOLED)",
            "Ganti Warna Aksen",
            "Efek Hitam-Putih Wallpaper: ${if (wpMono) "ON" else "OFF"}"
        )

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("WALLPAPER HD & AKSEN")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> startActivityForResult(Intent(Intent.ACTION_PICK).apply { type = "image/*" }, REQ_PICK_WALLPAPER)
                    1 -> { prefs.edit().putString("wp_mode", "system").apply(); applyTheme() }
                    2 -> { prefs.edit().putString("wp_mode", "amoled").apply(); applyTheme() }
                    3 -> showColorPicker()
                    4 -> { prefs.edit().putBoolean("wp_mono", !wpMono).apply(); applyTheme() }
                }
            }
            .show()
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
                    input?.close()
                    output.close()
                    prefs.edit().putString("wp_mode", "gallery").apply()
                    applyTheme()
                    Toast.makeText(this, "Wallpaper HD dipasang!", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showColorPicker() {
        val names = arrayOf("Merah (Nothing)", "Putih (Minimal)", "Hijau (Neon)", "Biru (One UI)")
        val hexes = arrayOf("#D71921", "#FFFFFF", "#00FF88", "#0088FF")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("WARNA AKSEN")
            .setItems(names) { _, which ->
                prefs.edit().putString("accent_color", hexes[which]).apply()
                applyTheme()
            }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }
}

class DotMatrixClockView(context: Context) : View(context) {
    private var timeStr = "21:25"
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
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
    fun setTime(newTime: String) { if (timeStr != newTime) { timeStr = newTime; invalidate() } }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rows = 7
        val dotSpacing = height / (rows + 0.5f)
        val radius = dotSpacing * 0.36f
        var xOffset = radius * 1.5f
        for (ch in timeStr) {
            val grid = glyphs[ch] ?: continue
            val cols = grid[0].length
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (grid[r][c] == '1') {
                        canvas.drawCircle(xOffset + c * dotSpacing, (r + 0.6f) * dotSpacing, radius, paint)
                    }
                }
            }
            xOffset += (cols + 1.1f) * dotSpacing
        }
    }
}

class DotMatrixBatteryBarView(context: Context) : View(context) {
    private var level = 85
    private var accentColor = Color.parseColor("#D71921")
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2C2C2E") }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#48484A")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    fun setLevel(newLevel: Int) { level = newLevel.coerceIn(0, 100); invalidate() }
    fun setAccentColor(color: Int) { accentColor = color; fillPaint.color = color; invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRoundRect(RectF(2f, 2f, width - 2f, height - 2f), height / 2f, height / 2f, borderPaint)
        val cols = 16; val rows = 3; val padX = 14f; val padY = 8f
        val stepX = (width - padX * 2) / cols; val stepY = (height - padY * 2) / rows
        val radius = minOf(stepX, stepY) * 0.34f
        val filledCols = (cols * level / 100f).toInt()
        for (c in 0 until cols) {
            val p = if (c < filledCols) fillPaint else bgPaint
            for (r in 0 until rows) {
                canvas.drawCircle(padX + stepX * (c + 0.5f), padY + stepY * (r + 0.5f), radius, p)
            }
        }
    }
}

class MinimalIconView(context: Context, private val type: String) : View(context) {
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E5EA")
        style = Paint.Style.STROKE
        strokeWidth = 4.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E5EA")
        style = Paint.Style.FILL
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2f; val cy = h / 2f
        when (type) {
            "flash" -> {
                val path = Path().apply {
                    moveTo(cx - w * 0.18f, h * 0.16f); lineTo(cx + w * 0.18f, h * 0.16f)
                    lineTo(cx + w * 0.18f, h * 0.34f); lineTo(cx + w * 0.10f, h * 0.44f)
                    lineTo(cx + w * 0.10f, h * 0.84f); lineTo(cx - w * 0.10f, h * 0.84f)
                    lineTo(cx - w * 0.10f, h * 0.44f); lineTo(cx - w * 0.18f, h * 0.34f); close()
                }
                canvas.drawPath(path, fillPaint)
            }
            "sound" -> {
                canvas.drawRoundRect(RectF(cx - w * 0.14f, h * 0.22f, cx + w * 0.14f, h * 0.78f), 8f, 8f, strokePaint)
                canvas.drawLine(cx - w * 0.28f, h * 0.35f, cx - w * 0.28f, h * 0.65f, strokePaint)
                canvas.drawLine(cx + w * 0.28f, h * 0.35f, cx + w * 0.28f, h * 0.65f, strokePaint)
                canvas.drawLine(cx - w * 0.38f, h * 0.44f, cx - w * 0.38f, h * 0.56f, strokePaint)
                canvas.drawLine(cx + w * 0.38f, h * 0.44f, cx + w * 0.38f, h * 0.56f, strokePaint)
            }
            "wifi" -> {
                canvas.drawCircle(cx, h * 0.76f, w * 0.06f, fillPaint)
                canvas.drawArc(RectF(cx - w * 0.18f, h * 0.52f, cx + w * 0.18f, h * 0.88f), 220f, 100f, false, strokePaint)
                canvas.drawArc(RectF(cx - w * 0.33f, h * 0.34f, cx + w * 0.33f, h * 1.00f), 220f, 100f, false, strokePaint)
                canvas.drawArc(RectF(cx - w * 0.48f, h * 0.16f, cx + w * 0.48f, h * 1.12f), 220f, 100f, false, strokePaint)
            }
            "settings" -> {
                canvas.drawCircle(cx, cy, w * 0.16f, strokePaint)
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    canvas.drawLine(
                        (cx + Math.cos(angle) * w * 0.22f).toFloat(),
                        (cy + Math.sin(angle) * h * 0.22f).toFloat(),
                        (cx + Math.cos(angle) * w * 0.33f).toFloat(),
                        (cy + Math.sin(angle) * h * 0.33f).toFloat(),
                        strokePaint
                    )
                }
            }
        }
    }
}
