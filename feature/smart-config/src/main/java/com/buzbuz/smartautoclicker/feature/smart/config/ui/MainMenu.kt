/*
 * Copyright (C) 2024 Kevin Buzeau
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
package com.buzbuz.smartautoclicker.feature.smart.config.ui

import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Size
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle

import com.buzbuz.smartautoclicker.core.base.AppAccessSession
import com.buzbuz.smartautoclicker.core.base.isStopScenarioKey
import com.buzbuz.smartautoclicker.core.common.overlays.base.viewModels
import com.buzbuz.smartautoclicker.core.common.overlays.manager.OverlayManager.Companion.showAsOverlay
import com.buzbuz.smartautoclicker.core.common.overlays.menu.OverlayMenu
import com.buzbuz.smartautoclicker.core.ui.utils.getDynamicColorsContext
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.OverlayMenuBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.starters.newRestartMediaProjectionStarterOverlay
import com.buzbuz.smartautoclicker.feature.smart.config.ui.scenario.ScenarioDialog
import com.buzbuz.smartautoclicker.feature.smart.debugging.di.DebuggingViewModelsEntryPoint
import com.buzbuz.smartautoclicker.feature.smart.debugging.ui.overlay.DebugModel
import com.buzbuz.smartautoclicker.feature.tutorial.ui.dialogs.createStopWithVolumeDownTutorialDialog

import com.google.android.material.dialog.MaterialAlertDialogBuilder

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * [OverlayMenu] implementation for displaying the main menu overlay.
 *
 * This is the menu displayed once the service is started via the [com.buzbuz.smartautoclicker.scenarios.ScenarioActivity]
 * once the user has selected a scenario to be used. It allows the user to start the detection on the currently loaded
 * scenario, as well as editing the attached list of events.
 *
 * There is no overlay views attached to this overlay menu, meaning that the user will always be able to clicks on the
 * Activities displayed below it.
 */
class MainMenu(private val onStopClicked: () -> Unit) : OverlayMenu() {

