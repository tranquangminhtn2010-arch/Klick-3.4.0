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

        val rootScroll = ScrollView(activity).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#F5F5F7"))
        }

        val outer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
            elevation = dp(4).toFloat()
        }

        val title = TextView(activity).apply {
            text = "Chọn chế độ vào app"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1D1B20"))
            gravity = Gravity.CENTER
        }
        card.addView(title, lpMatchWrap(bottom = dp(14)))

        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnTabGuest = Button(activity).apply {
            text = "1. Khách (Key)"
            isAllCaps = false
        }
        val btnTabAdmin = Button(activity).apply {
            text = "2. Admin"
            isAllCaps = false
        }
        modeRow.addView(btnTabGuest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })
        modeRow.addView(btnTabAdmin, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        })
        card.addView(modeRow, lpMatchWrap(bottom = dp(16)))

        val guestPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val guestHint = TextView(activity).apply {
            text = "Nhập key kích hoạt để sử dụng tool:"
            textSize = 14f
            setTextColor(Color.parseColor("#49454F"))
        }
        val keyInput = EditText(activity).apply {
            hint = "VD: N6SG-R2WJ-5T2F"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine(true)
            setText(AppAccessSession.getSavedGuestKey(activity))
            setSelection(text.length)
            setTextColor(Color.parseColor("#1D1B20"))
            setHintTextColor(Color.parseColor("#888888"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = inputBg(activity, dp)
        }
        val guestError = TextView(activity).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#B3261E"))
            visibility = View.GONE
        }
        val progress = ProgressBar(activity).apply {
            visibility = View.GONE
        }
        val btnGuestConfirm = Button(activity).apply {
            text = "Xác nhận Key & Vào App"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = btnBg("#5E35B1", dp)
        }
        guestPanel.addView(guestHint, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(keyInput, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(guestError, lpMatchWrap(bottom = dp(8)))
        guestPanel.addView(progress, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(8)
        })
        guestPanel.addView(btnGuestConfirm, lpMatchWrap())
        card.addView(guestPanel, lpMatchWrap())

        val adminPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val adminHint = TextView(activity).apply {
            text = "Nhập mật khẩu Admin:"
            textSize = 14f
            setTextColor(Color.parseColor("#49454F"))
        }
        val passInput = EditText(activity).apply {
            hint = "Mật khẩu Admin"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.parseColor("#1D1B20"))
            setHintTextColor(Color.parseColor("#888888"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = inputBg(activity, dp)
        }
        val adminError = TextView(activity).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#B3261E"))
            visibility = View.GONE
        }
        val btnAdminConfirm = Button(activity).apply {
            text = "Mở khóa Admin"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = btnBg("#1E88E5", dp)
        }
        adminPanel.addView(adminHint, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(passInput, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(adminError, lpMatchWrap(bottom = dp(8)))
        adminPanel.addView(btnAdminConfirm, lpMatchWrap())
        card.addView(adminPanel, lpMatchWrap())

        outer.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
        rootScroll.addView(outer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        fun selectMode(isAdminMode: Boolean) {
            guestPanel.visibility = if (isAdminMode) View.GONE else View.VISIBLE
            adminPanel.visibility = if (isAdminMode) View.VISIBLE else View.GONE
            guestError.visibility = View.GONE
            adminError.visibility = View.GONE

            if (isAdminMode) {
                btnTabAdmin.background = btnBg("#1E88E5", dp)
                btnTabAdmin.setTextColor(Color.WHITE)
                btnTabGuest.background = btnBg("#E0E0E0", dp)
                btnTabGuest.setTextColor(Color.parseColor("#333333"))
            } else {
                btnTabGuest.background = btnBg("#5E35B1", dp)
                btnTabGuest.setTextColor(Color.WHITE)
                btnTabAdmin.background = btnBg("#E0E0E0", dp)
                btnTabAdmin.setTextColor(Color.parseColor("#333333"))
            }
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
            setColor(Color.parseColor("#FAFAFA"))
            setStroke(dp(1), Color.parseColor("#CCCCCC"))
            cornerRadius = dp(8).toFloat()
        }
    }

    private fun btnBg(hexColor: String, dp: (Int) -> Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hexColor))
            cornerRadius = dp(10).toFloat()
        }
    }
}
