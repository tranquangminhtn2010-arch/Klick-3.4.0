package com.buzbuz.smartautoclicker.scenarios

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.buzbuz.smartautoclicker.core.base.AppAccessSession
import com.buzbuz.smartautoclicker.core.base.KeyCheckResult

class AccessGateDialog(
    private val activity: Activity,
    private val onUnlocked: () -> Unit,
) {
    private var dialog: Dialog? = null

    fun show() {
        if (dialog?.isShowing == true || activity.isFinishing || activity.isDestroyed) return

        val d = Dialog(activity)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setCancelable(false)
        d.setCanceledOnTouchOutside(false)
        d.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                d.dismiss()
                activity.finish()
                true
            } else {
                false
            }
        }

        val dp = { v: Int -> (v * activity.resources.displayMetrics.density).toInt() }
        val black = Typeface.create("sans-serif-black", Typeface.NORMAL)
        val bold = Typeface.create("sans-serif-medium", Typeface.BOLD)

        val rootScroll = ScrollView(activity).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A0F5E"), Color.parseColor("#0B0620"), Color.parseColor("#170A3A")),
            )
        }

        val outer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(36), dp(20), dp(20))
        }

        val logo = TextView(activity).apply {
            text = "VAN TU\nDLS"
            gravity = Gravity.CENTER
            textSize = 22f
            typeface = black
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1A0B3D"))
                setStroke(dp(3), Color.parseColor("#C084FC"))
            }
        }
        outer.addView(logo, LinearLayout.LayoutParams(dp(112), dp(112)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(14)
        })
        val appName = TextView(activity).apply {
            text = "VAN TU DLS"
            textSize = 28f
            typeface = black
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        outer.addView(appName, lpMatchWrap(bottom = dp(4)))
        val tagline = TextView(activity).apply {
            text = "Nhập key để mở khóa tool"
            textSize = 14f
            typeface = bold
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#C4B5FD"))
        }
        outer.addView(tagline, lpMatchWrap(bottom = dp(22)))

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1A5C"))
                setStroke(dp(1), Color.parseColor("#66C084FC"))
                cornerRadius = dp(22).toFloat()
            }
        }

        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnTabGuest = Button(activity).apply {
            text = "Khách · Key"
            isAllCaps = false
            typeface = black
            stateListAnimator = null
        }
        val btnTabAdmin = Button(activity).apply {
            text = "Admin"
            isAllCaps = false
            typeface = black
            stateListAnimator = null
        }
        modeRow.addView(btnTabGuest, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginEnd = dp(6)
        })
        modeRow.addView(btnTabAdmin, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginStart = dp(6)
        })
        card.addView(modeRow, lpMatchWrap(bottom = dp(16)))

        val guestPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val guestHint = TextView(activity).apply {
            text = "Key kích hoạt"
            textSize = 13f
            typeface = bold
            setTextColor(Color.parseColor("#C4B5FD"))
        }
        val keyInput = EditText(activity).apply {
            hint = "VD: N6SG-R2WJ-5T2F"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine(true)
            setText(AppAccessSession.getSavedGuestKey(activity))
            setSelection(text.length)
            typeface = black
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7C6BB0"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = inputBg(activity, dp)
        }
        val guestError = TextView(activity).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#FF8A9B"))
            visibility = View.GONE
        }
        val progress = ProgressBar(activity).apply {
            visibility = View.GONE
        }
        val btnGuestConfirm = Button(activity).apply {
            text = "Xác nhận Key & Vào App"
            isAllCaps = false
            typeface = black
            textSize = 16f
            stateListAnimator = null
            setTextColor(Color.WHITE)
            background = gradBtnBg(dp)
        }
        guestPanel.addView(guestHint, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(keyInput, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(guestError, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(progress, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(8)
        })
        guestPanel.addView(btnGuestConfirm, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        card.addView(guestPanel, lpMatchWrap())

        val adminPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val adminHint = TextView(activity).apply {
            text = "Mật khẩu Admin"
            textSize = 13f
            typeface = bold
            setTextColor(Color.parseColor("#C4B5FD"))
        }
        val passInput = EditText(activity).apply {
            hint = "Mật khẩu Admin"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            typeface = black
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7C6BB0"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = inputBg(activity, dp)
        }
        val adminError = TextView(activity).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#FF8A9B"))
            visibility = View.GONE
        }
        val btnAdminConfirm = Button(activity).apply {
            text = "Mở khóa Admin"
            isAllCaps = false
            typeface = black
            textSize = 16f
            stateListAnimator = null
            setTextColor(Color.WHITE)
            background = gradBtnBg(dp)
        }
        adminPanel.addView(adminHint, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(passInput, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(adminError, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(btnAdminConfirm, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        card.addView(adminPanel, lpMatchWrap())

        outer.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val credit = TextView(activity).apply {
            text = "Phát triển bởi Minh Tran"
            textSize = 13f
            typeface = black
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#A78BFA"))
        }
        outer.addView(credit, lpMatchWrap().apply { topMargin = dp(24) })

        rootScroll.addView(outer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        fun selectMode(isAdminMode: Boolean) {
            guestPanel.visibility = if (isAdminMode) View.GONE else View.VISIBLE
            adminPanel.visibility = if (isAdminMode) View.VISIBLE else View.GONE
            guestError.visibility = View.GONE
            adminError.visibility = View.GONE

            btnTabAdmin.background = if (isAdminMode) gradBtnBg(dp) else tabOffBg(dp)
            btnTabGuest.background = if (isAdminMode) tabOffBg(dp) else gradBtnBg(dp)
            btnTabAdmin.setTextColor(if (isAdminMode) Color.WHITE else Color.parseColor("#C4B5FD"))
            btnTabGuest.setTextColor(if (isAdminMode) Color.parseColor("#C4B5FD") else Color.WHITE)
        }
        selectMode(false)

        btnTabGuest.setOnClickListener { selectMode(false) }
        btnTabAdmin.setOnClickListener { selectMode(true) }

        btnGuestConfirm.setOnClickListener {
            guestError.visibility = View.GONE
            progress.visibility = View.VISIBLE
            btnGuestConfirm.isEnabled = false
            btnTabAdmin.isEnabled = false

            AppAccessSession.verifyGuestKey(activity, keyInput.text.toString()) { result ->
                if (activity.isFinishing || activity.isDestroyed) return@verifyGuestKey
                progress.visibility = View.GONE
                btnGuestConfirm.isEnabled = true
                btnTabAdmin.isEnabled = true

                when (result) {
                    is KeyCheckResult.Success -> {
                        if (result.isOffline) {
                            Toast.makeText(activity, result.message, Toast.LENGTH_LONG).show()
                        }
                        d.dismiss()
                        onUnlocked()
                    }
                    is KeyCheckResult.Error -> {
                        guestError.text = result.message
                        guestError.visibility = View.VISIBLE
                    }
                }
            }
        }

        btnAdminConfirm.setOnClickListener {
            adminError.visibility = View.GONE
            if (AppAccessSession.verifyAdminPassword(passInput.text.toString())) {
                d.dismiss()
                onUnlocked()
            } else {
                adminError.text = "Sai mật khẩu Admin!"
                adminError.visibility = View.VISIBLE
            }
        }

        d.setContentView(rootScroll)
        d.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        d.show()
        dialog = d
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    private fun lpMatchWrap(bottom: Int = 0): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = bottom
        }
    }

    private fun inputBg(context: Context, dp: (Int) -> Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor("#120A2E"))
            setStroke(dp(1), Color.parseColor("#8B5CF6"))
            cornerRadius = dp(12).toFloat()
        }
    }

    private fun gradBtnBg(dp: (Int) -> Int): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#DB2777")),
        ).apply { cornerRadius = dp(14).toFloat() }
    }

    private fun tabOffBg(dp: (Int) -> Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor("#120A2E"))
            setStroke(dp(1), Color.parseColor("#4C3B8A"))
            cornerRadius = dp(14).toFloat()
        }
    }
}
