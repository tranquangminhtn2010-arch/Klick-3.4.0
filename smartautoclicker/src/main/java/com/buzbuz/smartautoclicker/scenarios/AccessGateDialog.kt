package com.buzbuz.smartautoclicker.scenarios

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import com.buzbuz.smartautoclicker.core.base.AppAccessSession
import com.buzbuz.smartautoclicker.core.base.KeyCheckResult

/**
 * VAN TU DLS entry screen: Guest (license key) or Admin (password).
 *
 * The layout adapts to the window: a wide window (like the 960x540 emulator) shows the brand on the left and the
 * card on the right, a tall window stacks them. All sizes are expressed in "design pixels" and scaled to the window,
 * so the screen looks the same whatever the DPI of the emulator is.
 */
class AccessGateDialog(
    private val activity: Activity,
    private val onUnlocked: () -> Unit,
) {
    private var dialog: Dialog? = null
    private var ringAnimator: ObjectAnimator? = null

    private val metrics = activity.resources.displayMetrics
    private val isWide: Boolean = metrics.widthPixels > metrics.heightPixels

    /** Design reference: 960x540 for a wide window, 390 wide for a tall one. */
    private val unit: Float =
        if (isWide) minOf(metrics.widthPixels / 960f, metrics.heightPixels / 540f)
        else metrics.widthPixels / 390f

    private val white = Color.WHITE
    private val lilac = Color.parseColor("#C4B5FD")
    private val lavender = Color.parseColor("#DDD6FE")
    private val violet = Color.parseColor("#7C3AED")
    private val fuchsia = Color.parseColor("#C026D3")
    private val pink = Color.parseColor("#E879F9")
    private val errorColor = Color.parseColor("#FCA5A5")

    private val fontBlack: Typeface by lazy { loadFont("be_vietnam_pro_black", Typeface.BOLD) }
    private val fontExtra: Typeface by lazy { loadFont("be_vietnam_pro_extrabold", Typeface.BOLD) }
    private val fontSemi: Typeface by lazy { loadFont("be_vietnam_pro_semibold", Typeface.NORMAL) }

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
        val uiHandler = Handler(Looper.getMainLooper())
        var lockTicker: Runnable? = null
        d.setOnDismissListener {
            ringAnimator?.cancel()
            ringAnimator = null
            lockTicker?.let { uiHandler.removeCallbacks(it) }
            lockTicker = null
        }

        // ---- Card: tabs + guest panel + admin panel ----
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(26f), px(26f), px(26f), px(26f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#12FFFFFF"))
                setStroke(px(1f).coerceAtLeast(1), Color.parseColor("#29FFFFFF"))
                cornerRadius = px(28f).toFloat()
            }
        }

        val tabRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(px(4f), px(4f), px(4f), px(4f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#17FFFFFF"))
                cornerRadius = px(18f).toFloat()
            }
        }
        val btnTabGuest = makeButton("Khách · Key", 15f)
        val btnTabAdmin = makeButton("Admin", 15f)
        tabRow.addView(btnTabGuest, LinearLayout.LayoutParams(0, px(46f), 1f).apply { marginEnd = px(2f) })
        tabRow.addView(btnTabAdmin, LinearLayout.LayoutParams(0, px(46f), 1f).apply { marginStart = px(2f) })
        card.addView(tabRow, lp(top = 0f))

        // Guest panel
        val guestPanel = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val guestHint = makeText("Key kích hoạt", 13f, lavender, fontExtra)
        val keyInput = EditText(activity).apply {
            hint = "VD: N6SG-R2WJ-5T2F"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine(true)
            setText(AppAccessSession.getSavedGuestKey(activity))
            setSelection(text.length)
            setTextColor(white)
            setHintTextColor(Color.parseColor("#7C6BB0"))
            typeface = fontExtra
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 22f * unit)
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
            setPadding(px(16f), 0, px(16f), 0)
            background = inputBackground()
        }
        val guestNote = makeText("Mỗi key dùng cho một thiết bị. Key hết hạn, tool sẽ tự khóa.", 13f, lilac, fontSemi)
        val guestError = makeText("", 13f, errorColor, fontSemi).apply { visibility = View.GONE }
        val progress = ProgressBar(activity).apply {
            visibility = View.GONE
            indeterminateTintList = ColorStateList.valueOf(white)
        }
        val btnGuestConfirm = makeButton("Xác nhận Key & Vào App", 18f, black = true).apply {
            setTextColor(white)
            background = gradient(violet, fuchsia, radius = px(18f).toFloat())
        }
        guestPanel.addView(guestHint, lp(top = 14f))
        guestPanel.addView(keyInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(60f)).apply {
            topMargin = px(10f)
        })
        guestPanel.addView(guestNote, lp(top = 10f))
        guestPanel.addView(guestError, lp(top = 8f))
        guestPanel.addView(progress, LinearLayout.LayoutParams(px(28f), px(28f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = px(8f)
        })
        guestPanel.addView(btnGuestConfirm, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(60f)).apply {
            topMargin = px(14f)
        })
        card.addView(guestPanel, lp(top = 0f))

        // Admin panel
        val adminPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val adminHint = makeText("Nhập mật mã Admin", 14f, lavender, fontExtra, Gravity.CENTER)
        val keySize = if (isWide) 46f else 60f
        val dotRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val dots = List(4) {
            View(activity).also { dot ->
                dotRow.addView(dot, LinearLayout.LayoutParams(px(14f), px(14f)).apply {
                    marginStart = px(9f)
                    marginEnd = px(9f)
                })
            }
        }
        val adminError = makeText("", 13f, errorColor, fontSemi, Gravity.CENTER).apply { visibility = View.GONE }

        val pinBuilder = StringBuilder()
        val keyButtons = mutableListOf<TextView>()
        fun refreshDots(error: Boolean = false) {
            dots.forEachIndexed { index, dot ->
                dot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    val filled = index < pinBuilder.length
                    setColor(if (error) errorColor else if (filled) white else Color.TRANSPARENT)
                    setStroke(px(1.6f).coerceAtLeast(1), if (error) errorColor else lavender)
                }
            }
        }
        refreshDots()

        fun setKeysEnabled(enabled: Boolean) {
            keyButtons.forEach {
                it.isEnabled = enabled
                it.alpha = if (enabled) 1f else 0.35f
            }
        }

        fun formatRemaining(ms: Long): String {
            val totalMin = (ms + 59_999L) / 60_000L
            return "${totalMin / 60} giờ ${totalMin % 60} phút"
        }

        fun refreshLockState() {
            val remaining = AppAccessSession.getAdminLockRemainingMs(activity)
            if (remaining > 0L) {
                setKeysEnabled(false)
                adminError.text = "Nhập sai 3 lần. Thử lại sau ${formatRemaining(remaining)}"
                adminError.visibility = View.VISIBLE
                if (lockTicker == null) {
                    val ticker = object : Runnable {
                        override fun run() {
                            if (activity.isFinishing || activity.isDestroyed) return
                            if (AppAccessSession.getAdminLockRemainingMs(activity) > 0L) {
                                adminError.text = "Nhập sai 3 lần. Thử lại sau " +
                                    formatRemaining(AppAccessSession.getAdminLockRemainingMs(activity))
                                uiHandler.postDelayed(this, 1000L)
                            } else {
                                lockTicker = null
                                adminError.visibility = View.GONE
                                setKeysEnabled(true)
                            }
                        }
                    }
                    lockTicker = ticker
                    uiHandler.postDelayed(ticker, 1000L)
                }
            } else {
                setKeysEnabled(true)
            }
        }

        fun onDigitsComplete() {
            val result = AppAccessSession.verifyAdminPin(activity, pinBuilder.toString())
            when {
                result == -1 -> {
                    d.dismiss()
                    onUnlocked()
                }
                else -> {
                    refreshDots(error = true)
                    dotRow.animate().translationX(px(10f).toFloat()).setDuration(60).withEndAction {
                        dotRow.animate().translationX(0f).setDuration(60).start()
                    }.start()
                    uiHandler.postDelayed({
                        pinBuilder.setLength(0)
                        refreshDots()
                    }, 450L)
                    if (result == -2 || result == 0) {
                        refreshLockState()
                    } else {
                        adminError.text = "Sai mật mã. Còn $result lần thử"
                        adminError.visibility = View.VISIBLE
                    }
                }
            }
        }

        fun onKeyPressed(label: String) {
            if (AppAccessSession.getAdminLockRemainingMs(activity) > 0L) return
            if (label == "⌫") {
                if (pinBuilder.isNotEmpty()) pinBuilder.setLength(pinBuilder.length - 1)
                refreshDots()
            } else if (pinBuilder.length < 4) {
                adminError.visibility = View.GONE
                pinBuilder.append(label)
                refreshDots()
                if (pinBuilder.length == 4) onDigitsComplete()
            }
        }

        fun makeKey(label: String): View {
            if (label.isEmpty()) return View(activity)
            return TextView(activity).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(white)
                typeface = fontExtra
                setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (label == "⌫") 20f else 24f) * unit)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#2EFFFFFF"))
                }
                isClickable = true
                setOnClickListener { onKeyPressed(label) }
                keyButtons.add(this)
            }
        }

        val keypad = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "⌫"),
        ).forEachIndexed { rowIndex, labels ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            labels.forEachIndexed { colIndex, label ->
                row.addView(makeKey(label), LinearLayout.LayoutParams(px(keySize), px(keySize)).apply {
                    marginStart = px(if (isWide) 9f else 12f)
                    marginEnd = px(if (isWide) 9f else 12f)
                })
            }
            keypad.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = px(if (rowIndex == 0) 0f else if (isWide) 7f else 10f) })
        }

        adminPanel.addView(adminHint, lp(top = if (isWide) 10f else 14f))
        adminPanel.addView(dotRow, lp(top = if (isWide) 10f else 14f))
        adminPanel.addView(adminError, lp(top = 8f))
        adminPanel.addView(keypad, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = px(if (isWide) 10f else 16f)
        })
        card.addView(adminPanel, lp(top = 0f))

        // ---- Tabs behaviour ----
        fun styleTab(button: Button, selected: Boolean) {
            button.background = if (selected) {
                gradient(violet, fuchsia, radius = px(14f).toFloat())
            } else {
                GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = px(14f).toFloat()
                }
            }
            button.setTextColor(if (selected) white else lavender)
        }

        fun selectMode(isAdminMode: Boolean) {
            guestPanel.visibility = if (isAdminMode) View.GONE else View.VISIBLE
            adminPanel.visibility = if (isAdminMode) View.VISIBLE else View.GONE
            guestError.visibility = View.GONE
            adminError.visibility = View.GONE
            if (isAdminMode) {
                pinBuilder.setLength(0)
                refreshDots()
                refreshLockState()
            }
            styleTab(btnTabGuest, !isAdminMode)
            styleTab(btnTabAdmin, isAdminMode)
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

        // ---- Whole screen ----
        val root = FrameLayout(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A1066"), Color.parseColor("#0D0620")),
            )
        }

        if (isWide) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(56f), px(24f), px(56f), px(48f))
            }
            row.addView(buildBrand(ringSize = 210f, titleSize = 44f, taglineSize = 17f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(card, LinearLayout.LayoutParams(px(400f), ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } else {
            val scroll = ScrollView(activity).apply { isFillViewport = true }
            val column = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(px(24f), px(40f), px(24f), px(64f))
            }
            column.addView(buildBrand(ringSize = 148f, titleSize = 32f, taglineSize = 15f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            column.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = px(26f)
            })
            scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        // Credit, always visible at the bottom.
        val credit = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        credit.addView(makeText("Phát triển bởi ", 13f, lilac, fontSemi))
        credit.addView(makeText("Minh Tran", 13f, white, fontBlack))
        root.addView(credit, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply { bottomMargin = px(20f) })

        d.setContentView(root)
        d.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        d.show()
        dialog = d
    }

    fun dismiss() {
        ringAnimator?.cancel()
        ringAnimator = null
        dialog?.dismiss()
        dialog = null
    }

    /** Avatar (purple ring with a light streak running around it) + name + tagline. */
    private fun buildBrand(ringSize: Float, titleSize: Float, taglineSize: Float): LinearLayout {
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // The ring view is 1.2x bigger than the ring itself, to leave room for the glow around it.
        val frameSize = px(ringSize * 1.2f)
        val frame = FrameLayout(activity)
        val ring = SweepRingView(activity)
        frame.addView(ring, FrameLayout.LayoutParams(frameSize, frameSize))

        val diskSize = (frameSize * 0.754f).toInt()
        val disk = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setShape(GradientDrawable.OVAL)
                setGradientType(GradientDrawable.RADIAL_GRADIENT)
                setGradientRadius(diskSize * 0.62f)
                setGradientCenter(0.5f, 0.35f)
                setColors(intArrayOf(Color.parseColor("#3B1A8A"), Color.parseColor("#150A35")))
            }
        }
        disk.addView(makeText("VAN TU", ringSize * 0.145f, white, fontBlack, Gravity.CENTER))
        disk.addView(makeText("DLS", ringSize * 0.2f, pink, fontBlack, Gravity.CENTER).apply { letterSpacing = 0.08f })
        frame.addView(disk, FrameLayout.LayoutParams(diskSize, diskSize, Gravity.CENTER))

        column.addView(frame, LinearLayout.LayoutParams(frameSize, frameSize))

        val title = makeText("VAN TU DLS", titleSize, white, fontBlack, Gravity.CENTER).apply { letterSpacing = 0.06f }
        title.paint.shader = LinearGradient(
            0f, 0f, title.paint.measureText("VAN TU DLS") * 1.1f, 0f,
            intArrayOf(white, Color.parseColor("#E9D5FF"), Color.parseColor("#F0ABFC")),
            null,
            Shader.TileMode.CLAMP,
        )
        column.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(4f)
        })
        column.addView(makeText("Nhập key để mở khóa tool", taglineSize, lilac, fontSemi, Gravity.CENTER),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = px(8f)
            })

        ring.post {
            ringAnimator?.cancel()
            ringAnimator = ObjectAnimator.ofFloat(ring, View.ROTATION, 0f, 360f).apply {
                duration = 7000L
                repeatCount = ObjectAnimator.INFINITE
                interpolator = LinearInterpolator()
                start()
            }
        }
        return column
    }

    // ---- Small helpers ----

    private fun px(designPx: Float): Int = (designPx * unit).toInt()

    private fun loadFont(resName: String, fallbackStyle: Int): Typeface {
        val id = activity.resources.getIdentifier(resName, "font", activity.packageName)
        val loaded: Typeface? = if (id != 0) {
            try {
                ResourcesCompat.getFont(activity, id)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        return loaded ?: Typeface.create(Typeface.DEFAULT, fallbackStyle)
    }

    private fun makeText(
        value: String,
        designSize: Float,
        color: Int,
        face: Typeface,
        gravityFlags: Int = Gravity.START,
    ): TextView = TextView(activity).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_PX, designSize * unit)
        setTextColor(color)
        typeface = face
        gravity = gravityFlags
    }

    private fun makeButton(label: String, designSize: Float, black: Boolean = false): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        stateListAnimator = null
        minHeight = 0
        minimumHeight = 0
        setPadding(0, 0, 0, 0)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, designSize * unit)
        typeface = if (black) fontBlack else fontExtra
    }

    private fun gradient(vararg colors: Int, radius: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply { cornerRadius = radius }

    private fun inputBackground(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor("#A60A041E"))
        setStroke(px(1.5f).coerceAtLeast(1), Color.parseColor("#A855F7"))
        cornerRadius = px(16f).toFloat()
    }

    private fun lp(top: Float): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = px(top) }

    /** Purple sweep-gradient ring with a bright streak, plus a soft glow around it. Rotated by an animator. */
    private class SweepRingView(context: Context) : View(context) {

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var centerX = 0f
        private var centerY = 0f
        private var halfSize = 0f
        private var ringRadius = 0f

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            centerX = w / 2f
            centerY = h / 2f
            halfSize = minOf(w, h) / 2f

            val outer = halfSize * 0.8333f
            val thickness = outer * 0.095f
            ringPaint.strokeWidth = thickness
            ringRadius = outer - thickness / 2f

            ringPaint.shader = SweepGradient(
                centerX, centerY,
                intArrayOf(
                    Color.parseColor("#4C1D95"),
                    Color.parseColor("#7C3AED"),
                    Color.parseColor("#E879F9"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#E879F9"),
                    Color.parseColor("#7C3AED"),
                    Color.parseColor("#4C1D95"),
                ),
                floatArrayOf(0f, 0.2f, 0.4f, 0.46f, 0.52f, 0.7f, 1f),
            )
            glowPaint.shader = RadialGradient(
                centerX, centerY, halfSize,
                intArrayOf(
                    Color.parseColor("#00C026D3"),
                    Color.parseColor("#00C026D3"),
                    Color.parseColor("#88C026D3"),
                    Color.parseColor("#00C026D3"),
                ),
                floatArrayOf(0f, 0.7f, 0.86f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawCircle(centerX, centerY, halfSize, glowPaint)
            canvas.drawCircle(centerX, centerY, ringRadius, ringPaint)
        }
    }
}
