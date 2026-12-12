package com.example.safeway

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    // ======================= STATE =======================

    private val prefs by lazy { getSharedPreferences("safeway_data_v2", MODE_PRIVATE) }
    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val uiHandler = Handler(Looper.getMainLooper())

    private val campusCenter = GeoPoint(-7.2797, 112.7975)

    // Titik awal bawaan = Tower 2 ITS (-7.28524, 112.79570).
    private val towerTwoIts = GeoPoint(-7.28524, 112.79570)

    /** Titik awal rute yang sedang dipakai (isi kolom "Dari"). */
    private var currentLocation: GeoPoint = towerTwoIts

    /** Posisi GPS asli, hanya dipakai kalau memang berada di sekitar Surabaya. */
    private var gpsPoint: GeoPoint? = null
    private var selectedDestination: GeoPoint? = null
    private var selectedDestinationName: String = ""

    private var activeTab = 0 // 0 Beranda · 1 Peta · 2 Tanya AI · 3 Laporan · 4 Profil
    private var themeMode = "auto"
    private var currentLux = 180f
    private var isDark = false
    private var travelMode = "Motor"
    private var sosNumber = "112"
    private var isNavigating = false
    private var lastVibrateMs = 0L
    private var pendingCameraAction: String? = null
    private var pendingPhotoTaken = false
    private var pickingReportPoint = false
    private var pendingAiPhoto: Bitmap? = null
    private var pendingReportPoint: GeoPoint? = null
    private var routeLoading = false
    private var routeFromOsrm = false
    private val maxTripMeters = 60_000.0

    private val reports = mutableListOf<Report>()
    private val tripHistory = mutableListOf<TripRecord>()
    private val chatMessages = mutableListOf<ChatMessage>()
    private var routeOptions = listOf<RouteOption>()
    private var selectedRouteIndex = 0
    private var latestWeather: WeatherInfo? = null
    private var weatherLoading = true
    private var reportFilter = "Semua"
    private var historyFilter = "Minggu Ini"
    private var highlightReportId: String? = null

    // teks input rute (disimpan supaya tidak hilang saat halaman dibangun ulang)
    private var fromText = "Tower 2 ITS"
    private var toText = ""
    private var routeStatus = ""

    private val safeHavens = listOf(
        SafeHaven("Indomaret Keputih 24 Jam", "Minimarket 24 Jam", -7.289479825951152, 112.7982654846061),
        SafeHaven("Indomaret Perlimaan 24 Jam", "Minimarket 24 Jam", -7.29063057918691, 112.80123902693421),
        SafeHaven("Alfamidi Raya Mulyosari 24 Jam", "Minimarket 24 Jam", -7.269810098402691, 112.79692218149575),
        SafeHaven("Alfamidi A.R. Hakim 24 Jam", "Minimarket 24 Jam", -7.287637419829973, 112.77721166570797),
        SafeHaven("Alfamidi Grand Eastern 24 Jam", "Minimarket 24 Jam", -7.29086710990339, 112.811304),
        SafeHaven("Pos Bundaran ITS", "Pos Keamanan 24 Jam", -7.278848675785739, 112.79011070848073),
        SafeHaven("Alfamart Gebang 24 Jam", "Minimarket 24 Jam", -8.165596449962642, 113.684937223838)
    )

    private val quickDestinations = listOf(
        Triple("Keputih", "keputih", GeoPoint(-7.2912, 112.8024)),
        Triple("Gebang", "gebang", GeoPoint(-7.2845, 112.7892)),
        Triple("Mulyosari", "mulyosari", GeoPoint(-7.2678, 112.7964)),
        Triple("Galaxy Mall", "mall", GeoPoint(-7.2756, 112.7808))
    )

    // ======================= VIEWS =======================

    private lateinit var rootContainer: FrameLayout
    private lateinit var auroraView: Ui.AuroraBackground
    private lateinit var pageContainer: FrameLayout
    private lateinit var navHost: FrameLayout
    private lateinit var overlayHost: FrameLayout

    private var mainMapView: MapView? = null
    private var locationOverlay: MyLocationNewOverlay? = null
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null

    private var topInsetPx = 0
    private var bottomInsetPx = 0
    private var imeInsetPx = 0

    private val navBarDp = 64f
    private val navLiftDp = 22f

    // ======================= LAUNCHER =======================

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            locationOverlay?.enableMyLocation()
        }
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results[Manifest.permission.CAMERA] == true && action != null) {
            launchCamera(action)
        } else if (action != null) {
            toast("Izin kamera belum diberikan")
        }
    }

    private val cameraForAiLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            pendingAiPhoto = bitmap
            activeTab = 2
            renderActivePage()
            refreshNav()
            showPhotoCaptionSheet(bitmap)
        } else {
            toast("Pengambilan foto dibatalkan")
        }
    }

    private val cameraForReportLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        pendingPhotoTaken = bitmap != null
        showReportSheet(pendingReportPoint ?: currentLocation, pendingPhotoTaken)
    }

    // ======================= LIFECYCLE =======================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()

        val appCtx = applicationContext
        Configuration.getInstance().load(appCtx, appCtx.getSharedPreferences("osmdroid_cfg", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = "SafeWayITS/3.0 (${appCtx.packageName})"

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        loadPersistedState()
        setupSensors()

        rootContainer = findViewById(R.id.rootContainer)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            if (statusBars.top > 0) {
                topInsetPx = statusBars.top
            }
            if (ime.bottom == 0 && navBars.bottom > 0) {
                bottomInsetPx = navBars.bottom
            }
            imeInsetPx = ime.bottom

            applyInsetPadding()
            insets
        }

        onBackPressedDispatcher.addCallback(this) {
            when {
                ::overlayHost.isInitialized && overlayHost.childCount > 0 -> dismissOverlay()
                pickingReportPoint -> {
                    pickingReportPoint = false
                    renderActivePage()
                }
                activeTab != 0 -> switchTab(0)
                else -> finish()
            }
        }

        rebuildShell()
        requestNeededPermissions()
        refreshWeather()
    }

    override fun onResume() {
        super.onResume()
        lightSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        mainMapView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        mainMapView?.onPause()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_LIGHT) {
            currentLux = event.values[0]
            val newDark = computeIsDark()
            if (newDark != isDark) {
                isDark = newDark
                rebuildShell()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun setupSensors() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    }

    private fun computeIsDark(): Boolean = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> currentLux < 35f
    }

    // ======================= DATA =======================

    private fun loadPersistedState() {
        themeMode = prefs.getString("theme_mode", "auto") ?: "auto"
        travelMode = prefs.getString("default_mode", "Motor") ?: "Motor"
        sosNumber = prefs.getString("sos_number", "112") ?: "112"
        isDark = computeIsDark()

        reports.clear()
        val repJson = prefs.getString("reports_json", null)
        if (repJson != null) {
            try {
                val arr = JSONArray(repJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    reports.add(
                        Report(
                            o.getString("id"), o.getString("category"), o.getString("title"),
                            o.getString("description"), o.getDouble("lat"), o.getDouble("lon"),
                            o.getLong("timestamp")
                        )
                    )
                }
            } catch (_: Exception) {
                reports.clear()
            }
        }
        if (reports.isEmpty()) {
            val now = System.currentTimeMillis()
            reports.addAll(
                listOf(
                    Report("r1", "Gelap", "PJU Mati Tikungan Keputih", "Lampu jalan padam sekitar 80 meter di dekat gang kos.", -7.2888, 112.8015, now - 3_600_000L * 2),
                    Report("r2", "Sepi", "Jalur Belakang Teknik Sipil", "Minim aktivitas kendaraan setelah pukul 21.30 WIB.", -7.2775, 112.7932, now - 3_600_000L * 5),
                    Report("r3", "Jalan Rusak", "Lubang Jalan Gebang Lor", "Aspal berlubang cukup dalam di sisi kiri jalan.", -7.2842, 112.7918, now - 3_600_000L * 14),
                    Report("r4", "Rawan", "Area Parkir Minim Penerangan", "Disarankan lewat jalur utama Mulyosari saat larut.", -7.2721, 112.7955, now - 3_600_000L * 26)
                )
            )
            saveReports()
        }

        tripHistory.clear()
        val tripJson = prefs.getString("trips_json", null)
        if (tripJson != null) {
            try {
                val arr = JSONArray(tripJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    tripHistory.add(
                        TripRecord(
                            o.getString("id"), o.getString("destination"), o.getString("mode"),
                            o.getDouble("distanceKm"), o.getInt("durationMin"),
                            o.getInt("safetyScore"), o.getLong("timestamp")
                        )
                    )
                }
            } catch (_: Exception) {
                tripHistory.clear()
            }
        }
        if (tripHistory.isEmpty()) {
            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L
            tripHistory.addAll(
                listOf(
                    TripRecord("t1", "Keputih (Via Pos Aman)", "Motor", 2.4, 7, 92, now - 3_600_000L * 3),
                    TripRecord("t2", "Gebang Putih", "Jalan Kaki", 1.5, 18, 88, now - dayMs * 2),
                    TripRecord("t3", "Mulyosari Raya", "Motor", 3.1, 9, 90, now - dayMs * 5),
                    TripRecord("t4", "Galaxy Mall", "Sepeda", 3.8, 15, 85, now - dayMs * 16)
                )
            )
            saveTrips()
        }

        if (chatMessages.isEmpty()) {
            chatMessages.add(
                ChatMessage(
                    "Halo! Aku SafeWay AI. Tanya soal rute pulang di sekitar ITS, atau kirim foto jalan supaya aku cek kondisinya.",
                    isUser = false,
                    time = formatTime(System.currentTimeMillis())
                )
            )
        }
    }

    private fun saveReports() {
        val arr = JSONArray()
        reports.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("category", it.category).put("title", it.title)
                    .put("description", it.description).put("lat", it.lat).put("lon", it.lon)
                    .put("timestamp", it.timestamp)
            )
        }
        prefs.edit().putString("reports_json", arr.toString()).apply()
    }

    private fun saveTrips() {
        val arr = JSONArray()
        tripHistory.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("destination", it.destination).put("mode", it.mode)
                    .put("distanceKm", it.distanceKm).put("durationMin", it.durationMin)
                    .put("safetyScore", it.safetyScore).put("timestamp", it.timestamp)
            )
        }
        prefs.edit().putString("trips_json", arr.toString()).apply()
    }

    private fun profile() = getSharedPreferences("safeway_profile", MODE_PRIVATE)
    private fun userName() = profile().getString("name", null) ?: "Tiara"
    private fun firstName() = userName().substringBefore(' ')

    /**
     * Satu-satunya jalan masuk laporan baru.
     * Laporan langsung masuk daftar, tersimpan, lalu halaman Laporan dibuka otomatis.
     */
    private fun addReport(category: String, title: String, note: String, point: GeoPoint, withPhoto: Boolean) {
        val id = UUID.randomUUID().toString()
        val finalTitle = title.trim().ifEmpty { reportTitleFor(category) }
        val desc = note.trim().ifEmpty {
            if (withPhoto) "Dilaporkan dengan bukti foto kamera." else "Dilaporkan dari titik yang dipilih pengguna."
        }
        reports.add(
            0,
            Report(
                id = id,
                category = category,
                title = finalTitle,
                description = desc,
                lat = point.latitude,
                lon = point.longitude,
                timestamp = System.currentTimeMillis()
            )
        )
        saveReports()
        highlightReportId = id
        reportFilter = "Semua"
        pendingPhotoTaken = false

        // laporan baru langsung terlihat di tab Laporan
        activeTab = 3
        renderActivePage()
        refreshNav()
        toast("\"$finalTitle\" masuk ke daftar Laporan")
        uiHandler.postDelayed({
            if (highlightReportId == id) {
                highlightReportId = null
                if (activeTab == 3) renderActivePage()
            }
        }, 6000L)
    }

    private fun reportTitleFor(category: String): String = when (category) {
        "Gelap" -> "Titik Gelap Sekitar ITS"
        "Sepi" -> "Area Sepi Sekitar ITS"
        "Rawan" -> "Titik Rawan Sekitar ITS"
        else -> "Jalan Rusak Sekitar ITS"
    }

    private fun deleteReport(rep: Report) {
        reports.removeAll { it.id == rep.id }
        saveReports()
        renderActivePage()
        toast("Laporan dihapus")
    }

    // ======================= SHELL =======================

    private fun rebuildShell() {
        isDark = computeIsDark()
        val theme = Ui.palette(isDark)

        rootContainer.removeAllViews()
        rootContainer.setBackgroundColor(theme.bg)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark

        auroraView = Ui.AuroraBackground(this, isDark)
        rootContainer.addView(
            auroraView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        pageContainer = FrameLayout(this)
        rootContainer.addView(
            pageContainer,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        navHost = FrameLayout(this).apply { clipChildren = false }
        rootContainer.addView(
            navHost,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        overlayHost = FrameLayout(this)
        rootContainer.addView(
            overlayHost,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        applyInsetPadding()
        renderActivePage()
        refreshNav()
    }

    private fun applyInsetPadding() {
        if (!::pageContainer.isInitialized) return
        val keyboardOpen = imeInsetPx > bottomInsetPx + d(40f)
        navHost.visibility = if (keyboardOpen) View.GONE else View.VISIBLE
        val bottomPad = if (keyboardOpen) imeInsetPx else d(navBarDp + 10f) + bottomInsetPx
        pageContainer.setPadding(0, 0, 0, bottomPad)
    }

    private fun switchTab(index: Int) {
        if (activeTab == index) return
        activeTab = index
        renderActivePage()
        refreshNav()
    }

    private fun renderActivePage() {
        if (!::pageContainer.isInitialized) return
        val theme = Ui.palette(isDark)
        pageContainer.removeAllViews()
        val page = when (activeTab) {
            0 -> buildHomePage(theme)
            1 -> buildMapPage(theme)
            2 -> buildAiPage(theme)
            3 -> buildFeedPage(theme)
            else -> buildProfilePage(theme)
        }
        pageContainer.addView(
            page,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        Fx.fonts(page)
        Fx.enter(page)
    }

    // ======================= BOTTOM NAV =======================

    private fun refreshNav() {
        if (!::navHost.isInitialized) return
        navHost.removeAllViews()
        navHost.addView(buildBottomNav(Ui.palette(isDark)))
    }

    private fun buildBottomNav(theme: AppTheme): View {
        val wrap = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                d(navLiftDp) + d(navBarDp) + bottomInsetPx
            )
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.liquidGlass(this@MainActivity, isDark, 28f)
            elevation = d(12f).toFloat()
            setPadding(d(6f), 0, d(6f), 0)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                d(navBarDp),
                Gravity.BOTTOM
            ).apply {
                setMargins(d(14f), 0, d(14f), bottomInsetPx + d(6f))
            }
        }

        val items = listOf(
            Triple(0, "Beranda", "home"),
            Triple(1, "Peta", "map"),
            Triple(2, "", ""),              // slot kosong untuk tombol tengah
            Triple(3, "Laporan", "alert"),
            Triple(4, "Profil", "user")
        )

        items.forEach { (index, label, icon) ->
            if (index == 2) {
                bar.addView(View(this), LinearLayout.LayoutParams(0, d(1f), 1.15f))
                return@forEach
            }
            val selected = activeTab == index
            val tint = if (selected) theme.primary else theme.textMuted
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    Fx.bounce(it)
                    switchTab(index)
                }
            }
            val badge = FrameLayout(this).apply {
                background = if (selected) Ui.pill(theme.primarySoft, 13f, ctx = this@MainActivity) else null
                layoutParams = LinearLayout.LayoutParams(d(42f), d(26f))
                addView(
                    Ui.iconView(this@MainActivity, icon, tint),
                    FrameLayout.LayoutParams(d(19f), d(19f), Gravity.CENTER)
                )
            }
            slot.addView(badge)
            slot.addView(TextView(this).apply {
                text = label
                textSize = 9.5f
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(tint)
                if (selected) setTypeface(null, Typeface.BOLD)
                setPadding(0, d(3f), 0, 0)
            })
            bar.addView(slot)
        }
        wrap.addView(bar)

        // tombol tengah: Tanya AI
        val fabSize = d(56f)
        val fab = FrameLayout(this).apply {
            background = Ui.gradientCircle(theme.primaryBright, theme.primaryDark)
            elevation = d(16f).toFloat()
            layoutParams = FrameLayout.LayoutParams(fabSize, fabSize, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            addView(
                Ui.iconView(this@MainActivity, "ask", Color.WHITE),
                FrameLayout.LayoutParams(d(25f), d(25f), Gravity.CENTER)
            )
            setOnClickListener {
                Fx.bounce(it)
                switchTab(2)
            }
        }
        if (activeTab == 2) {
            fab.scaleX = 1.06f
            fab.scaleY = 1.06f
        }
        wrap.addView(fab)

        val fabLabel = TextView(this).apply {
            text = "Tanya AI"
            textSize = 9.5f
            gravity = Gravity.CENTER
            elevation = d(17f).toFloat()
            setTextColor(if (activeTab == 2) theme.primary else theme.textMuted)
            if (activeTab == 2) setTypeface(null, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = bottomInsetPx + d(16f) }
        }
        wrap.addView(fabLabel)

        Fx.fonts(wrap)
        return wrap
    }

    // ======================= HELPER UI =======================

    private fun d(v: Float): Int = Ui.dp(this, v)

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun colBox(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun rowBox(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun glassCard(radius: Float = 26f, pad: Float = 16f): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.liquidGlass(this@MainActivity, isDark, radius)
        setPadding(d(pad), d(pad), d(pad), d(pad))
    }

    private fun lp(
        width: Int = ViewGroup.LayoutParams.MATCH_PARENT,
        height: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
        weight: Float = 0f,
        top: Float = 0f,
        bottom: Float = 0f,
        start: Float = 0f,
        end: Float = 0f
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height, weight).apply {
        setMargins(d(start), d(top), d(end), d(bottom))
    }

    private fun sectionTitle(title: String, theme: AppTheme, action: String? = null, onAction: (() -> Unit)? = null): View {
        val row = rowBox()
        row.addView(
            tv(title, 15.5f, theme.textPrimary, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (action != null) {
            row.addView(tv(action, 12f, theme.primary, true).apply {
                setPadding(d(10f), d(6f), d(4f), d(6f))
                setOnClickListener { onAction?.invoke() }
            })
        }
        return row
    }

    private fun primaryButton(label: String, theme: AppTheme, icon: String? = null, onClick: () -> Unit): View {
        val btn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 20f)
            elevation = d(4f).toFloat()
            setPadding(d(16f), d(13f), d(16f), d(13f))
            setOnClickListener {
                Fx.bounce(it)
                onClick()
            }
        }
        if (icon != null) {
            btn.addView(
                Ui.iconView(this, icon, Color.WHITE),
                LinearLayout.LayoutParams(d(17f), d(17f)).apply { marginEnd = d(8f) }
            )
        }
        btn.addView(tv(label, 13.5f, Color.WHITE, true))
        return btn
    }

    private fun ghostButton(label: String, theme: AppTheme, icon: String? = null, onClick: () -> Unit): View {
        val btn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.glassChip(this@MainActivity, isDark, 18f, Ui.withAlpha(theme.primary, 90))
            setPadding(d(14f), d(12f), d(14f), d(12f))
            setOnClickListener {
                Fx.bounce(it)
                onClick()
            }
        }
        if (icon != null) {
            btn.addView(
                Ui.iconView(this, icon, theme.primary),
                LinearLayout.LayoutParams(d(16f), d(16f)).apply { marginEnd = d(7f) }
            )
        }
        btn.addView(tv(label, 12.5f, theme.primary, true))
        return btn
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun topPadding(): Int = (if (topInsetPx > 0) topInsetPx else d(28f)) + d(10f)

    private fun scrollPage(theme: AppTheme, build: (LinearLayout) -> Unit): View {
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        val content = colBox().apply {
            setPadding(d(18f), topPadding(), d(18f), d(26f))
        }
        build(content)
        scroll.addView(
            content,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        return scroll
    }

    // ======================= OVERLAY (LIQUID GLASS) =======================

    private fun dismissOverlay() {
        if (!::overlayHost.isInitialized || overlayHost.childCount == 0) return
        val child = overlayHost.getChildAt(overlayHost.childCount - 1)
        child.animate().alpha(0f).setDuration(140).withEndAction {
            overlayHost.removeView(child)
        }.start()
    }

    /** Panel kaca yang muncul dari bawah; pengganti AlertDialog. */
    private fun showGlassSheet(
        title: String,
        subtitle: String?,
        theme: AppTheme,
        build: (LinearLayout) -> Unit
    ) {
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(if (isDark) 160 else 110, 6, 20, 14))
            isClickable = true
            setOnClickListener { dismissOverlay() }
        }

        val panel = colBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 30f)
            elevation = d(20f).toFloat()
            setPadding(d(20f), d(18f), d(20f), d(18f))
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply { setMargins(d(12f), d(12f), d(12f), bottomInsetPx + d(12f)) }
        }

        panel.addView(View(this).apply {
            background = Ui.pill(Ui.withAlpha(theme.textMuted, 110), 3f, ctx = this@MainActivity)
            layoutParams = LinearLayout.LayoutParams(d(42f), d(4f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = d(12f)
            }
        })
        panel.addView(tv(title, 18f, theme.textPrimary, true))
        if (subtitle != null) {
            panel.addView(tv(subtitle, 12.5f, theme.textSecondary), lp(top = 3f, bottom = 4f))
        }

        val body = colBox()
        build(body)
        panel.addView(body, lp(top = 10f))

        scrim.addView(panel)
        scrim.alpha = 0f
        overlayHost.addView(
            scrim,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        scrim.animate().alpha(1f).setDuration(170).start()
        panel.translationY = d(40f).toFloat()
        panel.animate().translationY(0f).setDuration(240).start()
        Fx.fonts(panel)
    }

    private fun showGlassConfirm(
        title: String,
        message: String,
        confirmLabel: String,
        theme: AppTheme,
        danger: Boolean = false,
        onConfirm: () -> Unit
    ) {
        showGlassSheet(title, message, theme) { body ->
            val row = rowBox()
            row.addView(
                ghostButton("Batal", theme) { dismissOverlay() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val confirm = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = if (danger) Ui.pill(theme.danger, 20f, ctx = this@MainActivity)
                else Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 20f)
                setPadding(d(16f), d(13f), d(16f), d(13f))
                addView(tv(confirmLabel, 13.5f, Color.WHITE, true))
                setOnClickListener {
                    dismissOverlay()
                    onConfirm()
                }
            }
            row.addView(
                confirm,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginStart = d(10f) }
            )
            body.addView(row)
        }
    }

    // ======================= TAB 0: BERANDA =======================

    private fun buildHomePage(theme: AppTheme): View = scrollPage(theme) { content ->
        // --- header ---
        val header = rowBox()
        header.addView(
            Ui.circleIconBadge(this, "back", 40, Ui.withAlpha(theme.surface, if (isDark) 90 else 200), theme.primary, 0.42f).apply {
                layoutParams = LinearLayout.LayoutParams(d(40f), d(40f))
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, WelcomeActivity::class.java))
                    finish()
                }
            }
        )
        val greet = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(12f)
            }
        }
        greet.addView(tv("${greetingWord()}, ${firstName()}", 18f, theme.textPrimary, true))
        greet.addView(tv("Surabaya · Kampus ITS", 12f, theme.textSecondary))
        header.addView(greet)

        header.addView(TextView(this).apply {
            text = "${currentLux.toInt()} lx"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.primary)
            background = Ui.glassChip(this@MainActivity, isDark, 14f)
            setPadding(d(10f), d(6f), d(10f), d(6f))
        })
        header.addView(View(this).apply {
            background = Ui.femaleAvatar(theme)
            layoutParams = LinearLayout.LayoutParams(d(40f), d(40f)).apply { marginStart = d(8f) }
            setOnClickListener {
                Fx.bounce(it)
                switchTab(4)
            }
        })
        content.addView(header)

        // --- kartu skor keamanan area ---
        val score = areaSafetyScore()
        val hero = glassCard(28f, 18f).apply { layoutParams = lp(top = 16f) }

        val heroTop = rowBox()
        val ringWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(d(104f), d(104f))
        }
        val ring = Ui.ScoreRing(this, theme)
        ringWrap.addView(
            ring,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        val ringText = colBox().apply {
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ringText.addView(tv("$score", 28f, Ui.scoreColor(theme, score), true).apply { gravity = Gravity.CENTER })
        ringText.addView(tv("dari 100", 10f, theme.textMuted).apply { gravity = Gravity.CENTER })
        ringWrap.addView(ringText)
        ring.setScore(score, animate = true)
        heroTop.addView(ringWrap)

        val heroInfo = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(14f)
            }
        }
        heroInfo.addView(tv("SKOR AREA SEKARANG", 10f, theme.textMuted, true).apply { letterSpacing = 0.08f })
        heroInfo.addView(tv(scoreLabel(score), 19f, theme.textPrimary, true), lp(top = 2f))
        heroInfo.addView(tv(scoreHint(score), 12f, theme.textSecondary), lp(top = 3f))
        heroInfo.addView(
            TextView(this).apply {
                text = "Lihat rincian skor"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.primary)
                background = Ui.glassChip(this@MainActivity, isDark, 12f)
                setPadding(d(10f), d(6f), d(10f), d(6f))
                setOnClickListener { showScoreBreakdown(theme, score) }
            },
            lp(width = ViewGroup.LayoutParams.WRAP_CONTENT, top = 8f)
        )
        heroTop.addView(heroInfo)
        hero.addView(heroTop)

        val statRow = rowBox().apply { layoutParams = lp(top = 14f) }
        statRow.addView(
            miniStat(theme, "safehouse", "${safeHavens.size}", "Pos aman"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        statRow.addView(
            miniStat(theme, "alert", "${nearbyReports(600.0).size}", "Titik rawan"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
        )
        statRow.addView(
            miniStat(theme, "clock", if (isNightHour()) "Malam" else "Siang", "Waktu"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
        )
        hero.addView(statRow)

        hero.addView(
            primaryButton("Cari Rute Pulang", theme, "route") { switchTab(1) },
            lp(top = 14f)
        )
        content.addView(hero)

        // --- cuaca (nyambung ke rute) ---
        content.addView(buildWeatherCard(theme), lp(top = 14f))

        // --- tujuan cepat ---
        content.addView(sectionTitle("Tujuan Pulang Cepat", theme), lp(top = 20f, bottom = 10f))
        val quickCard = glassCard(24f, 12f)
        val quickRow = rowBox()
        quickDestinations.forEach { (name, iconType, point) ->
            val item = colBox().apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(d(2f), d(6f), d(2f), d(6f))
                setOnClickListener {
                    Fx.bounce(it)
                    selectDestination(point, name)
                    switchTab(1)
                }
            }
            item.addView(
                Ui.squareIconBadge(this, iconType, 50, theme.primarySoft, theme.primary, 16f, 0.46f)
                    .apply { layoutParams = LinearLayout.LayoutParams(d(50f), d(50f)) }
            )
            item.addView(tv(name, 11.5f, theme.textPrimary, true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, d(7f), 0, 0)
            })
            quickRow.addView(item)
        }
        quickCard.addView(quickRow)
        content.addView(quickCard)

        // --- aksi cepat ---
        content.addView(sectionTitle("Aksi Cepat", theme), lp(top = 20f, bottom = 10f))
        val actionRow = rowBox()
        actionRow.addView(
            actionTile(theme, "pin", "Lapor Titik", "Pilih titik di peta") { startReportPicking() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        actionRow.addView(
            actionTile(theme, "share", "Bagikan Lokasi", "Kirim ke teman") { shareLiveLocation() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(10f) }
        )
        content.addView(actionRow)

        val actionRow2 = rowBox().apply { layoutParams = lp(top = 10f) }
        actionRow2.addView(
            actionTile(theme, "ask", "Tanya AI", "Cek kondisi jalan") { switchTab(2) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        actionRow2.addView(
            actionTile(theme, "sos", "SOS Darurat", "Telepon $sosNumber", danger = true) { triggerSos() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(10f) }
        )
        content.addView(actionRow2)

        // --- laporan terbaru ---
        content.addView(
            sectionTitle("Laporan Terbaru", theme, "Lihat semua") { switchTab(3) },
            lp(top = 20f, bottom = 10f)
        )
        val recent = reports.sortedByDescending { it.timestamp }.take(3)
        if (recent.isEmpty()) {
            content.addView(glassCard(22f, 16f).apply {
                addView(tv("Belum ada laporan. Jadilah yang pertama melapor.", 12.5f, theme.textSecondary))
            })
        } else {
            recent.forEachIndexed { idx, rep ->
                content.addView(reportCard(theme, rep, compact = true), lp(top = if (idx == 0) 0f else 8f))
            }
        }
    }

    private fun miniStat(theme: AppTheme, icon: String, value: String, label: String): View {
        val box = colBox().apply {
            background = Ui.glassTile(this@MainActivity, isDark, 16f)
            setPadding(d(10f), d(10f), d(10f), d(10f))
        }
        box.addView(
            Ui.iconView(this, icon, theme.primary),
            LinearLayout.LayoutParams(d(16f), d(16f))
        )
        box.addView(tv(value, 14.5f, theme.textPrimary, true), lp(top = 6f))
        box.addView(tv(label, 10.5f, theme.textMuted))
        return box
    }

    private fun actionTile(
        theme: AppTheme,
        icon: String,
        title: String,
        subtitle: String,
        danger: Boolean = false,
        onClick: () -> Unit
    ): View {
        val accent = if (danger) theme.danger else theme.primary
        val soft = if (danger) theme.dangerSoft else theme.primarySoft
        val box = colBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 22f)
            setPadding(d(14f), d(14f), d(14f), d(14f))
            setOnClickListener {
                Fx.bounce(it)
                onClick()
            }
        }
        box.addView(
            Ui.squareIconBadge(this, icon, 38, soft, accent, 12f, 0.5f)
                .apply { layoutParams = LinearLayout.LayoutParams(d(38f), d(38f)) }
        )
        box.addView(tv(title, 13.5f, theme.textPrimary, true), lp(top = 10f))
        box.addView(tv(subtitle, 11f, theme.textMuted), lp(top = 1f))
        return box
    }

    private fun greetingWord(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }

    private fun isNearSurabaya(p: GeoPoint): Boolean =
        distanceMeters(campusCenter, p) <= 80_000.0

    private fun isNightHour(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 18 || h < 5
    }

    private fun nearbyReports(radiusM: Double): List<Report> =
        reports.filter { distanceMeters(currentLocation, GeoPoint(it.lat, it.lon)) <= radiusM }

    private fun areaSafetyScore(): Int {
        var score = 100
        nearbyReports(600.0).forEach {
            score -= when (it.category) {
                "Rawan" -> 14
                "Gelap" -> 9
                "Sepi" -> 7
                else -> 4
            }
        }
        score += safeHavens.count { distanceMeters(currentLocation, GeoPoint(it.lat, it.lon)) <= 700.0 } * 4
        if (isNightHour()) score -= 8
        if (currentLux < 25f) score -= 5
        if (latestWeather?.isRainy == true) score -= 5
        return score.coerceIn(20, 100)
    }

    private fun scoreLabel(score: Int): String = when {
        score >= 80 -> "Area Aman"
        score >= 60 -> "Cukup Aman"
        else -> "Perlu Waspada"
    }

    private fun scoreHint(score: Int): String = when {
        score >= 80 -> "Kondisi sekitarmu mendukung untuk pulang."
        score >= 60 -> "Pilih jalur utama dan hindari gang gelap."
        else -> "Sebaiknya pulang bersama teman atau lewat pos aman."
    }

    private fun showScoreBreakdown(theme: AppTheme, score: Int) {
        showGlassSheet("Rincian Skor Area", "Skor $score/100 dihitung dari kondisi di sekitarmu.", theme) { body ->
            fun line(label: String, value: String, color: Int) {
                val row = rowBox().apply {
                    background = Ui.glassTile(this@MainActivity, isDark, 14f)
                    setPadding(d(12f), d(11f), d(12f), d(11f))
                    layoutParams = lp(bottom = 8f)
                }
                row.addView(
                    tv(label, 12.5f, theme.textSecondary),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(tv(value, 12.5f, color, true))
                body.addView(row)
            }

            line("Titik dasar", "100", theme.textPrimary)
            val near = nearbyReports(600.0)
            if (near.isEmpty()) {
                line("Laporan dalam radius 600 m", "tidak ada", theme.primary)
            } else {
                Ui.reportCategories.forEach { cat ->
                    val count = near.count { it.category == cat }
                    if (count > 0) {
                        val minus = count * when (cat) {
                            "Rawan" -> 14; "Gelap" -> 9; "Sepi" -> 7; else -> 4
                        }
                        line("$count laporan ${Ui.categoryLabel(cat).lowercase(Locale.getDefault())}", "-$minus", theme.danger)
                    }
                }
            }
            val havens = safeHavens.count { distanceMeters(currentLocation, GeoPoint(it.lat, it.lon)) <= 700.0 }
            line("$havens pos aman 24 jam di dekatmu", "+${havens * 4}", theme.primary)
            if (isNightHour()) line("Waktu malam", "-8", theme.warning)
            if (currentLux < 25f) line("Sensor cahaya gelap (${currentLux.toInt()} lx)", "-5", theme.warning)
            if (latestWeather?.isRainy == true) line("Cuaca hujan (jalan licin)", "-5", theme.warning)

            body.addView(
                tv(
                    "Skor ini memakai laporan pengguna SafeWay, jarak ke pos aman, jam, sensor cahaya, dan cuaca. Bukan data resmi penerangan kota.",
                    11f, theme.textMuted
                ),
                lp(top = 4f, bottom = 12f)
            )
            body.addView(primaryButton("Mengerti", theme) { dismissOverlay() })
        }
    }

    // ======================= CUACA =======================

    private fun refreshWeather() {
        weatherLoading = true
        WeatherClient.fetchSurabayaWeather { info ->
            latestWeather = info
            weatherLoading = false
            if (activeTab == 0 || activeTab == 1) renderActivePage()
        }
    }

    private fun weatherKind(info: WeatherInfo?): String {
        val c = info?.condition ?: return "cloud"
        return when {
            c.contains("Petir", true) -> "storm"
            c.contains("Hujan", true) || c.contains("Gerimis", true) -> "rain"
            c.contains("Kabut", true) -> "fog"
            c.contains("Cerah", true) && !c.contains("Berawan", true) -> "sun"
            else -> "cloud"
        }
    }

    private fun buildWeatherCard(theme: AppTheme): View {
        val info = latestWeather
        val kind = weatherKind(info)
        val card = glassCard(26f, 16f)

        val head = rowBox()
        head.addView(
            tv("CUACA SURABAYA", 10f, theme.textMuted, true).apply { letterSpacing = 0.08f },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        head.addView(
            Ui.circleIconBadge(this, "refresh", 28, theme.primarySoft, theme.primary, 0.5f).apply {
                layoutParams = LinearLayout.LayoutParams(d(28f), d(28f))
                setOnClickListener {
                    Fx.bounce(it)
                    toast("Memuat cuaca terbaru...")
                    refreshWeather()
                }
            }
        )
        card.addView(head)

        val banner = Ui.WeatherBannerView(this, kind, isDark, isNightHour())
        card.addView(banner, lp(height = d(84f), top = 12f))

        val main = rowBox().apply { layoutParams = lp(top = 12f) }
        main.addView(
            tv(
                if (info != null) "${info.tempCelsius}°C" else if (weatherLoading) "--°C" else "--",
                38f, theme.textPrimary, true
            ),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        main.addView(
            Ui.squareIconBadge(this, kind, 52, theme.primarySoft, theme.primary, 17f, 0.56f)
                .apply { layoutParams = LinearLayout.LayoutParams(d(52f), d(52f)) }
        )
        card.addView(main)

        return card
    }

    // ======================= TAB 1: PETA =======================

    private fun buildMapPage(theme: AppTheme): View {
        val root = FrameLayout(this)

        val map = MapView(this).apply {
            setTileSource(createCleanTileSource(isDark))
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(15.5)
            controller.setCenter(selectedDestination ?: currentLocation)
        }

        val myLoc = object : MyLocationNewOverlay(GpsMyLocationProvider(this), map) {
            override fun onLocationChanged(location: Location?, source: org.osmdroid.views.overlay.mylocation.IMyLocationProvider?) {
                super.onLocationChanged(location, source)
                if (location != null) {
                    val fix = GeoPoint(location.latitude, location.longitude)
                    // Emulator sering melaporkan Mountain View (±13.500 km dari Surabaya).
                    // Fix seperti itu diabaikan supaya titik awal tetap masuk akal.
                    if (isNearSurabaya(fix)) {
                        gpsPoint = fix
                        uiHandler.post { checkHazardProximity(fix) }
                    }
                }
            }
        }
        val dot = Ui.myLocationBitmap(this, theme.primary)
        myLoc.setPersonIcon(dot)
        myLoc.setPersonAnchor(0.5f, 0.5f)
        myLoc.setDirectionArrow(dot, dot)
        myLoc.setDirectionAnchor(0.5f, 0.5f)
        myLoc.enableMyLocation()
        locationOverlay = myLoc
        map.overlays.add(myLoc)

        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return true
                if (pickingReportPoint) {
                    pickingReportPoint = false
                    pendingReportPoint = p
                    renderActivePage()
                    showReportSheet(p, false)
                    return true
                }
                if (!isNavigating) {
                    toText = String.format(Locale.US, "%.5f, %.5f", p.latitude, p.longitude)
                    selectDestination(p, "Titik Peta")
                    renderActivePage()
                }
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null) showReportSheet(p, false)
                return true
            }
        }))

        drawRoutesOn(map)
        populateMarkersOn(map)
        mainMapView = map
        root.addView(
            map,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        root.addView(buildMapTopPanel(theme, map))
        root.addView(buildMapBottomSheet(theme))
        return root
    }

    private fun buildMapTopPanel(theme: AppTheme, map: MapView): View {
        val top = colBox().apply {
            setPadding(d(14f), topPadding(), d(14f), 0)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        // baris 1: lokasi saya, moda, SOS
        val actionBar = rowBox()
        actionBar.addView(
            Ui.circleIconBadge(this, "locate", 42, theme.surface, theme.primary, 0.48f).apply {
                elevation = d(5f).toFloat()
                layoutParams = LinearLayout.LayoutParams(d(42f), d(42f))
                setOnClickListener {
                    Fx.bounce(it)
                    map.controller.animateTo(gpsPoint ?: currentLocation)
                    map.controller.setZoom(16.5)
                }
            }
        )

        val modeBox = rowBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 20f)
            elevation = d(5f).toFloat()
            setPadding(d(4f), d(4f), d(4f), d(4f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(8f)
                marginEnd = d(8f)
            }
        }
        listOf("Motor" to "motor", "Jalan Kaki" to "walk", "Sepeda" to "bike").forEach { (mode, icon) ->
            val active = travelMode == mode
            val tint = if (active) Color.WHITE else theme.textSecondary
            val item = colBox().apply {
                gravity = Gravity.CENTER
                background = if (active) Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 16f) else null
                setPadding(0, d(5f), 0, d(5f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    Fx.bounce(it)
                    travelMode = mode
                    prefs.edit().putString("default_mode", mode).apply()
                    selectedDestination?.let { dest -> computeRoutesTo(dest, selectedDestinationName) }
                    renderActivePage()
                }
            }
            item.addView(
                Ui.iconView(this, icon, tint),
                LinearLayout.LayoutParams(d(18f), d(18f))
            )
            item.addView(tv(mode, 9.5f, tint, active).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, d(2f), 0, 0)
            })
            modeBox.addView(item)
        }
        actionBar.addView(modeBox)

        actionBar.addView(TextView(this).apply {
            text = "SOS"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = Ui.pill(theme.danger, 21f, ctx = this@MainActivity)
            elevation = d(5f).toFloat()
            layoutParams = LinearLayout.LayoutParams(d(46f), d(42f))
            setOnClickListener {
                Fx.bounce(it)
                triggerSos()
            }
        })
        top.addView(actionBar)

        // baris 2: kartu Dari / Ke
        val card = glassCard(20f, 11f).apply {
            elevation = d(6f).toFloat()
            layoutParams = lp(top = 8f)
        }

        val inputs = rowBox()
        val fields = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val fromField = routeField(theme, "Dari", fromText, "Tower 2 ITS / Lokasiku / nama tempat", theme.primary) { value ->
            fromText = value
        }

        val suggestionsBox = colBox().apply {
            background = Ui.glassTile(this@MainActivity, isDark, 16f)
            setPadding(d(10f), d(6f), d(10f), d(6f))
            visibility = View.GONE
            layoutParams = lp(top = 6f)
        }

        var searchRunnable: Runnable? = null
        val toField = routeField(theme, "Ke", toText, "Tujuan pulang (mis. Keputih, Tunjungan)", Ui.destinationColor(isDark)) { value ->
            toText = value
            searchRunnable?.let { uiHandler.removeCallbacks(it) }
            if (value.trim().length < 2) {
                suggestionsBox.visibility = View.GONE
            } else {
                searchRunnable = Runnable {
                    val q = value.trim()
                    bgExecutor.execute {
                        val list = mutableListOf<Pair<String, GeoPoint>>()
                        try {
                            val searchQ = if (q.contains("surabaya", true)) q else "$q, Surabaya"
                            val sb = StringBuilder("https://nominatim.openstreetmap.org/search?format=json&limit=5&q=")
                            sb.append(URLEncoder.encode(searchQ, "UTF-8"))
                            sb.append("&viewbox=112.55,-7.12,112.92,-7.45")
                            val conn = (URL(sb.toString()).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 8000
                                readTimeout = 8000
                                setRequestProperty("User-Agent", Configuration.getInstance().userAgentValue)
                            }
                            if (conn.responseCode in 200..299) {
                                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                                for (i in 0 until arr.length()) {
                                    val obj = arr.getJSONObject(i)
                                    val lat = obj.getDouble("lat")
                                    val lon = obj.getDouble("lon")
                                    val full = obj.optString("display_name", q)
                                    val shortName = full.substringBefore(", Surabaya").substringBefore(", Jawa Timur").trim()
                                    list.add(Pair(shortName, GeoPoint(lat, lon)))
                                }
                            }
                        } catch (_: Exception) {}

                        uiHandler.post {
                            suggestionsBox.removeAllViews()
                            if (list.isEmpty()) {
                                suggestionsBox.visibility = View.GONE
                            } else {
                                suggestionsBox.visibility = View.VISIBLE
                                list.forEach { (name, pt) ->
                                    val item = rowBox().apply {
                                        background = Ui.glassTile(this@MainActivity, isDark, 10f)
                                        setPadding(d(10f), d(8f), d(10f), d(8f))
                                        layoutParams = lp(bottom = 4f)
                                        setOnClickListener {
                                            Fx.bounce(it)
                                            toText = name
                                            suggestionsBox.visibility = View.GONE
                                            selectedDestination = pt
                                            selectedDestinationName = name
                                            computeRoutesTo(pt, name)
                                            renderActivePage()
                                        }
                                    }
                                    item.addView(Ui.iconView(this@MainActivity, "search", theme.primary), LinearLayout.LayoutParams(d(16f), d(16f)))
                                    item.addView(tv(name, 12f, theme.textPrimary).apply {
                                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
                                        maxLines = 1
                                        ellipsize = TextUtils.TruncateAt.END
                                    })
                                    suggestionsBox.addView(item)
                                }
                            }
                        }
                    }
                }
                uiHandler.postDelayed(searchRunnable!!, 350L)
            }
        }
        fields.addView(fromField)
        fields.addView(toField, lp(top = 8f))
        inputs.addView(fields)

        inputs.addView(
            Ui.circleIconBadge(this, "swap", 36, theme.primarySoft, theme.primary, 0.5f).apply {
                layoutParams = LinearLayout.LayoutParams(d(36f), d(36f)).apply { marginStart = d(10f) }
                setOnClickListener {
                    Fx.bounce(it)
                    val tmp = fromText
                    fromText = toText
                    toText = tmp
                    renderActivePage()
                }
            }
        )
        card.addView(inputs)
        card.addView(suggestionsBox)

        val btnRow = rowBox().apply { layoutParams = lp(top = 8f) }
        btnRow.addView(
            primaryButton("Cari Rute", theme, "search") { searchRouteFromInputs() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)
        )
        btnRow.addView(
            ghostButton("Reset", theme, "close") { resetRoute() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
        )
        card.addView(btnRow)

        if (routeStatus.isNotEmpty()) {
            card.addView(tv(routeStatus, 11f, theme.textMuted), lp(top = 8f))
        }

        top.addView(card)
        return top
    }

    /** Satu baris input rute dengan label dan titik warna. */
    private fun routeField(
        theme: AppTheme,
        label: String,
        value: String,
        hint: String,
        dotColor: Int,
        onChanged: (String) -> Unit
    ): View {
        val row = rowBox().apply {
            background = Ui.glassTile(this@MainActivity, isDark, 14f)
            setPadding(d(11f), d(4f), d(11f), d(4f))
        }
        row.addView(View(this).apply {
            background = Ui.circle(dotColor)
            layoutParams = LinearLayout.LayoutParams(d(9f), d(9f)).apply { marginEnd = d(9f) }
        })
        row.addView(tv(label, 11f, theme.textMuted, true).apply {
            layoutParams = LinearLayout.LayoutParams(d(28f), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        val edit = EditText(this).apply {
            setText(value)
            this.hint = hint
            setHintTextColor(theme.textMuted)
            setTextColor(theme.textPrimary)
            textSize = 12.5f
            background = null
            maxLines = 1
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setPadding(d(6f), d(10f), 0, d(10f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    onChanged(s?.toString() ?: "")
                }
            })
        }
        row.addView(edit)
        return row
    }

    private fun buildMapBottomSheet(theme: AppTheme): View {
        val sheet = colBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 28f)
            elevation = d(14f).toFloat()
            setPadding(d(18f), d(12f), d(18f), d(16f))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply { setMargins(d(10f), 0, d(10f), d(8f)) }
        }

        sheet.addView(View(this).apply {
            background = Ui.pill(Ui.withAlpha(theme.textMuted, 110), 3f, ctx = this@MainActivity)
            layoutParams = LinearLayout.LayoutParams(d(40f), d(4f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = d(10f)
            }
        })

        if (routeOptions.isEmpty()) {
            val title = when {
                pickingReportPoint -> "Ketuk titik di peta"
                routeLoading -> "Menghitung rute lewat jalan..."
                else -> "Mau pulang lewat mana?"
            }
            val subtitle = when {
                pickingReportPoint -> "Pilih lokasi yang mau kamu laporkan."
                routeLoading -> "Mengambil jalur dari peta jalan OpenStreetMap."
                routeStatus.isNotEmpty() -> routeStatus
                else -> "Isi tujuan di atas atau ketuk peta. Tahan peta untuk langsung melapor."
            }
            sheet.addView(tv(title, 16f, theme.textPrimary, true))
            sheet.addView(tv(subtitle, 12.5f, theme.textSecondary), lp(top = 3f, bottom = 10f))

            if (pickingReportPoint) {
                sheet.addView(ghostButton("Batal Pilih Titik", theme, "close") {
                    pickingReportPoint = false
                    renderActivePage()
                })
                return sheet
            }

            val row = rowBox()
            row.addView(
                primaryButton("Lapor Titik Jalan", theme, "pin") { startReportPicking() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f)
            )
            row.addView(
                ghostButton("Bagikan", theme, "share") { shareLiveLocation() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
            )
            sheet.addView(row)
            return sheet
        }

        val header = rowBox()
        header.addView(
            colBox().apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(tv("Rute ke $selectedDestinationName", 15.5f, theme.textPrimary, true).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                addView(tv(routeSourceNote(), 11f, theme.textMuted).apply { maxLines = 1 })
            }
        )
        sheet.addView(header, lp(bottom = 10f))

        val cardsRow = rowBox()
        routeOptions.forEachIndexed { idx, opt ->
            val sel = selectedRouteIndex == idx
            val accent = Ui.scoreColor(theme, opt.safetyScore)
            val card = colBox().apply {
                background = if (sel) Ui.glassTile(this@MainActivity, isDark, 18f, accent)
                else Ui.glassTile(this@MainActivity, isDark, 18f)
                setPadding(d(12f), d(11f), d(12f), d(11f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(8f)
                }
                setOnClickListener {
                    Fx.bounce(it)
                    selectedRouteIndex = idx
                    renderActivePage()
                }
            }
            val titleRow = rowBox()
            titleRow.addView(
                Ui.iconView(this, if (opt.isSafe) "shield" else "route", accent),
                LinearLayout.LayoutParams(d(15f), d(15f)).apply { marginEnd = d(6f) }
            )
            titleRow.addView(tv(if (opt.isSafe) "Via Pos Aman" else "Tercepat", 12f, theme.textPrimary, true))
            card.addView(titleRow)
            card.addView(tv("${opt.safetyScore}/100", 19f, accent, true), lp(top = 4f))
            card.addView(
                tv("${opt.baseMinutes} mnt · ${String.format(Locale.US, "%.1f", opt.distanceKm)} km", 11.5f, theme.textSecondary)
            )
            card.addView(tv(opt.summary, 10.5f, theme.textMuted).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }, lp(top = 2f))
            cardsRow.addView(card)
        }
        sheet.addView(cardsRow)

        val chosen = routeOptions[selectedRouteIndex.coerceIn(0, routeOptions.lastIndex)]
        val btnRow = rowBox().apply { layoutParams = lp(top = 12f) }
        btnRow.addView(
            primaryButton(
                if (!isNavigating) "Mulai Perjalanan Aman" else "Tiba di Tujuan / Selesai",
                theme,
                if (!isNavigating) "route" else "check"
            ) {
                if (!isNavigating) {
                    isNavigating = true
                    toast("Navigasi aman aktif · ${chosen.label}")
                } else {
                    isNavigating = false
                    tripHistory.add(
                        0,
                        TripRecord(
                            id = UUID.randomUUID().toString(),
                            destination = "$selectedDestinationName (${if (chosen.isSafe) "Via Pos Aman" else "Tercepat"})",
                            mode = travelMode,
                            distanceKm = chosen.distanceKm,
                            durationMin = chosen.baseMinutes,
                            safetyScore = chosen.safetyScore,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    saveTrips()
                    toast("Perjalanan tersimpan di Riwayat")
                }
                renderActivePage()
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f)
        )
        btnRow.addView(
            ghostButton("Lapor", theme, "pin") { startReportPicking() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(8f) }
        )
        sheet.addView(btnRow)
        return sheet
    }

    private fun selectDestination(point: GeoPoint, name: String) {
        selectedDestination = point
        selectedDestinationName = name
        if (toText.isBlank() || quickDestinations.any { it.first == name }) toText = name
        computeRoutesTo(point, name)
    }

    private fun resetRoute() {
        selectedDestination = null
        selectedDestinationName = ""
        routeOptions = emptyList()
        selectedRouteIndex = 0
        isNavigating = false
        toText = ""
        routeStatus = ""
        renderActivePage()
    }

    private fun searchRouteFromInputs() {
        val target = toText.trim()
        if (target.isEmpty()) {
            toast("Isi dulu tujuanmu di kolom \"Ke\"")
            return
        }
        hideKeyboard()

        val originText = fromText.trim()
        val localOrigin = resolveLocalPlace(originText)
        val localDest = resolveLocalPlace(target)

        // kalau dua-duanya nama yang sudah dikenal, tidak perlu jalan ke internet
        if (localOrigin != null && localDest != null) {
            currentLocation = localOrigin
            routeStatus = ""
            selectDestination(localDest, labelFor(target))
            mainMapView?.controller?.animateTo(localDest)
            renderActivePage()
            return
        }

        routeStatus = "Mencari lokasi..."
        renderActivePage()

        bgExecutor.execute {
            val origin = localOrigin ?: geocodeSync(originText)
            val dest = localDest ?: geocodeSync(target)
            uiHandler.post {
                when {
                    origin == null -> {
                        routeStatus = "Titik awal \"$originText\" tidak ketemu. Pakai Tower 2 ITS atau Lokasiku."
                        renderActivePage()
                    }
                    dest == null -> {
                        routeStatus = "\"$target\" tidak ketemu di sekitar Surabaya. Coba nama jalan atau kelurahan."
                        renderActivePage()
                    }
                    else -> {
                        currentLocation = origin
                        routeStatus = ""
                        selectDestination(dest, labelFor(target))
                        mainMapView?.controller?.animateTo(dest)
                        renderActivePage()
                    }
                }
            }
        }
    }

    /** Nama yang bisa dipecahkan tanpa internet: Tower 2 ITS, Lokasiku, tujuan cepat, atau koordinat. */
    private fun resolveLocalPlace(text: String): GeoPoint? {
        val t = text.trim()
        if (t.isEmpty()) return towerTwoIts
        if (t.contains("tower", true) && t.contains("its", true)) return towerTwoIts
        if (t.equals("Kampus ITS", true) || t.equals("ITS", true)) return campusCenter
        if (t.contains("lokasiku", true) || t.equals("gps", true)) return gpsPoint ?: towerTwoIts
        parseLatLon(t)?.let { return it }
        return quickDestinations.firstOrNull { it.first.equals(t, true) }?.third
    }

    private fun labelFor(text: String): String {
        val t = text.trim()
        return quickDestinations.firstOrNull { it.first.equals(t, true) }?.first ?: t
    }

    private fun parseLatLon(text: String): GeoPoint? {
        val parts = text.split(",")
        if (parts.size != 2) return null
        val lat = parts[0].trim().toDoubleOrNull() ?: return null
        val lon = parts[1].trim().toDoubleOrNull() ?: return null
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return null
        return GeoPoint(lat, lon)
    }

    private fun geocodeSync(query: String): GeoPoint? {
        val hit = nominatim(query, bounded = true) ?: nominatim(query, bounded = false) ?: return null
        return if (distanceMeters(campusCenter, hit) <= maxTripMeters) hit else null
    }

    /** Pencarian dibatasi kotak sekitar Surabaya supaya hasilnya tidak lompat ke luar kota. */
    private fun nominatim(query: String, bounded: Boolean): GeoPoint? {
        return try {
            val q = if (query.contains("surabaya", true)) query else "$query, Surabaya"
            val sb = StringBuilder("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=")
            sb.append(URLEncoder.encode(q, "UTF-8"))
            sb.append("&viewbox=112.55,-7.12,112.92,-7.45")
            if (bounded) sb.append("&bounded=1")
            val conn = (URL(sb.toString()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("User-Agent", Configuration.getInstance().userAgentValue)
            }
            if (conn.responseCode !in 200..299) return null
            val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            if (arr.length() == 0) return null
            val item = arr.getJSONObject(0)
            GeoPoint(item.getDouble("lat"), item.getDouble("lon"))
        } catch (_: Exception) {
            null
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    // ======================= TAB 2: TANYA AI =======================

    private fun buildAiPage(theme: AppTheme): View {
        val col = colBox().apply {
            setPadding(d(16f), topPadding(), d(16f), d(10f))
        }

        val head = rowBox().apply { layoutParams = lp(bottom = 10f) }
        head.addView(
            FrameLayout(this).apply {
                background = Ui.gradientCircle(theme.primaryBright, theme.primaryDark)
                layoutParams = LinearLayout.LayoutParams(d(42f), d(42f))
                addView(
                    Ui.iconView(this@MainActivity, "ask", Color.WHITE),
                    FrameLayout.LayoutParams(d(20f), d(20f), Gravity.CENTER)
                )
            }
        )
        val titleCol = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(10f)
            }
        }
        titleCol.addView(tv("SafeWay AI", 17f, theme.textPrimary, true))
        titleCol.addView(tv("Tanya rute atau kirim foto jalan", 11.5f, theme.textSecondary))
        head.addView(titleCol)
        col.addView(head)

        val quickScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = lp(bottom = 8f)
        }
        val quickRow = rowBox()
        listOf(
            "Jalur Keputih malam ini aman?",
            "Pos aman 24 jam dekat ITS?",
            "Tips lewat jalan gelap"
        ).forEach { q ->
            quickRow.addView(TextView(this).apply {
                text = q
                textSize = 11.5f
                setTextColor(theme.primary)
                background = Ui.glassChip(this@MainActivity, isDark, 16f, Ui.withAlpha(theme.primary, 70))
                setPadding(d(13f), d(8f), d(13f), d(8f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = d(7f) }
                setOnClickListener {
                    Fx.bounce(it)
                    sendAiQuestion(q, null)
                }
            })
        }
        quickScroll.addView(quickRow)
        col.addView(quickScroll)

        val chatScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val chatList = colBox().apply { setPadding(0, d(4f), 0, d(8f)) }

        chatMessages.forEach { msg ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (msg.isUser) Gravity.END else Gravity.START
                layoutParams = lp(top = 7f)
            }
            val bubble = colBox().apply {
                background = if (msg.isUser)
                    Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 20f)
                else Ui.liquidGlass(this@MainActivity, isDark, 20f)
                setPadding(d(14f), d(11f), d(14f), d(11f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            bubble.addView(tv(msg.text, 13f, if (msg.isUser) Color.WHITE else theme.textPrimary).apply {
                maxWidth = (resources.displayMetrics.widthPixels * 0.72f).toInt()
                setLineSpacing(d(2f).toFloat(), 1f)
            })
            bubble.addView(tv(msg.time, 9.5f, if (msg.isUser) Color.parseColor("#D8F3DC") else theme.textMuted).apply {
                gravity = Gravity.END
                setPadding(0, d(3f), 0, 0)
            })
            row.addView(bubble)
            chatList.addView(row)
        }
        chatScroll.addView(
            chatList,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        col.addView(chatScroll)

        val inputBar = rowBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 26f)
            setPadding(d(7f), d(6f), d(7f), d(6f))
            layoutParams = lp(top = 6f)
        }

        inputBar.addView(
            Ui.circleIconBadge(this, "camera", 40, theme.primarySoft, theme.primary, 0.5f).apply {
                layoutParams = LinearLayout.LayoutParams(d(40f), d(40f))
                setOnClickListener {
                    Fx.bounce(it)
                    openCameraSafely("ai")
                }
            }
        )

        val editText = EditText(this).apply {
            hint = "Tanya keamanan rute..."
            setHintTextColor(theme.textMuted)
            setTextColor(theme.textPrimary)
            textSize = 13.5f
            background = null
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(d(10f), d(8f), d(8f), d(8f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        inputBar.addView(editText)

        inputBar.addView(
            FrameLayout(this).apply {
                background = Ui.gradientCircle(theme.primaryBright, theme.primaryDark)
                layoutParams = LinearLayout.LayoutParams(d(40f), d(40f))
                addView(
                    Ui.iconView(this@MainActivity, "send", Color.WHITE),
                    FrameLayout.LayoutParams(d(18f), d(18f), Gravity.CENTER)
                )
                setOnClickListener {
                    val q = editText.text.toString().trim()
                    if (q.isNotEmpty()) {
                        editText.setText("")
                        hideKeyboard()
                        sendAiQuestion(q, null)
                    }
                }
            }
        )
        col.addView(inputBar)
        return col
    }

    private fun sendAiQuestion(question: String, photo: Bitmap?) {
        val nowStr = formatTime(System.currentTimeMillis())
        chatMessages.add(ChatMessage(question, isUser = true, time = nowStr))
        chatMessages.add(ChatMessage("Sedang menganalisis kondisi jalan...", isUser = false, time = nowStr))
        if (activeTab == 2) renderActivePage()

        val nearby = nearbyReports(800.0)
        val summary = buildString {
            append("Skor area sekarang ${areaSafetyScore()}/100. ")
            append("Moda: $travelMode. ")
            append("Cuaca: ${latestWeather?.condition ?: "tidak diketahui"} ${latestWeather?.tempCelsius ?: "-"} derajat. ")
            append("Cahaya sekitar ${currentLux.toInt()} lx. ")
            append("Laporan dalam 800 m: ")
            append(if (nearby.isEmpty()) "tidak ada. " else nearby.joinToString("; ") { "${it.category} - ${it.title}" } + ". ")
            append("Pos aman: ${safeHavens.joinToString { it.name }}.")
        }

        GeminiClient.askSafetyAssistant(question, photo, summary) { reply ->
            if (chatMessages.isNotEmpty() && chatMessages.last().text == "Sedang menganalisis kondisi jalan...") {
                chatMessages.removeAt(chatMessages.lastIndex)
            }
            chatMessages.add(ChatMessage(reply, isUser = false, time = formatTime(System.currentTimeMillis())))
            if (activeTab == 2) renderActivePage()
        }
    }

    // ======================= TAB 3: LAPORAN =======================

    private fun buildFeedPage(theme: AppTheme): View {
        val root = colBox().apply {
            setPadding(d(16f), topPadding(), d(16f), 0)
        }

        val head = rowBox()
        val titleCol = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(tv("Laporan Titik", 19f, theme.textPrimary, true))
        titleCol.addView(tv("${reports.size} titik dari pengguna SafeWay", 12f, theme.textSecondary))
        head.addView(titleCol)
        head.addView(
            primaryButton("Lapor", theme, "plus") { startReportPicking() }
        )
        root.addView(head)

        val filterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = lp(top = 12f, bottom = 10f)
        }
        val filterRow = rowBox()
        val filters = listOf("Semua") + Ui.reportCategories
        filters.forEach { cat ->
            val count = if (cat == "Semua") reports.size else reports.count { it.category == cat }
            val sel = reportFilter == cat
            val accent = if (cat == "Semua") theme.primary else Ui.categoryColor(cat, isDark)
            filterRow.addView(TextView(this).apply {
                text = "$cat · $count"
                textSize = 11.5f
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (sel) Color.WHITE else theme.textSecondary)
                background = if (sel) Ui.pill(accent, 16f, ctx = this@MainActivity)
                else Ui.glassChip(this@MainActivity, isDark, 16f)
                setPadding(d(14f), d(8f), d(14f), d(8f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = d(7f) }
                setOnClickListener {
                    Fx.bounce(it)
                    reportFilter = cat
                    renderActivePage()
                }
            })
        }
        filterScroll.addView(filterRow)
        root.addView(filterScroll)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = colBox().apply { setPadding(0, 0, 0, d(20f)) }

        val filtered = reports
            .filter { reportFilter == "Semua" || it.category == reportFilter }
            .sortedWith(compareByDescending<Report> { it.id == highlightReportId }.thenByDescending { it.timestamp })

        if (filtered.isEmpty()) {
            val empty = colBox().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                background = Ui.liquidGlass(this@MainActivity, isDark, 24f)
                setPadding(d(20f), d(30f), d(20f), d(30f))
            }
            empty.addView(
                Ui.circleIconBadge(this, "alert", 56, theme.primarySoft, theme.primary, 0.46f)
                    .apply { layoutParams = LinearLayout.LayoutParams(d(56f), d(56f)) }
            )
            empty.addView(tv("Belum ada laporan di kategori ini", 14f, theme.textPrimary, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, d(12f), 0, 0)
            })
            empty.addView(tv("Tekan tombol Lapor atau tahan peta untuk menandai titik.", 12f, theme.textSecondary).apply {
                gravity = Gravity.CENTER
                setPadding(0, d(4f), 0, 0)
            })
            list.addView(empty)
        } else {
            filtered.forEachIndexed { idx, rep ->
                list.addView(reportCard(theme, rep, compact = false), lp(top = if (idx == 0) 0f else 10f))
            }
            list.addView(
                tv("Ketuk kartu untuk lihat di peta · tombol merah untuk hapus.", 10.5f, theme.textMuted).apply {
                    gravity = Gravity.CENTER
                },
                lp(top = 14f)
            )
        }

        scroll.addView(
            list,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(scroll)
        return root
    }

    private fun reportCard(theme: AppTheme, rep: Report, compact: Boolean): View {
        val accent = Ui.categoryColor(rep.category, isDark)
        val isNew = rep.id == highlightReportId
        val distM = distanceMeters(currentLocation, GeoPoint(rep.lat, rep.lon)).roundToInt()

        val card = rowBox().apply {
            background = if (isNew) Ui.glassTile(this@MainActivity, isDark, 22f, accent)
            else Ui.liquidGlass(this@MainActivity, isDark, 22f)
            setPadding(d(13f), d(12f), d(13f), d(12f))
            setOnClickListener {
                Fx.bounce(it)
                selectDestination(GeoPoint(rep.lat, rep.lon), rep.title)
                switchTab(1)
            }
            setOnLongClickListener {
                showGlassConfirm(
                    "Hapus laporan?",
                    rep.title,
                    "Hapus",
                    theme,
                    danger = true
                ) { deleteReport(rep) }
                true
            }
        }

        card.addView(
            Ui.squareIconBadge(this, Ui.categoryIconType(rep.category), 44, Ui.withAlpha(accent, if (isDark) 60 else 40), accent, 14f, 0.5f)
                .apply { layoutParams = LinearLayout.LayoutParams(d(44f), d(44f)) }
        )

        val info = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(12f)
            }
        }

        val metaRow = rowBox()
        metaRow.addView(tv(rep.category.uppercase(Locale.getDefault()), 10f, accent, true))
        metaRow.addView(tv(" · ${formatDistance(distM)} · ${relativeTime(rep.timestamp)}", 10f, theme.textMuted))
        if (isNew) {
            metaRow.addView(TextView(this).apply {
                text = "BARU"
                textSize = 8.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = Ui.pill(accent, 8f, ctx = this@MainActivity)
                setPadding(d(6f), d(2f), d(6f), d(2f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = d(6f) }
            })
        }
        info.addView(metaRow)

        info.addView(tv(rep.title, 13.5f, theme.textPrimary, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (!compact) {
            info.addView(tv(rep.description, 11.5f, theme.textSecondary).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        card.addView(info)

        if (compact) {
            card.addView(
                Ui.iconView(this, "chevron", theme.textMuted),
                LinearLayout.LayoutParams(d(14f), d(14f))
            )
        } else {
            card.addView(
                Ui.circleIconBadge(
                    this, "trash", 34,
                    Ui.withAlpha(theme.danger, if (isDark) 60 else 36), theme.danger, 0.46f
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(d(34f), d(34f))
                    setOnClickListener {
                        Fx.bounce(it)
                        showGlassConfirm("Hapus laporan?", rep.title, "Hapus", theme, danger = true) {
                            deleteReport(rep)
                        }
                    }
                }
            )
        }
        return card
    }

    private fun formatDistance(meters: Int): String =
        if (meters >= 1000) String.format(Locale.US, "%.1f km", meters / 1000.0) else "$meters m"

    private fun relativeTime(ts: Long): String {
        val diff = System.currentTimeMillis() - ts
        val minutes = diff / 60_000L
        return when {
            minutes < 1 -> "baru saja"
            minutes < 60 -> "$minutes mnt lalu"
            minutes < 1440 -> "${minutes / 60} jam lalu"
            minutes < 10080 -> "${minutes / 1440} hari lalu"
            else -> SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID")).format(Date(ts))
        }
    }

    // ======================= TAB 4: PROFIL =======================

    private fun buildProfilePage(theme: AppTheme): View = scrollPage(theme) { col ->
        val profCard = rowBox().apply {
            background = Ui.liquidGlass(this@MainActivity, isDark, 26f)
            setPadding(d(16f), d(16f), d(16f), d(16f))
            setOnClickListener { editProfile(theme) }
        }
        profCard.addView(View(this).apply {
            background = Ui.femaleAvatar(theme)
            layoutParams = LinearLayout.LayoutParams(d(56f), d(56f))
        })
        val pInfo = colBox().apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = d(14f)
            }
        }
        pInfo.addView(tv(userName(), 16.5f, theme.textPrimary, true))
        pInfo.addView(tv("S1 Teknologi Informasi · ITS Surabaya", 11.5f, theme.textSecondary))
        pInfo.addView(tv("SafeWay v3.0 · UI Liquid Glass", 10f, theme.primary, true))
        profCard.addView(pInfo)
        profCard.addView(
            Ui.circleIconBadge(this, "edit", 34, theme.primarySoft, theme.primary, 0.48f)
                .apply { layoutParams = LinearLayout.LayoutParams(d(34f), d(34f)) }
        )
        col.addView(profCard)

        // --- pengaturan ---
        val settings = glassCard(26f, 16f).apply { layoutParams = lp(top = 14f) }
        settings.addView(tv("Pengaturan", 15f, theme.textPrimary, true), lp(bottom = 10f))

        val sosRow = rowBox().apply {
            background = Ui.glassTile(this@MainActivity, isDark, 16f)
            setPadding(d(12f), d(12f), d(12f), d(12f))
            setOnClickListener { showSosEditor(theme) }
        }
        sosRow.addView(
            Ui.squareIconBadge(this, "sos", 34, theme.dangerSoft, theme.danger, 11f, 0.5f)
                .apply { layoutParams = LinearLayout.LayoutParams(d(34f), d(34f)) }
        )
        sosRow.addView(
            colBox().apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = d(11f)
                }
                addView(tv("Kontak Darurat SOS", 13f, theme.textPrimary, true))
                addView(tv(sosNumber, 11.5f, theme.textSecondary))
            }
        )
        sosRow.addView(
            Ui.iconView(this, "chevron", theme.textMuted),
            LinearLayout.LayoutParams(d(14f), d(14f))
        )
        settings.addView(sosRow)

        settings.addView(tv("Moda Default", 12.5f, theme.textSecondary), lp(top = 14f, bottom = 7f))
        val modeRow = rowBox()
        listOf("Motor" to "motor", "Jalan Kaki" to "walk", "Sepeda" to "bike").forEachIndexed { idx, (mode, icon) ->
            val sel = travelMode == mode
            val item = rowBox().apply {
                gravity = Gravity.CENTER
                background = if (sel) Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 16f)
                else Ui.glassTile(this@MainActivity, isDark, 16f)
                setPadding(d(8f), d(10f), d(8f), d(10f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(7f)
                }
                setOnClickListener {
                    Fx.bounce(it)
                    travelMode = mode
                    prefs.edit().putString("default_mode", mode).apply()
                    renderActivePage()
                }
            }
            item.addView(
                Ui.iconView(this, icon, if (sel) Color.WHITE else theme.textSecondary),
                LinearLayout.LayoutParams(d(16f), d(16f)).apply { marginEnd = d(6f) }
            )
            item.addView(tv(mode, 11f, if (sel) Color.WHITE else theme.textSecondary, sel).apply { maxLines = 1 })
            modeRow.addView(item)
        }
        settings.addView(modeRow)

        settings.addView(tv("Tema Tampilan", 12.5f, theme.textSecondary), lp(top = 14f, bottom = 7f))
        val themeRow = rowBox()
        listOf("auto" to "Otomatis", "light" to "Terang", "dark" to "Gelap").forEachIndexed { idx, (key, label) ->
            val sel = themeMode == key
            themeRow.addView(TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (sel) Color.WHITE else theme.textSecondary)
                background = if (sel) Ui.gradientPill(this@MainActivity, theme.primaryBright, theme.primaryDark, 16f)
                else Ui.glassTile(this@MainActivity, isDark, 16f)
                setPadding(d(8f), d(10f), d(8f), d(10f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(7f)
                }
                setOnClickListener {
                    themeMode = key
                    prefs.edit().putString("theme_mode", key).apply()
                    rebuildShell()
                }
            })
        }
        settings.addView(themeRow)
        col.addView(settings)

        // --- riwayat ---
        col.addView(sectionTitle("Riwayat Perjalanan Aman", theme), lp(top = 20f, bottom = 10f))

        val periodRow = rowBox()
        listOf("Hari Ini", "Minggu Ini", "Bulan Ini", "Semua").forEachIndexed { idx, period ->
            val sel = historyFilter == period
            periodRow.addView(TextView(this).apply {
                text = period
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (sel) Color.WHITE else theme.textSecondary)
                background = if (sel) Ui.pill(theme.primary, 14f, ctx = this@MainActivity)
                else Ui.glassChip(this@MainActivity, isDark, 14f)
                setPadding(d(6f), d(9f), d(6f), d(9f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(6f)
                }
                setOnClickListener {
                    Fx.bounce(it)
                    historyFilter = period
                    renderActivePage()
                }
            })
        }
        col.addView(periodRow)

        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val trips = tripHistory.filter {
            when (historyFilter) {
                "Hari Ini" -> now - it.timestamp <= dayMs
                "Minggu Ini" -> now - it.timestamp <= dayMs * 7
                "Bulan Ini" -> now - it.timestamp <= dayMs * 30
                else -> true
            }
        }

        val totalDist = trips.sumOf { it.distanceKm }
        val avgScore = if (trips.isNotEmpty()) trips.sumOf { it.safetyScore } / trips.size else 0

        val statsRow = rowBox().apply { layoutParams = lp(top = 10f) }
        listOf(
            Triple("route", "${trips.size}", "Perjalanan"),
            Triple("map", String.format(Locale.US, "%.1f km", totalDist), "Total Jarak"),
            Triple("shield", if (trips.isEmpty()) "-" else "$avgScore", "Rata-rata Skor")
        ).forEachIndexed { idx, (icon, big, sub) ->
            val box = colBox().apply {
                background = Ui.liquidGlass(this@MainActivity, isDark, 20f)
                setPadding(d(11f), d(12f), d(11f), d(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = d(8f)
                }
            }
            box.addView(
                Ui.iconView(this, icon, theme.primary),
                LinearLayout.LayoutParams(d(16f), d(16f))
            )
            box.addView(tv(big, 15f, theme.textPrimary, true), lp(top = 6f))
            box.addView(tv(sub, 10f, theme.textMuted))
            statsRow.addView(box)
        }
        col.addView(statsRow)

        if (trips.isEmpty()) {
            col.addView(glassCard(22f, 18f).apply {
                layoutParams = lp(top = 10f)
                addView(tv("Belum ada perjalanan pada rentang $historyFilter.", 12.5f, theme.textSecondary).apply {
                    gravity = Gravity.CENTER
                })
            })
        } else {
            val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale.forLanguageTag("id-ID"))
            trips.forEachIndexed { idx, trip ->
                val item = rowBox().apply {
                    background = Ui.liquidGlass(this@MainActivity, isDark, 20f)
                    setPadding(d(13f), d(12f), d(13f), d(12f))
                    layoutParams = lp(top = if (idx == 0) 10f else 8f)
                }
                val accent = Ui.scoreColor(theme, trip.safetyScore)
                item.addView(
                    Ui.squareIconBadge(
                        this, when (trip.mode) {
                            "Jalan Kaki" -> "walk"; "Sepeda" -> "bike"; else -> "motor"
                        }, 40, Ui.withAlpha(accent, if (isDark) 55 else 38), accent, 13f, 0.5f
                    ).apply { layoutParams = LinearLayout.LayoutParams(d(40f), d(40f)) }
                )
                val tCol = colBox().apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = d(11f)
                    }
                }
                tCol.addView(tv(trip.destination, 13f, theme.textPrimary, true).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                tCol.addView(
                    tv(
                        "${trip.mode} · ${String.format(Locale.US, "%.1f", trip.distanceKm)} km · ${fmt.format(Date(trip.timestamp))}",
                        10.5f, theme.textSecondary
                    )
                )
                item.addView(tCol)
                item.addView(TextView(this).apply {
                    text = "${trip.safetyScore}"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(accent)
                    background = Ui.glassChip(this@MainActivity, isDark, 12f, Ui.withAlpha(accent, 120))
                    setPadding(d(10f), d(5f), d(10f), d(5f))
                })
                col.addView(item)
            }
        }
    }

    private fun editProfile(theme: AppTheme) {
        showGlassSheet("Edit Profil", "Nama ini dipakai pada sapaan di Beranda.", theme) { body ->
            val input = EditText(this).apply {
                setText(userName())
                setSingleLine()
                setTextColor(theme.textPrimary)
                setHintTextColor(theme.textMuted)
                textSize = 14f
                background = Ui.glassTile(this@MainActivity, isDark, 16f)
                setPadding(d(14f), d(13f), d(14f), d(13f))
            }
            body.addView(input, lp(bottom = 12f))
            body.addView(primaryButton("Simpan", theme, "check") {
                val name = input.text.toString().trim().ifEmpty { userName() }
                profile().edit().putString("name", name).apply()
                dismissOverlay()
                hideKeyboard()
                renderActivePage()
            })
        }
    }

    private fun showSosEditor(theme: AppTheme) {
        showGlassSheet("Kontak Darurat SOS", "Nomor ini dipanggil saat kamu menekan tombol SOS.", theme) { body ->
            val input = EditText(this).apply {
                setText(sosNumber)
                setSingleLine()
                inputType = InputType.TYPE_CLASS_PHONE
                setTextColor(theme.textPrimary)
                setHintTextColor(theme.textMuted)
                textSize = 14f
                background = Ui.glassTile(this@MainActivity, isDark, 16f)
                setPadding(d(14f), d(13f), d(14f), d(13f))
            }
            body.addView(input, lp(bottom = 12f))
            body.addView(primaryButton("Simpan Nomor", theme, "check") {
                val num = input.text.toString().trim()
                if (num.isNotEmpty()) {
                    sosNumber = num
                    prefs.edit().putString("sos_number", num).apply()
                }
                dismissOverlay()
                hideKeyboard()
                renderActivePage()
            })
        }
    }

    // ======================= LAPOR (OVERLAY KACA) =======================

    /**
     * Alur lapor: pilih titik di peta dulu, baru diberi nama dan kategori,
     * lalu dikonfirmasi, dipin ke peta, dan muncul di tab Laporan.
     */
    private fun startReportPicking() {
        pickingReportPoint = true
        pendingReportPoint = null
        pendingPhotoTaken = false
        if (activeTab == 1) renderActivePage() else switchTab(1)
        toast("Ketuk titik di peta yang mau kamu laporkan")
    }

    /** Panel kaca: beri nama titik, pilih kategori, lalu kirim. */
    private fun showReportSheet(point: GeoPoint, withPhoto: Boolean) {
        val theme = Ui.palette(isDark)
        var selectedCategory = Ui.reportCategories.first()
        val cards = mutableListOf<Pair<String, LinearLayout>>()

        val nameInput = EditText(this).apply {
            hint = "Nama titik, mis. Gang gelap depan kos"
            setHintTextColor(theme.textMuted)
            setTextColor(theme.textPrimary)
            textSize = 13.5f
            setSingleLine()
            background = Ui.glassTile(this@MainActivity, isDark, 16f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(d(14f), d(13f), d(14f), d(13f))
        }
        val noteInput = EditText(this).apply {
            hint = "Keterangan singkat (opsional)"
            setHintTextColor(theme.textMuted)
            setTextColor(theme.textPrimary)
            textSize = 13f
            maxLines = 2
            background = Ui.glassTile(this@MainActivity, isDark, 16f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(d(14f), d(12f), d(14f), d(12f))
        }

        fun paintCards() {
            cards.forEach { (cat, view) ->
                val sel = cat == selectedCategory
                val accent = Ui.categoryColor(cat, isDark)
                view.background = if (sel) Ui.glassTile(this, isDark, 18f, accent)
                else Ui.glassTile(this, isDark, 18f)
                view.alpha = if (sel) 1f else 0.7f
            }
        }

        showGlassSheet(
            "Lapor Titik",
            if (withPhoto) "Foto tersimpan. Beri nama titik lalu pilih kategorinya."
            else "Beri nama titik ini, lalu pilih kategorinya.",
            theme
        ) { body ->
            body.addView(tv("Nama titik", 11.5f, theme.textMuted, true), lp(bottom = 6f))
            body.addView(nameInput, lp(bottom = 14f))

            body.addView(tv("Kategori", 11.5f, theme.textMuted, true), lp(bottom = 8f))
            for (rowIndex in 0..1) {
                val row = rowBox().apply { layoutParams = lp(bottom = 10f) }
                for (colIndex in 0..1) {
                    val cat = Ui.reportCategories[rowIndex * 2 + colIndex]
                    val accent = Ui.categoryColor(cat, isDark)
                    val card = colBox().apply {
                        gravity = Gravity.CENTER
                        setPadding(d(10f), d(13f), d(10f), d(13f))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (colIndex > 0) marginStart = d(10f)
                        }
                    }
                    card.addView(
                        Ui.squareIconBadge(
                            this, Ui.categoryIconType(cat), 42,
                            Ui.withAlpha(accent, if (isDark) 60 else 40), accent, 14f, 0.52f
                        ).apply { layoutParams = LinearLayout.LayoutParams(d(42f), d(42f)) }
                    )
                    card.addView(tv(Ui.categoryLabel(cat), 11.5f, theme.textPrimary, true).apply {
                        gravity = Gravity.CENTER
                        setPadding(0, d(7f), 0, 0)
                    })
                    card.setOnClickListener {
                        Fx.bounce(it)
                        selectedCategory = cat
                        paintCards()
                    }
                    cards.add(cat to card)
                    row.addView(card)
                }
                body.addView(row)
            }
            paintCards()

            body.addView(noteInput, lp(top = 2f))

            val photoRow = rowBox().apply {
                background = Ui.glassTile(
                    this@MainActivity, isDark, 16f,
                    if (withPhoto) Ui.withAlpha(theme.primary, 120) else null
                )
                setPadding(d(12f), d(11f), d(12f), d(11f))
                layoutParams = lp(top = 10f)
                setOnClickListener {
                    pendingReportPoint = point
                    dismissOverlay()
                    openCameraSafely("report")
                }
            }
            photoRow.addView(
                Ui.iconView(
                    this,
                    if (withPhoto) "check" else "camera",
                    if (withPhoto) theme.primary else theme.textSecondary
                ),
                LinearLayout.LayoutParams(d(16f), d(16f)).apply { marginEnd = d(9f) }
            )
            photoRow.addView(
                tv(
                    if (withPhoto) "Foto sudah terlampir" else "Tambah foto (opsional)",
                    12.5f,
                    if (withPhoto) theme.primary else theme.textSecondary,
                    withPhoto
                )
            )
            body.addView(photoRow)

            val locLine = rowBox().apply { setPadding(d(2f), d(10f), d(2f), d(12f)) }
            locLine.addView(
                Ui.iconView(this, "pin", theme.textMuted),
                LinearLayout.LayoutParams(d(13f), d(13f)).apply { marginEnd = d(7f) }
            )
            locLine.addView(
                tv(String.format(Locale.US, "Lokasi: %.5f, %.5f", point.latitude, point.longitude), 10.5f, theme.textMuted)
            )
            body.addView(locLine)

            val btnRow = rowBox()
            btnRow.addView(
                ghostButton("Batal", theme) { dismissOverlay() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            btnRow.addView(
                primaryButton("Konfirmasi & Pin", theme, "check") {
                    val nameValue = nameInput.text.toString()
                    val noteValue = noteInput.text.toString()
                    dismissOverlay()
                    hideKeyboard()
                    addReport(selectedCategory, nameValue, noteValue, point, withPhoto)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginStart = d(10f) }
            )
            body.addView(btnRow)
        }
    }

    /** Setelah memotret untuk AI: tulis caption dulu, baru dikirim. */
    private fun showPhotoCaptionSheet(photo: Bitmap) {
        val theme = Ui.palette(isDark)
        showGlassSheet("Kirim Foto ke SafeWay AI", "Tulis dulu yang mau kamu tanyakan soal foto ini.", theme) { body ->
            body.addView(ImageView(this).apply {
                setImageBitmap(photo)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = Ui.glassTile(this@MainActivity, isDark, 18f)
                clipToOutline = true
                layoutParams = lp(height = d(160f), bottom = 12f)
            })

            val caption = EditText(this).apply {
                hint = "Contoh: jalan ini aman nggak kalau lewat jam 10 malam?"
                setHintTextColor(theme.textMuted)
                setTextColor(theme.textPrimary)
                textSize = 13.5f
                maxLines = 3
                background = Ui.glassTile(this@MainActivity, isDark, 16f)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                setPadding(d(14f), d(13f), d(14f), d(13f))
            }
            body.addView(caption, lp(bottom = 14f))

            val btnRow = rowBox()
            btnRow.addView(
                ghostButton("Batal", theme) {
                    pendingAiPhoto = null
                    dismissOverlay()
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            btnRow.addView(
                primaryButton("Kirim ke AI", theme, "send") {
                    val text = caption.text.toString().trim()
                        .ifEmpty { "Tolong cek kondisi penerangan dan keamanan jalan pada foto ini." }
                    dismissOverlay()
                    hideKeyboard()
                    pendingAiPhoto = null
                    sendAiQuestion(text, photo)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginStart = d(10f) }
            )
            body.addView(btnRow)
        }
    }

    // ======================= KAMERA & IZIN =======================

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
    }

    private fun openCameraSafely(target: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera(target)
        } else {
            pendingCameraAction = target
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }
    }

    private fun launchCamera(target: String) {
        try {
            if (target == "ai") cameraForAiLauncher.launch(null) else cameraForReportLauncher.launch(null)
        } catch (_: Exception) {
            toast("Tidak ada aplikasi kamera di perangkat ini")
        }
    }

    // ======================= PETA: TILE, MARKER, RUTE =======================

    private fun createCleanTileSource(dark: Boolean): XYTileSource {
        val mapTilerKey = Secrets.MAPTILER_KEY
        return if (mapTilerKey.isNotBlank() && !mapTilerKey.startsWith("ISI_")) {
            val style = if (dark) "streets-v2-dark" else "streets-v2"
            object : XYTileSource(
                "MapTiler_$style", 1, 19, 256, ".png",
                arrayOf("https://api.maptiler.com/maps/$style/256/")
            ) {
                override fun getTileURLString(pMapTileIndex: Long): String {
                    val z = MapTileIndex.getZoom(pMapTileIndex)
                    val x = MapTileIndex.getX(pMapTileIndex)
                    val y = MapTileIndex.getY(pMapTileIndex)
                    return "$baseUrl$z/$x/$y.png?key=$mapTilerKey"
                }
            }
        } else {
            val style = if (dark) "dark_all" else "rastertiles/voyager"
            XYTileSource(
                "Carto_$style", 1, 19, 256, ".png",
                arrayOf(
                    "https://a.basemaps.cartocdn.com/$style/",
                    "https://b.basemaps.cartocdn.com/$style/",
                    "https://c.basemaps.cartocdn.com/$style/"
                )
            )
        }
    }

    private fun populateMarkersOn(map: MapView) {
        safeHavens.forEach { haven ->
            val marker = Marker(map)
            marker.position = GeoPoint(haven.lat, haven.lon)
            marker.title = haven.name
            marker.snippet = haven.type
            marker.icon = BitmapDrawable(
                resources,
                Ui.markerBitmap(this, "safehouse", Ui.safeHavenColor(isDark), 30f)
            )
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            map.overlays.add(marker)
        }

        reports.forEach { rep ->
            val marker = Marker(map)
            marker.position = GeoPoint(rep.lat, rep.lon)
            marker.title = "[${rep.category}] ${rep.title}"
            marker.snippet = rep.description
            marker.icon = BitmapDrawable(
                resources,
                Ui.markerBitmap(this, Ui.categoryIconType(rep.category), Ui.categoryColor(rep.category, isDark), 32f)
            )
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            map.overlays.add(marker)
        }

        val originMarker = Marker(map)
        originMarker.position = currentLocation
        originMarker.title = "Titik awal: ${fromText.ifBlank { "Tower 2 ITS" }}"
        originMarker.icon = BitmapDrawable(
            resources,
            Ui.originPinBitmap(this, 46f)
        )
        originMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        map.overlays.add(originMarker)

        selectedDestination?.let { dest ->
            val marker = Marker(map)
            marker.position = dest
            marker.title = "Tujuan: $selectedDestinationName"
            marker.icon = BitmapDrawable(
                resources,
                Ui.markerBitmap(this, "pin", Ui.destinationColor(isDark), 36f)
            )
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            map.overlays.add(marker)
        }
    }

    private fun drawRoutesOn(map: MapView) {
        // alternatif dulu supaya rute terpilih berada di atas
        val order = routeOptions.indices.sortedBy { if (it == selectedRouteIndex) 1 else 0 }
        order.forEach { idx ->
            val opt = routeOptions[idx]
            if (opt.points.size < 2) return@forEach
            val selected = idx == selectedRouteIndex

            val casing = Polyline(map)
            casing.setPoints(opt.points)
            casing.outlinePaint.color = if (isDark) Color.argb(150, 0, 0, 0) else Color.WHITE
            casing.outlinePaint.strokeWidth = d(if (selected) 11f else 8f).toFloat()
            casing.outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            casing.outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
            casing.setOnClickListener { _, _, _ -> false }
            map.overlays.add(casing)

            val line = Polyline(map)
            line.setPoints(opt.points)
            line.outlinePaint.color = Ui.routeColor(selected, isDark)
            line.outlinePaint.strokeWidth = d(if (selected) 7f else 4.5f).toFloat()
            line.outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            line.outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
            line.setOnClickListener { _, _, _ ->
                selectedRouteIndex = idx
                renderActivePage()
                true
            }
            map.overlays.add(line)
        }
    }

    private fun computeRoutesTo(dest: GeoPoint, destName: String) {
        val straight = distanceMeters(currentLocation, dest)
        if (straight > maxTripMeters) {
            routeOptions = emptyList()
            routeLoading = false
            routeStatus = "Tujuan terlalu jauh (${(straight / 1000).roundToInt()} km). Pakai nama tempat di sekitar Surabaya."
            if (activeTab == 1) renderActivePage()
            return
        }

        routeOptions = emptyList()
        routeLoading = true
        routeStatus = ""
        routeFromOsrm = false
        if (activeTab == 1) renderActivePage()

        val origin = currentLocation
        bgExecutor.execute {
            // rute utama: jalur jalan asli dari OSRM
            val direct = fetchOsrmRoute(listOf(origin, dest))
            // rute kedua: tetap lewat jalan, tapi dipaksa singgah di pos aman terdekat
            val haven = safeHavens.minByOrNull {
                val hp = GeoPoint(it.lat, it.lon)
                distanceMeters(origin, hp) + distanceMeters(hp, dest)
            }
            val via = if (haven != null) {
                fetchOsrmRoute(listOf(origin, GeoPoint(haven.lat, haven.lon), dest))
            } else null

            uiHandler.post {
                if (selectedDestinationName != destName) return@post
                routeLoading = false
                val list = mutableListOf<RouteOption>()
                if (direct != null) {
                    routeFromOsrm = true
                    list.add(buildScoredOption("Rute 1 · Tercepat", direct.first, direct.second / 1000.0, false))
                    if (via != null && via.first.size > 1) {
                        list.add(buildScoredOption("Rute 2 · Via Pos Aman", via.first, via.second / 1000.0, true))
                    }
                    routeStatus = ""
                } else {
                    routeFromOsrm = false
                    val mid = GeoPoint(
                        (origin.latitude + dest.latitude) / 2.0,
                        (origin.longitude + dest.longitude) / 2.0
                    )
                    val km = (straight / 1000.0).coerceAtLeast(0.3)
                    list.add(buildScoredOption("Rute 1 · Perkiraan", listOf(origin, mid, dest), km, false))
                    routeStatus = "Server rute tidak terjangkau, garis masih perkiraan. Cek internet."
                }
                routeOptions = list
                selectedRouteIndex = if (list.size > 1) 1 else 0
                if (activeTab == 1) renderActivePage()
            }
        }
    }

    /** Ambil geometri jalan asli dari OSRM: pasangan (titik-titik jalan, jarak meter). */
    private fun fetchOsrmRoute(points: List<GeoPoint>): Pair<List<GeoPoint>, Double>? {
        return try {
            val coords = points.joinToString(";") { "${it.longitude},${it.latitude}" }
            val url = "https://router.project-osrm.org/route/v1/driving/$coords?overview=full&geometries=geojson"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("User-Agent", Configuration.getInstance().userAgentValue)
            }
            if (conn.responseCode !in 200..299) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (json.optString("code") != "Ok") return null
            val routes = json.optJSONArray("routes") ?: return null
            if (routes.length() == 0) return null
            val r = routes.getJSONObject(0)
            val pts = parseGeoJsonCoords(r.getJSONObject("geometry").getJSONArray("coordinates"))
            if (pts.size < 2) return null
            Pair(pts, r.optDouble("distance", 0.0))
        } catch (_: Exception) {
            null
        }
    }

    private fun routeSourceNote(): String =
        if (routeFromOsrm) "Mengikuti jalan asli · ${routeOptions.size} pilihan rute"
        else "Garis perkiraan, server rute tidak terjangkau"

    private fun parseGeoJsonCoords(coords: JSONArray): List<GeoPoint> {
        val list = mutableListOf<GeoPoint>()
        for (i in 0 until coords.length()) {
            val pair = coords.getJSONArray(i)
            list.add(GeoPoint(pair.getDouble(1), pair.getDouble(0)))
        }
        return list
    }

    private fun minutesFor(distKm: Double): Int {
        val kmh = when (travelMode) {
            "Jalan Kaki" -> 4.5
            "Sepeda" -> 13.0
            else -> 25.0
        }
        return ((distKm / kmh) * 60.0).roundToInt().coerceAtLeast(1)
    }

    private fun buildScoredOption(label: String, pts: List<GeoPoint>, distKm: Double, isSafe: Boolean): RouteOption {
        var score = if (isSafe) 92 else 78
        var hits = 0
        for (rep in reports) {
            val rp = GeoPoint(rep.lat, rep.lon)
            if (pts.any { distanceMeters(it, rp) < 150.0 }) {
                hits++
                score -= when (rep.category) {
                    "Rawan" -> 12
                    "Gelap" -> 8
                    "Sepi" -> 6
                    else -> 4
                }
            }
        }
        if (isNightHour()) score -= 4
        score = score.coerceIn(40, 98)

        val summary = when {
            isSafe -> "Lewat pos satpam / minimarket 24 jam"
            hits == 0 -> "Jalur tercepat, tanpa titik rawan"
            else -> "Jalur tercepat, lewat $hits titik rawan"
        }
        return RouteOption(label, pts, distKm, minutesFor(distKm), score, summary, isSafe)
    }

    private fun checkHazardProximity(pos: GeoPoint) {
        if (!isNavigating) return
        val near = reports.firstOrNull { distanceMeters(pos, GeoPoint(it.lat, it.lon)) < 120.0 } ?: return
        val now = System.currentTimeMillis()
        if (now - lastVibrateMs < 15_000L) return
        lastVibrateMs = now
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib?.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vib?.vibrate(350)
        }
        toast("Perhatian: mendekati area ${near.category} (${near.title})")
    }

    // ======================= SOS & BERBAGI =======================

    private fun triggerSos() {
        val theme = Ui.palette(isDark)
        showGlassConfirm(
            "Panggilan Darurat",
            "Hubungi $sosNumber sekarang? Lokasimu juga bisa dibagikan ke teman setelah panggilan.",
            "Hubungi $sosNumber",
            theme,
            danger = true
        ) {
            try {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sosNumber")))
            } catch (_: Exception) {
                toast("Aplikasi telepon tidak tersedia")
            }
        }
    }

    private fun shareLiveLocation() {
        val link = "https://maps.google.com/?q=${currentLocation.latitude},${currentLocation.longitude}"
        val dest = if (selectedDestinationName.isNotEmpty()) selectedDestinationName else "belum dipilih"
        val msg = "Aku lagi di sini: $link\nTujuan: $dest\nModa: $travelMode\n\nDikirim lewat SafeWay."
        try {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, msg)
                    },
                    "Bagikan lokasi ke teman"
                )
            )
        } catch (_: Exception) {
            toast("Tidak ada aplikasi untuk berbagi")
        }
    }

    // ======================= UTIL =======================

    private fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val sinLat = sin(dLat / 2)
        val sinLon = sin(dLon / 2)
        val h = sinLat * sinLat + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sinLon * sinLon
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    private fun formatTime(ts: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
}