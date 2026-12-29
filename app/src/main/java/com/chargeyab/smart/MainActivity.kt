package com.chargeyab.smart

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.webkit.*
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var tvDeviceModel: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvCurrent: TextView
    private lateinit var tvVoltage: TextView
    private lateinit var tvWatt: TextView
    private lateinit var tvTempHealth: TextView
    private lateinit var webView: WebView
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            updateBatteryStats()
            handler.postDelayed(this, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A0F1C"))
        }

        val hardwarePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(32, 28, 32, 24)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        tvDeviceModel = TextView(this).apply {
            text = "📱 $manufacturer $model"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        tvStatus = TextView(this).apply {
            text = "در حال بررسی..."
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        headerRow.addView(tvDeviceModel)
        headerRow.addView(tvStatus)

        val metricsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 18, 0, 12)
        }

        tvCurrent = createMetricView("جریان\n0 mA")
        tvVoltage = createMetricView("ولتاژ\n0.00 V")
        tvWatt = createMetricView("توان واقعی\n0.0 W")

        metricsRow.addView(tvCurrent)
        metricsRow.addView(tvVoltage)
        metricsRow.addView(tvWatt)

        tvTempHealth = TextView(this).apply {
            text = "دما: -- °C  |  سلامت باتری: عالی  |  ظرفیت: -- mAh"
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 12f
            gravity = Gravity.CENTER
        }

        hardwarePanel.addView(headerRow)
        hardwarePanel.addView(metricsRow)
        hardwarePanel.addView(tvTempHealth)

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0F1C"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                loadWithOverviewMode = true
                useWideViewPort = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                mediaPlaybackRequiresUserGesture = false
                userAgentString = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString() ?: return false
                    if (url.startsWith("https://wa.me") || url.startsWith("whatsapp://") || url.startsWith("tel:")) {
                        try {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        return true
                    }
                    return false
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.grant(request.resources)
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    startActivityForResult(Intent.createChooser(intent, "انتخاب عکس آداپتور"), 200)
                    return true
                }
            }
        }

        rootLayout.addView(hardwarePanel)
        rootLayout.addView(webView)
        setContentView(rootLayout)

        webView.clearCache(true)
        webView.loadUrl("https://charge-match-compass.lovable.app")
    }

    private fun createMetricView(initialText: String): TextView {
        return TextView(this).apply {
            text = initialText
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
    }

    private fun updateBatteryStats() {
        val batteryStatus: Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (abs(rawCurrent) > 10000) abs(rawCurrent) / 1000 else abs(rawCurrent)

        val voltageMv = batteryStatus?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = voltageMv / 1000.0

        val watts = (voltageV * currentMa) / 1000.0

        val tempRaw = batteryStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempRaw / 10.0

        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val health = batteryStatus?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
        val healthStr = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "سالم (Good)"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "داغ شدن!"
            BatteryManager.BATTERY_HEALTH_DEAD -> "خراب"
            else -> "نرمال"
        }

        val capacity = getBatteryCapacity()

        tvStatus.text = if (isCharging) "⚡ در حال چارج ($level%)" else "🔋 دشارژ ($level%)"
        tvStatus.setTextColor(if (isCharging) Color.parseColor("#4ADE80") else Color.parseColor("#FBBF24"))

        tvCurrent.text = "جریان لحظه‌ای\n$currentMa mA"
        tvVoltage.text = String.format("ولتاژ\n%.2f V", voltageV)
        tvWatt.text = String.format("توان واقعی\n%.1f W", watts)
        tvTempHealth.text = String.format("دما: %.1f °C  |  سلامت: %s  |  ظرفیت: %d mAh", tempC, healthStr, capacity)
    }

    private fun getBatteryCapacity(): Int {
        return try {
            val powerProfile = Class.forName("com.android.internal.os.PowerProfile")
                .getConstructor(Context::class.java).newInstance(this)
            val batteryCapacity = Class.forName("com.android.internal.os.PowerProfile")
                .getMethod("getBatteryCapacity").invoke(powerProfile) as Double
            batteryCapacity.toInt()
        } catch (e: Exception) {
            4000
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200) {
            val result = if (resultCode == RESULT_OK && data?.data != null) arrayOf(data.data!!) else null
            fileUploadCallback?.onReceiveValue(result)
            fileUploadCallback = null
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(updateRunnable)
    }

    override fun onPause() {
        super.onPause()
