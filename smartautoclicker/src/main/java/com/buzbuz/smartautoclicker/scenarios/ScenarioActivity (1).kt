/*
 * Copyright (C) 2023 Kevin Buzeau
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.scenarios

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge

import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.localservice.LocalServiceProvider
import com.buzbuz.smartautoclicker.scenarios.list.ScenarioListFragment
import com.buzbuz.smartautoclicker.scenarios.list.model.ScenarioListUiState
import com.buzbuz.smartautoclicker.core.base.AppAccessSession
import com.buzbuz.smartautoclicker.core.base.extensions.delayDrawUntil
import com.buzbuz.smartautoclicker.core.display.recorder.showMediaProjectionWarning
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.dumb.domain.model.DumbScenario
import com.buzbuz.smartautoclicker.feature.revenue.UserConsentState
import com.buzbuz.smartautoclicker.scenarios.viewmodel.ScenarioViewModel

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint

/**
 * Entry point activity for the application.
 * Shown when the user clicks on the launcher icon for the application, this activity will displays the list of
 * available scenarios, if any.
 */
@AndroidEntryPoint
class ScenarioActivity : AppCompatActivity(), ScenarioListFragment.Listener {

    /** ViewModel providing the click scenarios data to the UI. */
    private val scenarioViewModel: ScenarioViewModel by viewModels()

    /** The result launcher for the projection permission dialog. */
    private lateinit var projectionActivityResult: ActivityResultLauncher<Intent>

    /** Scenario clicked by the user. */
    private var requestedItem: ScenarioListUiState.Item.ScenarioItem? = null

    private var accessGateDialog: AccessGateDialog? = null

    private var isReportShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        installCrashRecorder(applicationContext)
        if (savedInstanceState == null) {
            AppAccessSession.lock()
        }
        setContentView(R.layout.activity_scenario)

        scenarioViewModel.stopScenario()
        scenarioViewModel.requestUserConsentIfNeeded(this)

        projectionActivityResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val scenario = requestedItem?.scenario as? Scenario
            when {
                result.resultCode != RESULT_OK -> showReport(
                    "Android không cấp quyền chụp màn hình (resultCode=${result.resultCode})."
                )
                scenario == null -> showReport(
                    "Đã cấp quyền chụp màn hình nhưng app bị tạo lại và quên tool vừa chọn. Hãy bấm tool lần nữa."
                )
                else -> startSmartScenario(result, scenario)
            }
        }

        // Splash screen is dismissed on first frame drawn, delay it until we have a user consent status
        findViewById<View>(android.R.id.content).delayDrawUntil {
            scenarioViewModel.userConsentState.value != UserConsentState.UNKNOWN
        }
    }

    override fun onResume() {
        super.onResume()
        scenarioViewModel.refreshPurchaseState()
        ensureAccessGateShown()
        readSavedProblem(this)?.let { showReport(it) }
    }

    override fun onDestroy() {
        accessGateDialog?.dismiss()
        super.onDestroy()
    }

    private fun ensureAccessGateShown() {
        if (AppAccessSession.isUnlocked()) return
        if (accessGateDialog == null) {
            accessGateDialog = AccessGateDialog(this) {
                accessGateDialog = null
                supportFragmentManager.fragments
                    .filterIsInstance<ScenarioListFragment>()
                    .forEach { it.onAccessModeUnlocked() }
            }
        }
        accessGateDialog?.show()
    }

    override fun startScenario(item: ScenarioListUiState.Item.ScenarioItem) {
        requestedItem = item

        scenarioViewModel.startPermissionFlowIfNeeded(
            activity = this,
            onAllGranted = ::onMandatoryPermissionsGranted,
        )
    }

    private fun onMandatoryPermissionsGranted() {
        scenarioViewModel.startTroubleshootingFlowIfNeeded(this) {
            when (val scenario = requestedItem?.scenario) {
                is DumbScenario -> startDumbScenario(scenario)
                is Scenario -> projectionActivityResult.showMediaProjectionWarning(
                    context = this,
                    // Android 15+: ask for the whole screen directly, without the "single app" chooser.
                    forceEntireScreen = true,
                    onError = { showUnsupportedDeviceDialog() },
                )
            }
        }
    }

    /**
     * Some devices messes up too much with Android.
     * Display a dialog in those cases and stop the application.
     */
    private fun showUnsupportedDeviceDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_overlay_title_warning)
            .setMessage(R.string.message_error_screen_capture_permission_dialog_not_found)
            .setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                finish()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
            .show()
    }

    /** Shows what went wrong, with the device information needed to fix it. */
    private fun showReport(problem: String) {
        if (isReportShown || isFinishing) return
        isReportShown = true

        val report = buildString {
            appendLine(problem)
            appendLine()
            appendLine("Máy: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            val metrics = resources.displayMetrics
            appendLine("Màn hình: ${metrics.widthPixels}x${metrics.heightPixels}, DPI ${metrics.densityDpi}")
            appendLine("Dịch vụ Trợ năng đang chạy: ${LocalServiceProvider.isServiceStarted()}")
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Thanh nổi chưa mở được")
            .setMessage(report)
            .setCancelable(false)
            .setPositiveButton("Sao chép lỗi") { _: DialogInterface, _: Int ->
                getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("loi", report))
                clearSavedProblem(this)
                isReportShown = false
            }
            .setNegativeButton("Đóng") { _: DialogInterface, _: Int ->
                clearSavedProblem(this)
                isReportShown = false
            }
            .show()
    }

    private fun startDumbScenario(scenario: DumbScenario) {
        handleScenarioStartResult(scenarioViewModel.loadDumbScenario(
            context = this,
            scenario = scenario,
        ))
    }

    private fun startSmartScenario(result: ActivityResult, scenario: Scenario) {
        handleScenarioStartResult(scenarioViewModel.loadSmartScenario(
            context = this,
            resultCode = result.resultCode,
            data = result.data!!,
            scenario = scenario,
        ))
    }

    private fun handleScenarioStartResult(result: Boolean) {
        if (result && !LocalServiceProvider.isServiceStarted()) {
            showReport("Dịch vụ Trợ năng chưa chạy. Hãy tắt rồi bật lại trong Cài đặt > Trợ năng.")
            return
        }
        if (result) finish()
        else Toast.makeText(this, R.string.toast_denied_foreground_permission, Toast.LENGTH_SHORT).show()
    }
}

private const val REPORT_PREFS = "crash_report"
private const val KEY_CRASH = "crash"
private const val KEY_LAST_EXIT = "last_exit"
private var isCrashRecorderInstalled = false

/** Saves the stack trace of any crash of the app process, including the floating menu service. */
private fun installCrashRecorder(context: Context) {
    if (isCrashRecorderInstalled) return
    isCrashRecorderInstalled = true

    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        context.getSharedPreferences(REPORT_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CRASH, Log.getStackTraceString(error).take(3000))
            .commit()
        previous?.uncaughtException(thread, error)
    }
}

/** Returns the crash saved by the recorder, or else a native crash or freeze reported by Android 11+. */
private fun readSavedProblem(context: Context): String? {
    val prefs = context.getSharedPreferences(REPORT_PREFS, Context.MODE_PRIVATE)
    prefs.getString(KEY_CRASH, null)?.let { return "App đã bị văng:\n$it" }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val exit = context.getSystemService(ActivityManager::class.java)
        ?.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        ?.firstOrNull {
            it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == ApplicationExitInfo.REASON_ANR
        }
        ?: return null

    if (exit.timestamp <= prefs.getLong(KEY_LAST_EXIT, 0L)) return null
    prefs.edit().putLong(KEY_LAST_EXIT, exit.timestamp).apply()
    return "App đã bị tắt đột ngột (mã ${exit.reason}): ${exit.description}"
}

private fun clearSavedProblem(context: Context) {
    context.getSharedPreferences(REPORT_PREFS, Context.MODE_PRIVATE).edit().remove(KEY_CRASH).apply()
}
