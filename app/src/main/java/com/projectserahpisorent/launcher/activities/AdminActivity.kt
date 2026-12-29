package com.projectserahpisorent.launcher.activities

import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
// Removed Wi-Fi manager imports: feature removed per request
import com.projectserahpisorent.launcher.R
import com.projectserahpisorent.launcher.db.AppDatabase
import com.projectserahpisorent.launcher.services.SessionManager
import com.projectserahpisorent.launcher.utils.LockdownHelper
import com.projectserahpisorent.launcher.utils.PrefsHelper
import com.projectserahpisorent.launcher.utils.OrientationHelper
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class AdminActivity : AppCompatActivity() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Earnings views
    private lateinit var tvTodayAmount: TextView
    private lateinit var tvTodayCount: TextView
    private lateinit var tvWeekAmount: TextView
    private lateinit var tvWeekCount: TextView
    private lateinit var tvMonthAmount: TextView
    private lateinit var tvMonthCount: TextView
    private lateinit var tvAllTimeAmount: TextView
    private lateinit var tvAllTimeCount: TextView
    private lateinit var listTransactions: ListView
    private lateinit var earnings: EarningsSection

    // Apps views
    private lateinit var listApps: ListView
    private var allApps = listOf<Pair<String, String>>()
    private val appRows = mutableListOf<Pair<String, String?>>()
    private val selectedApps = mutableSetOf<String>()
    private lateinit var controls: ControlsSection
    private var initialSelectedApps = setOf<String>()

    // Settings views
    private lateinit var etBusinessName: EditText
    private lateinit var etRouterIp: EditText
    private lateinit var tvRatesSummary: TextView
    private lateinit var btnSave: Button
    private lateinit var btnChangePin: Button
    private lateinit var btnUnlockAdmin: Button
    private lateinit var btnRemoveAdmin: Button
    private lateinit var btnSaveApps: Button
    // Wi-Fi and direct session buttons removed per request
    private lateinit var btnClearData: Button
    // Lockdown buttons removed; admin mode toggles lockdown instead
    private lateinit var tvLockdownStatus: TextView
    private lateinit var btnAdminHome: ImageButton

    // Tab views
    private lateinit var tabEarnings: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabSettings: TextView
    private lateinit var tabControls: TextView
    private lateinit var panelControls: View
    private lateinit var panelEarnings: View
    private lateinit var panelApps: View
    private lateinit var panelSettings: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        OrientationHelper.applyAdaptiveOrientation(this)
        // Initialize layout first to avoid black screen background
        setContentView(R.layout.activity_admin)

        if (!intent.getBooleanExtra("pin_ok", false)) {
            // Hide the actual content view until authorized
            findViewById<View>(android.R.id.content).visibility = View.INVISIBLE
            showPinDialog()
            return
        }

        // Show content now that PIN is verified
        findViewById<View>(android.R.id.content).visibility = View.VISIBLE

        bindAllViews()
        keepClearOfSystemBars()
        earnings = EarningsSection(this, listTransactions, scope)
        controls = ControlsSection(this)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = controls.confirmLeave { finish() }
        })
        setupTabs()

        loadEarnings()
        loadAppsTab()
        loadSettingsTab()
        // Notify services that admin UI is open so overlays don't reapply (only when admin session active)
        try {
            if (SessionManager.isAdminActive(this)) sendBroadcast(Intent("com.projectserahpisorent.ADMIN_UI_OPEN"))
        } catch (e: Exception) { }
    }

    override fun onDestroy() {
        // Notify services that admin UI is closing so overlays can reapply (only when admin session active)
        try {
            if (SessionManager.isAdminActive(this)) sendBroadcast(Intent("com.projectserahpisorent.ADMIN_UI_CLOSED"))
        } catch (e: Exception) { }
        super.onDestroy()
        scope.cancel()
    }

    override fun onResume() {
        super.onResume()
        if (intent.getBooleanExtra("pin_ok", false) && ::listTransactions.isInitialized) {
            loadEarnings()
        }
        // Only clear lockdown and notify other services if admin session is actually active
        try {
            if (SessionManager.isAdminActive(this)) {
                LockdownHelper.removeLockdown(this)
                try { stopService(Intent(this, com.projectserahpisorent.launcher.services.StatusBarBlockerService::class.java)) } catch (e: Exception) {}
                try { sendBroadcast(Intent("com.projectserahpisorent.UNLOCK")) } catch (e: Exception) {}
                try { sendBroadcast(Intent("com.projectserahpisorent.ADMIN_UI_OPEN")) } catch (e: Exception) {}
            }
        } catch (e: Exception) { }
    }

    // onActivityResult and onRequestPermissionsResult handling for Wi-Fi removed

    private fun bindAllViews() {
        tvTodayAmount   = findViewById(R.id.tv_today_amount)
        tvTodayCount    = findViewById(R.id.tv_today_count)
        tvWeekAmount    = findViewById(R.id.tv_week_amount)
        tvWeekCount     = findViewById(R.id.tv_week_count)
        tvMonthAmount   = findViewById(R.id.tv_month_amount)
        tvMonthCount    = findViewById(R.id.tv_month_count)
        tvAllTimeAmount = findViewById(R.id.tv_alltime_amount)
        tvAllTimeCount  = findViewById(R.id.tv_alltime_count)
        listTransactions= findViewById(R.id.list_transactions)
        tabControls     = findViewById(R.id.tab_controls)
        panelControls   = findViewById(R.id.panel_controls)
        listApps        = findViewById(R.id.list_apps)
        etBusinessName  = findViewById(R.id.et_business_name)
        etRouterIp      = findViewById(R.id.et_router_ip)
        tvRatesSummary  = findViewById(R.id.tv_rates_summary)
        btnSave         = findViewById(R.id.btn_save)
        btnChangePin    = findViewById(R.id.btn_change_pin)
        btnUnlockAdmin  = findViewById(R.id.btn_unlock_admin)
        btnRemoveAdmin  = findViewById(R.id.btn_remove_admin)
        btnSaveApps     = findViewById(R.id.btn_save_apps)
        btnClearData    = findViewById(R.id.btn_clear_data)
        tvLockdownStatus = findViewById(R.id.tv_lockdown_status)
        btnAdminHome    = findViewById(R.id.btn_admin_home)
        tabEarnings     = findViewById(R.id.tab_earnings)
        tabApps         = findViewById(R.id.tab_apps)
        tabSettings     = findViewById(R.id.tab_settings)
        panelEarnings   = findViewById(R.id.panel_earnings)
        panelApps       = findViewById(R.id.panel_apps)
        panelSettings   = findViewById(R.id.panel_settings)

        btnSave.setOnClickListener        { saveSettings() }
        btnChangePin.setOnClickListener   { com.projectserahpisorent.launcher.utils.PinDialogHelper.showSetupPinDialog(this, isChange = true) {} }
        btnUnlockAdmin.setOnClickListener { unlockAdmin() }
        btnRemoveAdmin.setOnClickListener { removeAdminAccess() }
        btnSaveApps.setOnClickListener    { saveSelectedApps() }
        btnClearData.setOnClickListener   { confirmClearData() }
        tvRatesSummary.setOnClickListener { showRatesDialog() }
        btnAdminHome.setOnClickListener   { controls.confirmLeave { finish() } }
    }

    /** Stops the bottom buttons from sitting under the phone's navigation bar. */
    private fun keepClearOfSystemBars() {
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                        androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    // ── Tabs ──────────────────────────────────────────────────────────────────

    private fun setupTabs() {
        showTab(0)
        tabEarnings.setOnClickListener { controls.confirmLeave { showTab(0) } }
        tabApps.setOnClickListener { controls.confirmLeave { showTab(1) } }
        tabSettings.setOnClickListener { controls.confirmLeave { showTab(2) } }
        tabControls.setOnClickListener { showTab(3) }
    }

    private fun showTab(idx: Int) {
        panelEarnings.visibility = if (idx == 0) View.VISIBLE else View.GONE
        panelApps.visibility     = if (idx == 1) View.VISIBLE else View.GONE
        panelSettings.visibility = if (idx == 2) View.VISIBLE else View.GONE
        val on  = resources.getColor(R.color.brand_primary, theme)
        val off = resources.getColor(R.color.text_secondary, theme)
        tabEarnings.setTextColor(if (idx == 0) on else off)
        tabApps.setTextColor    (if (idx == 1) on else off)
        tabSettings.setTextColor(if (idx == 2) on else off)
        panelControls.visibility = if (idx == 3) View.VISIBLE else View.GONE
        tabControls.setTextColor(if (idx == 3) on else off)
        if (idx == 0) loadEarnings()
    }

    // ── Earnings ──────────────────────────────────────────────────────────────

    private fun loadEarnings() {
        scope.launch {
            val dao = AppDatabase.get(this@AdminActivity).transactionDao()
            dao.deleteDemo()
            val now = System.currentTimeMillis()
            val todayStart = startOfDay(now)
            val weekStart  = com.projectserahpisorent.launcher.utils.EarningsPeriod.range(
                com.projectserahpisorent.launcher.utils.EarningsPeriod.Type.WEEK,
                java.time.LocalDate.now()).first
            val monthStart = startOfMonth(now)

            val todayAmt  = withContext(Dispatchers.IO) { dao.sumBetween(todayStart, now) }
            val todayCnt  = withContext(Dispatchers.IO) { dao.countBetween(todayStart, now) }
            val weekAmt   = withContext(Dispatchers.IO) { dao.sumBetween(weekStart, now) }
            val weekCnt   = withContext(Dispatchers.IO) { dao.countBetween(weekStart, now) }
            val monthAmt  = withContext(Dispatchers.IO) { dao.sumBetween(monthStart, now) }
            val monthCnt  = withContext(Dispatchers.IO) { dao.countBetween(monthStart, now) }
            val allAmt    = withContext(Dispatchers.IO) { dao.sumBetween(0L, now) }
            val allCnt    = withContext(Dispatchers.IO) { dao.countBetween(0L, now) }

            tvTodayAmount.setTextColor(resources.getColor(R.color.brand_primary, theme))
            tvWeekAmount.setTextColor(resources.getColor(R.color.brand_primary, theme))
            tvMonthAmount.setTextColor(resources.getColor(R.color.brand_primary, theme))
            tvAllTimeAmount.setTextColor(resources.getColor(R.color.brand_primary, theme))

            tvTodayAmount.text   = "₱$todayAmt"
            tvTodayCount.text    = formatSessionCount(todayCnt)
            tvWeekAmount.text    = "₱$weekAmt"
            tvWeekCount.text     = formatSessionCount(weekCnt)
            tvMonthAmount.text   = "₱$monthAmt"
            tvMonthCount.text    = formatSessionCount(monthCnt)
            tvAllTimeAmount.text = "₱$allAmt"
            tvAllTimeCount.text  = formatSessionCount(allCnt)

            earnings.load()
        }
    }

    // ── Apps tab ──────────────────────────────────────────────────────────────

    private fun loadAppsTab() {
        val pm = packageManager
        selectedApps.clear()
        selectedApps.addAll(PrefsHelper.getAllowedApps(this))
        initialSelectedApps = selectedApps.toSet()

        // Every app with a launch icon, except our own
        allApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { it.packageName != packageName && pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }

        findViewById<EditText>(R.id.et_search_apps).addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) = refreshAppList()
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        listApps.setOnItemClickListener { _, _, position, _ ->
            val pkg = appRows[position].second ?: return@setOnItemClickListener
            if (!selectedApps.remove(pkg)) selectedApps.add(pkg)
            // Rows stay where they are until saved, so nothing jumps under the finger
            (listApps.adapter as BaseAdapter).notifyDataSetChanged()
            updateAppSummary()
        }
        refreshAppList()
    }

    private fun updateAppSummary() {
        val count = allApps.count { it.second in selectedApps }
        findViewById<TextView>(R.id.tv_apps_count).text = "$count of ${allApps.size} apps allowed for renters"
        val changed = selectedApps != initialSelectedApps
        btnSaveApps.isEnabled = changed
        btnSaveApps.alpha = if (changed) 1.0f else 0.4f
    }

    /** Rows are (title, package). A null package is a section heading. */
    private fun refreshAppList() {
        val query = findViewById<EditText>(R.id.et_search_apps).text.toString().trim()
        val (allowed, others) = allApps
            .filter { it.first.contains(query, ignoreCase = true) }
            .partition { it.second in initialSelectedApps }
        appRows.clear()
        if (allowed.isNotEmpty()) { appRows.add("ALLOWED APPS" to null); appRows.addAll(allowed) }
        if (others.isNotEmpty()) { appRows.add("OTHER APPS" to null); appRows.addAll(others) }

        listApps.adapter = object : BaseAdapter() {
            override fun getCount() = appRows.size
            override fun getItem(position: Int) = appRows[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getViewTypeCount() = 2
            override fun getItemViewType(position: Int) = if (appRows[position].second == null) 1 else 0
            override fun areAllItemsEnabled() = false
            override fun isEnabled(position: Int) = appRows[position].second != null

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val (title, pkg) = appRows[position]
                if (pkg == null) {
                    val heading = convertView as? TextView ?: TextView(this@AdminActivity).apply {
                        textSize = 12f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(getColor(R.color.brand_primary))
                        setPadding(4, 24, 4, 8)
                    }
                    heading.text = title
                    return heading
                }
                val view = convertView ?: layoutInflater.inflate(R.layout.item_app_admin, parent, false)
                view.findViewById<TextView>(R.id.tv_app_name).text = title
                view.findViewById<ImageView>(R.id.iv_app_icon).setImageDrawable(
                    try { packageManager.getApplicationIcon(pkg) } catch (e: Exception) { null }
                )
                view.findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.cb_app).isChecked = pkg in selectedApps
                return view
            }
        }
        updateAppSummary()
    }

    private fun saveSelectedApps() {
        PrefsHelper.setAllowedApps(this, selectedApps.toList())
        initialSelectedApps = selectedApps.toSet()

        // Notify other components (launcher) to reload allowed apps immediately
        try { sendBroadcast(Intent("com.projectserahpisorent.ALLOWED_APPS_CHANGED")) } catch (e: Exception) { }

        refreshAppList()
        toast("App selection saved!")
    }

    // ── Settings tab ──────────────────────────────────────────────────────────

    private fun loadSettingsTab() {
        val bizName = PrefsHelper.getBusinessName(this)
        etBusinessName.setText(bizName)
        etRouterIp.setText(PrefsHelper.getRouterIp(this))

        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
        if (dpm.isDeviceOwnerApp(packageName)) {
            tvLockdownStatus.text = "FULL LOCKDOWN ACTIVE (Device Owner)"
            tvLockdownStatus.setTextColor(resources.getColor(R.color.brand_primary, theme))
        } else {
            tvLockdownStatus.text = "Partial lockdown (Overlay mode).\nRun ADB command for full shade blocking."
            tvLockdownStatus.setTextColor(resources.getColor(R.color.text_tertiary, theme))
        }

        // Show "Remove Admin" button only if admin mode is currently active
        if (SessionManager.isAdminActive(this)) {
            btnRemoveAdmin.visibility = View.VISIBLE
            btnUnlockAdmin.visibility = View.GONE
        } else {
            btnRemoveAdmin.visibility = View.GONE
            btnUnlockAdmin.visibility = View.VISIBLE
        }

        refreshRatesSummary()
    }

    private fun saveSettings() {
        PrefsHelper.setBusinessName(this, etBusinessName.text.toString().trim().ifBlank { "IAN CP RENT" })
        PrefsHelper.setRouterIp(this, etRouterIp.text.toString().trim().ifBlank { "10.0.0.1" })
        loadSettingsTab() // refresh the header and fields
        toast("Settings saved!")
    }

    private fun unlockAdmin() {
        // Activate admin session and remove kiosk overlays / restrictions
        SessionManager.startAdminSession(this)

        // Attempt to remove lockdown (DPM + overlays)
        try {
            LockdownHelper.removeLockdown(this)
        } catch (e: Exception) { }

        // Extra: explicitly re-enable status bar where possible (device-owner or global fallback)
        try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val admin = com.projectserahpisorent.launcher.receivers.AdminReceiver.getComponentName(this)
            if (dpm.isDeviceOwnerApp(packageName)) {
                try { dpm.setStatusBarDisabled(admin, false) } catch (e: Exception) {}
            } else {
                try { android.provider.Settings.Global.putString(contentResolver, "policy_disable_status_bar", null) } catch (e: Exception) {}
            }
        } catch (e: Exception) { }

        // Stop overlay service if still running and notify other services
        try { stopService(Intent(this, com.projectserahpisorent.launcher.services.StatusBarBlockerService::class.java)) } catch (e: Exception) {}
        try { sendBroadcast(Intent("com.projectserahpisorent.UNLOCK")) } catch (e: Exception) {}

        try { stopLockTask() } catch (e: Exception) {}

        startActivity(Intent(this, LauncherActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        })
        finish()
    }

    private fun removeAdminAccess() {
        showConfirmationDialog(
            title = "Remove Admin Access?",
            message = "This will lock the phone immediately. Users will need to insert coins to continue.",
            actionText = "LOCK DEVICE"
        ) {
            SessionManager.endSession(this)
            LockdownHelper.applyLockdown(this)

            // Re-disable status bar when returning to kiosk
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val admin = com.projectserahpisorent.launcher.receivers.AdminReceiver.getComponentName(this)
            if (dpm.isDeviceOwnerApp(packageName)) {
                try {
                    dpm.setStatusBarDisabled(admin, true)
                } catch (e: Exception) { }
            }

            startService(Intent(this, com.projectserahpisorent.launcher.services.StatusBarBlockerService::class.java))
            startActivity(Intent(this, LockScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            // Notify launcher and services to reload state/UI immediately
            try { sendBroadcast(Intent("com.projectserahpisorent.RELOAD_NOW")) } catch (e: Exception) { }
            finish()
        }
    }

    private fun refreshRatesSummary() {
        tvRatesSummary.text = PrefsHelper.getRates(this)
            .joinToString("   |   ") { "₱${it.first} = ${it.second}min" }
        tvRatesSummary.setTextColor(resources.getColor(R.color.text_primary, theme))
    }

    // ── Dialogs ───────────────────────────────────────────────────────────────

    private fun showPinDialog() {
        if (!PrefsHelper.hasAdminPin(this)) {
            com.projectserahpisorent.launcher.utils.PinDialogHelper.showSetupPinDialog(this, isChange = false) {
                startActivity(Intent(this, AdminActivity::class.java).putExtra("pin_ok", true))
                finish()
            }
            return
        }

        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_admin_pin, null)
        val etPin = dialogView.findViewById<EditText>(R.id.et_dialog_pin)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_dialog_cancel)
        val btnEnter = dialogView.findViewById<Button>(R.id.btn_dialog_enter)

        val dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnCancel.setOnClickListener { finish() }

        btnEnter.setOnClickListener {
            val entered = etPin.text.toString().trim()
            val adminPin = PrefsHelper.getAdminPin(this)

            if (adminPin != null && entered == adminPin) {
                dialog.dismiss()
                // Re-open self with authorization
                startActivity(Intent(this, AdminActivity::class.java).putExtra("pin_ok", true))
                finish()
            } else {
                Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun showRatesDialog() {
        val rates = PrefsHelper.getRates(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_rates, null)
        val container = dialogView.findViewById<LinearLayout>(R.id.ll_rates_container)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_rates_cancel)
        val btnSave = dialogView.findViewById<Button>(R.id.btn_rates_save)

        val rows = rates.map { (peso, mins) ->
            val rowView = LayoutInflater.from(this).inflate(R.layout.item_rate_edit, container, false)
            val etP = rowView.findViewById<EditText>(R.id.et_rate_peso)
            val etM = rowView.findViewById<EditText>(R.id.et_rate_mins)

            etP.setText(peso.toString())
            etM.setText(mins.toString())

            container.addView(rowView)
            Pair(etP, etM)
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val newRates = rows.mapNotNull { (ep, em) ->
                val p = ep.text.toString().toIntOrNull() ?: return@mapNotNull null
                val m = em.text.toString().toIntOrNull() ?: return@mapNotNull null
                if (p > 0 && m > 0) p to m else null
            }
            if (newRates.isNotEmpty()) {
                PrefsHelper.setRates(this, newRates)
                refreshRatesSummary()
                toast("Rates saved")
                dialog.dismiss()
            } else {
                toast("Invalid rates — check your values")
            }
        }

        dialog.show()
    }

    private fun confirmClearData() {
        showConfirmationDialog(
            title = "Clear Earnings?",
            message = "This permanently deletes all transaction records on this phone. This cannot be undone.",
            actionText = "DELETE ALL"
        ) {
            scope.launch {
                AppDatabase.get(this@AdminActivity).transactionDao().deleteAll()
                loadEarnings()
                toast("All data cleared")
            }
        }
    }

    private fun showConfirmationDialog(
        title: String,
        message: String,
        actionText: String,
        onConfirm: () -> Unit
    ) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_confirmation, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_confirm_title)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tv_confirm_message)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_confirm_cancel)
        val btnAction = dialogView.findViewById<Button>(R.id.btn_confirm_action)

        tvTitle.text = title
        tvMessage.text = message
        btnAction.text = actionText

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnAction.setOnClickListener {
            onConfirm()
            dialog.dismiss()
        }

        dialog.show()
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun formatSessionCount(count: Int): String =
        if (count == 1) "1 session" else "$count sessions"

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun startOfDay(ms: Long): Long = Calendar.getInstance().run {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        timeInMillis
    }

    private fun startOfMonth(ms: Long): Long = Calendar.getInstance().run {
        timeInMillis = ms
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0);       set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis
    }

    // Wi‑Fi manager feature removed per request
}