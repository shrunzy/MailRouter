package com.mail99.mailrouter.ui

import android.content.Context
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import com.mail99.mailrouter.R
import com.mail99.mailrouter.transport.disk.YandexDiskTunnel

class MainVpnActivity : AppCompatActivity() {

    private lateinit var toolbar: Toolbar
    private lateinit var btnConnect: Button
    private lateinit var btnDisconnect: Button
    private lateinit var btnConnectDisk: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvDiskStats: TextView

    private var isConnected = false

    companion object {
        private var diskTunnel: YandexDiskTunnel? = null
        private const val PREFS_NAME = "theme_prefs"
        private const val KEY_IS_NIGHT_MODE = "is_night_mode"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySavedTheme()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_vpn)

        initViews()
        setSupportActionBar(toolbar)
        setupClickListeners()
        updateUI()
        
        // Восстановление UI при повороте экрана
        restoreDiskTunnelUI()
    }

    private fun applySavedTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isNightMode = prefs.getBoolean(KEY_IS_NIGHT_MODE, true)
        val mode = if (isNightMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun initViews() {
        toolbar = findViewById(R.id.toolbar)
        btnConnect = findViewById(R.id.btnConnect)
        btnDisconnect = findViewById(R.id.btnDisconnect)
        btnConnectDisk = findViewById(R.id.btnConnectDisk)
        tvStatus = findViewById(R.id.tvStatus)
        tvSpeed = findViewById(R.id.tvSpeed)
        tvDiskStats = findViewById(R.id.tvDiskStats)
    }

    private fun setupClickListeners() {
        btnConnect.setOnClickListener { startVpnConnection() }
        btnDisconnect.setOnClickListener { stopVpnConnection() }
        btnConnectDisk.setOnClickListener { toggleYandexDisk() }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> {
                showSettingsDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isNightNow = prefs.getBoolean(KEY_IS_NIGHT_MODE, true)

        val switchView = SwitchCompat(this).apply {
            text = "Тёмная тема"
            isChecked = isNightNow
            setPadding(60, 40, 60, 40)
        }

        AlertDialog.Builder(this)
            .setTitle("Настройки")
            .setView(switchView)
            .setPositiveButton("Закрыть") { dialog, _ ->
                val isChecked = switchView.isChecked
                if (isChecked != isNightNow) {
                    prefs.edit().putBoolean(KEY_IS_NIGHT_MODE, isChecked).apply()
                    val newMode = if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                    AppCompatDelegate.setDefaultNightMode(newMode)
                }
                dialog.dismiss()
            }
            .show()
    }

    private fun toggleYandexDisk() {
        if (diskTunnel?.isConnected() == true) {
            diskTunnel?.disconnect()
            diskTunnel = null
            tvDiskStats.text = "Яндекс Диск\n(отключено)"
            updateDiskUI()
            return
        }

        val token = "y0__xD4hdPJCBjT-j8g67LA_hYwgIbTyQgBu81-FrT5hQELlPb9G5K127RsLQ"
        if (token.length < 30) {
            showToast("Ошибка: OAuth токен не задан")
            return
        }

        diskTunnel = YandexDiskTunnel(token)
        setupTunnelObserver()
        diskTunnel?.connect()
        tvDiskStats.text = "Статус: Подключение..."
    }

    private fun restoreDiskTunnelUI() {
        val tunnel = diskTunnel
        if (tunnel != null && tunnel.isConnected()) {
            setupTunnelObserver()
            // Мгновенно отображаем текущие данные, не дожидаясь тика keepalive
            val uploaded = tunnel.getUploadedBytes()
            val downloaded = tunnel.getDownloadedBytes()
            val totalKB = (uploaded + downloaded) / 1024
            tvDiskStats.text = "Яндекс Диск (Активен)\n↑ $uploaded Б\n↓ $downloaded Б\nВсего: $totalKB КБ"
            updateDiskUI()
        }
    }

    private fun setupTunnelObserver() {
        diskTunnel?.onTrafficUpdated = { uploaded, downloaded ->
            val totalKB = (uploaded + downloaded) / 1024
            tvDiskStats.text = "Яндекс Диск (Активен)\n↑ $uploaded Б\n↓ $downloaded Б\nВсего: $totalKB КБ"
            updateDiskUI()
        }
    }

    private fun updateDiskUI() {
        if (diskTunnel?.isConnected() == true) {
            btnConnectDisk.text = "ОТКЛЮЧИТЬ ЯНДЕКС ДИСК"
        } else {
            btnConnectDisk.text = "ПОДКЛЮЧИТЬ ЯНДЕКС ДИСК"
        }
    }

    private fun startVpnConnection() {
        if (isConnected) return
        isConnected = true
        updateUI()
    }

    private fun stopVpnConnection() {
        if (!isConnected) return
        isConnected = false
        updateUI()
    }

    private fun updateUI() {
        if (isConnected) {
            tvStatus.text = "Статус: ПОДКЛЮЧЕНО"
            tvStatus.setTextColor(getColor(android.R.color.holo_green_dark))
            btnConnect.isEnabled = false
            btnDisconnect.isEnabled = true
        } else {
            tvStatus.text = "Статус: ОТКЛЮЧЕНО"
            tvStatus.setTextColor(getColor(android.R.color.holo_red_dark))
            btnConnect.isEnabled = true
            btnDisconnect.isEnabled = false
        }
        tvSpeed.text = "Скорость: — Мбит/с"
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
