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
            set