    /** The view model for this menu. */
    private val viewModel: MainMenuModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { mainMenuViewModel() },
    )
    /** The view model for the debugging features. */
    private val debuggingViewModel: DebugModel by viewModels(
        entryPoint = DebuggingViewModelsEntryPoint::class.java,
        creator = { debugModel() },
    )

    private var isHiddenForPaywall: Boolean = false

    /** View binding for the content of the overlay. */
    private lateinit var viewBinding: OverlayMenuBinding

    /** The coroutine job for the observable used in debug mode. Null when not in debug mode. */
    private var debugObservableJob: Job? = null

    /**
     * Tells if this service has handled onKeyEvent with ACTION_DOWN for a key in order to return
     * the correct value when ACTION_UP is received.
     */
    private var keyDownHandled: Boolean = false

    /** True while the user is choosing where to put the round power button. */
    private var isPlacingButton: Boolean = false
    /** True once the "choose a spot" screen has been shown for this launch of the tool. */
    private var placementShownOnce: Boolean = false

    override fun onCreateMenu(layoutInflater: LayoutInflater): ViewGroup {
        viewBinding = OverlayMenuBinding.inflate(layoutInflater)
        return viewBinding.root
    }

    /** The full screen "choose a spot" view, shown only while [isPlacingButton] is true. */
    override fun onCreateOverlayView(): View = buildPlacementView()

    /** The placement view is shown/hidden by us, no animation. */
    override fun animateOverlayView(): Boolean = false

    override fun onCreate() {
        super.onCreate()

        // Ensure the debug view state is correct
        viewBinding.layoutDebug.visibility = View.GONE
        if (!AppAccessSession.isAdmin()) {
            viewBinding.btnClickList.visibility = View.GONE
            viewBinding.btnStop.visibility = View.GONE
        }
        setOverlayViewVisibility(false)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                launch { viewModel.paywallIsVisible.collect(::updateVisibilityForPaywall) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.isStartButtonEnabled.collect(::updatePlayPauseButtonEnabledState) }
                launch { viewModel.isMediaProjectionStarted.collect(::updateProjectionErrorBadge) }
                launch { viewModel.detectionState.collect(::updateDetectionState) }
                launch { viewModel.nativeLibError.collect(::showNativeLibErrorDialogIfNeeded) }
                launch { debuggingViewModel.isDebugging.collect(::updateDebugOverlayViewVisibility) }
            }
        }
    }

    override fun onStart() {
        super.onStart()

        viewModel.monitorViews(
            playMenuButton = viewBinding.btnPlay,
            configMenuButton = viewBinding.btnClickList,
        )

        // Start loading advertisement if needed
        viewModel.loadAdIfNeeded(context)

        // Right after the tool is launched, ask where the power button should be.
        if (!placementShownOnce) {
            placementShownOnce = true
            beginPlacement()
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopViewMonitoring()
    }


    override fun onKeyEvent(keyEvent: KeyEvent): Boolean {
        if (!keyEvent.isStopScenarioKey()) return false

        when (keyEvent.action) {
            KeyEvent.ACTION_DOWN -> {
                if (viewModel.stopDetection()) {
                    keyDownHandled = true
                    return true
                }
            }

            KeyEvent.ACTION_UP -> {
                if (keyDownHandled) {
                    keyDownHandled = false
                    return true
                }
            }
        }

        return false
    }

    override fun onMenuItemClicked(viewId: Int) {
        when (viewId) {
            R.id.btn_play -> onPowerClicked()
            R.id.btn_click_list -> if (AppAccessSession.isAdmin()) onConfigureClicked()
            R.id.btn_stop -> onStopClicked()
            R.id.btn_players -> context.showPlayerListDialog()
        }
    }

    override fun getWindowMaximumSize(backgroundView: ViewGroup): Size {
        val bgSize = super.getWindowMaximumSize(backgroundView)
        return Size(
            bgSize.width + context.resources.getDimensionPixelSize(R.dimen.overlay_debug_panel_width),
            bgSize.height,
        )
    }

    fun onMediaProjectionLost() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return

        overlayManager.navigateUpToRoot(context)
        viewModel.cancelScenarioChanges()
    }

    private fun onConfigureClicked() {
        if (viewModel.shouldRestartMediaProjection()) {
            showRestartMediaProjectionScreen()
            return
        }

        viewModel.startScenarioEdition {
            showScenarioConfigDialog()
        }
    }

    /**
     * Tap on the round power button.
     * While the tool runs (green), it stops it. When it is stopped (red), the user has to choose a spot again, and the
     * tool starts by itself once the spot is chosen.
     */
    private fun onPowerClicked() {
        if (viewModel.detectionState.value == UiState.Detecting) onPlayPauseClicked()
        else beginPlacement()
    }

    /** Hides the button and shows the full screen "choose a spot" view. */
    private fun beginPlacement() {
        isPlacingButton = true
        viewBinding.menuItems.visibility = View.INVISIBLE
        setOverlayViewVisibility(true)
    }

    /** The spot is chosen: hides the "choose a spot" view and starts the tool. */
    private fun finishPlacement() {
        isPlacingButton = false
        setOverlayViewVisibility(false)
        viewBinding.menuItems.visibility = View.VISIBLE

        lifecycleScope.launch {
            if (viewModel.isStartButtonEnabled.first()) onPlayPauseClicked()
        }
    }

    /** The user gave up choosing a spot: puts the button back where it was, without starting the tool. */
    private fun cancelPlacement() {
        isPlacingButton = false
        setOverlayViewVisibility(false)
        viewBinding.menuItems.visibility = View.VISIBLE
    }

    private fun onPlacementTouched(event: MotionEvent): Boolean {
        if (!isPlacingButton) return false

        val touch = Point(event.x.toInt(), event.y.toInt())
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                viewBinding.menuItems.visibility = View.VISIBLE
                moveMenuTo(touch, getPowerButtonCenterInMenu(), save = false)
            }

            MotionEvent.ACTION_UP -> {
                moveMenuTo(touch, getPowerButtonCenterInMenu(), save = true)
                finishPlacement()
            }
        }
        return true
    }

    /** Position of the center of the round power button, relative to the top left corner of the menu. */
    private fun getPowerButtonCenterInMenu(): Point = Point(
        viewBinding.menuItems.left + viewBinding.btnPlay.left + viewBinding.btnPlay.width / 2,
        viewBinding.menuItems.top + viewBinding.btnPlay.top + viewBinding.btnPlay.height / 2,
    )

    private fun buildPlacementView(): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(16), dp(22), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21B1747"))
                setStroke(dp(1), Color.parseColor("#99C084FC"))
                cornerRadius = dp(18).toFloat()
            }
        }
        card.addView(TextView(context).apply {
            text = "Chọn vị trí đặt nút bật/tắt"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        card.addView(TextView(context).apply {
            text = "Chạm vào chỗ bạn muốn (hoặc chạm giữ rồi kéo). Nhả tay là tool tự chạy."
            setTextColor(Color.parseColor("#DDD6FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(12))
        })
        card.addView(TextView(context).apply {
            text = "Hủy"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(8), dp(26), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = dp(20).toFloat()
            }
            isClickable = true
            setOnClickListener { cancelPlacement() }
        })

        return FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#B3140A32"))
            addView(
                card,
                FrameLayout.LayoutParams(dp(330), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                    .apply { topMargin = dp(24) },
            )
            setOnTouchListener { _, event -> onPlacementTouched(event) }
        }
    }

    private fun onPlayPauseClicked() {
        if (viewModel.shouldRestartMediaProjection()) {
            showRestartMediaProjectionScreen()
            return
        }

        if (viewModel.shouldShowStopVolumeDownTutorialDialog()) {
            showStopVolumeDownTutorialDialog()
            return
        }

        viewModel.toggleDetection(context)
    }

    /** Refresh the play menu item according to the scenario state. */
    private fun updatePlayPauseButtonEnabledState(canStartDetection: Boolean) =
        setMenuItemViewEnabled(viewBinding.btnPlay, canStartDetection)

    /** Refresh the menu layout according to the detection state. */
    private fun updateDetectionState(newState: UiState) {
        val currentState = viewBinding.btnPlay.tag
        if (currentState == newState) return

        viewBinding.btnPlay.tag = newState
        when (newState) {
            // Idle = switch OFF (red), Detecting = switch ON (green).
            UiState.Idle -> {
                if (currentState == null) {
                    viewBinding.btnPlay.setImageResource(R.drawable.ic_power_off)
                } else {
                    animateLayoutChanges {
                        setMenuItemVisibility(viewBinding.btnStop, AppAccessSession.isAdmin())
                        setMenuItemVisibility(viewBinding.btnClickList, AppAccessSession.isAdmin())
                        setMenuItemVisibility(viewBinding.btnPlayers, true)
                        viewBinding.btnPlay.setImageResource(R.drawable.ic_power_off)
                    }
                }
            }

            UiState.Detecting -> {
                if (currentState == null) {
                    viewBinding.btnPlay.setImageResource(R.drawable.ic_power_on)
                } else {
                    animateLayoutChanges {
                        setMenuItemVisibility(viewBinding.btnStop, false)
                        setMenuItemVisibility(viewBinding.btnClickList, false)
                        setMenuItemVisibility(viewBinding.btnPlayers, false)
                        viewBinding.btnPlay.setImageResource(R.drawable.ic_power_on)
                    }
                }
            }
        }
    }

    private fun updateVisibilityForPaywall(isHidden: Boolean) {
        if (isHidden) {
            isHiddenForPaywall = true
            hide()
        } else if (isHiddenForPaywall) {
            isHiddenForPaywall = false
            show()
        }
    }

    /**
     * Change the debug state of this UI.
     * @param isVisible true when the debug view should be shown, false to hide it.
     */
    private fun updateDebugOverlayViewVisibility(isVisible: Boolean) {
        if (isVisible && debugObservableJob == null) {
            viewBinding.layoutDebug.visibility = View.VISIBLE
            debugObservableJob = observeDebugValues()

        } else if (!isVisible && debugObservableJob != null) {
            debugObservableJob?.cancel()
            debugObservableJob = null

            viewBinding.debugEventName.text = null
            viewBinding.debugConditionName.text = null
            viewBinding.debugConfidenceRate.text = null
            viewBinding.layoutDebug.visibility = View.GONE
        }
    }

    private fun updateProjectionErrorBadge(isProjectionStarted: Boolean) {
        viewBinding.errorBadge.visibility = if (isProjectionStarted) View.GONE else View.VISIBLE
    }

    /**
     * Observe the values for the debug and update the debug views.
     * @return the coroutine job for the observable. Can be cancelled to stop the observation.
     */
    private fun observeDebugValues() = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                debuggingViewModel.debugLastPositive.collect { debugInfo ->
                    viewBinding.debugEventName.text = debugInfo.eventName
                    viewBinding.debugConditionName.text = debugInfo.conditionName
                    viewBinding.debugConfidenceRate.text = debugInfo.confidenceRateText
                }
            }
        }
    }

    private fun showScenarioConfigDialog() =
        overlayManager.navigateTo(
            context = context,
            newOverlay = ScenarioDialog(
                onConfigDiscarded = viewModel::cancelScenarioChanges,
                onConfigSaved = { viewModel.saveScenarioChanges { success -> if (!success) showScenarioSaveErrorDialog() } },
            ),
            hideCurrent = true,
        )

    private fun showScenarioSaveErrorDialog() {
        MaterialAlertDialogBuilder(context.getDynamicColorsContext(R.style.AppTheme))
            .setTitle(R.string.dialog_overlay_title_warning)
            .setMessage(R.string.error_dialog_message_scenario_saving)
            .setPositiveButton(R.string.generic_modify) { _: DialogInterface, _: Int ->
                showScenarioConfigDialog()
            }
            .setNegativeButton(android.R.string.cancel) { _: DialogInterface, _: Int ->
                viewModel.cancelScenarioChanges()
            }
            .create()
            .showAsOverlay()
    }

    private fun showStopVolumeDownTutorialDialog() {
        context.createStopWithVolumeDownTutorialDialog(
            theme = R.style.AppTheme,
            onDismissed = { showAgain ->
                if (!showAgain) viewModel.setStopWithVolumeDownDontShowAgain()
                viewModel.toggleDetection(context)
            }
        ).showAsOverlay()
    }

    private fun showNativeLibErrorDialogIfNeeded(haveError: Boolean) {
        if (!haveError) return

        MaterialAlertDialogBuilder(context.getDynamicColorsContext(R.style.AppTheme))
            .setTitle(R.string.dialog_overlay_title_warning)
            .setMessage(R.string.error_dialog_message_error_native_lib)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onStopClicked()
            }
            .create()
            .showAsOverlay()
    }

    private fun showRestartMediaProjectionScreen() {
        overlayManager.navigateTo(
            context = context,
            newOverlay = newRestartMediaProjectionStarterOverlay(context),
            hideCurrent = true,
        )
    }
}
