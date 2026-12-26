package com.buzbuz.smartautoclicker.core.processing.data.shop

import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Path
import android.os.SystemClock
import android.util.Log
import android.widget.Toast

import com.buzbuz.smartautoclicker.core.base.dls.DlsPlayer
import com.buzbuz.smartautoclicker.core.base.dls.DlsShopStore
import com.buzbuz.smartautoclicker.core.base.dls.normalizeDlsText
import com.buzbuz.smartautoclicker.core.common.actions.AndroidActionExecutor
import com.buzbuz.smartautoclicker.core.common.actions.gesture.buildSingleStroke
import com.buzbuz.smartautoclicker.core.common.actions.gesture.moveTo

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * After a match: opens Transfers, reads the cards, buys a wanted player if there are enough coins, then goes back home.
 *
 * All positions are fractions of the screen, measured on a 960x540 screen.
 * The LOCK PLAYER buttons are never clicked.
 */
internal class PlayerShopper(
    context: Context,
    private val androidExecutor: AndroidActionExecutor,
    private val screenSize: () -> Point,
) {

    private enum class Step { IDLE, WAIT_LOBBY, LIST, DIALOG, AFTER_BUY, LEAVING }

    /** A line of text read on the screen, [box] being in fractions of the screen. */
    private data class Line(val text: String, val box: RectF)

    private val appContext = context.applicationContext
    private val transfersMatcher = TransfersMatcher(appContext)
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private var step = Step.IDLE
    private var stepStartMs = 0L
    private var lobbyAttempts = 0
    private var lobbySeenMs = 0L
    /** Set when a match ends with a wanted player: the next lobby PLAY NOW goes through the shop first. */
    private var matchNeedsShop = false
    private var coins = 0
    private var targetPrice = 0
    private var target: DlsPlayer? = null

    fun onMatchFinished() {
        matchNeedsShop = DlsShopStore.getWanted(appContext).isNotEmpty()
    }

    /**
     * The lobby's PLAY NOW is about to be clicked. If a match just ended and a player is wanted, the shop takes the
     * screen first: the click is skipped, and the shop gives up after [LOBBY_SEARCH_MS] if this is not the lobby.
     * @return true when the PLAY NOW click must be skipped this frame.
     */
    fun onPlayNowFound(): Boolean {
        if (!matchNeedsShop || step != Step.IDLE) return false
        matchNeedsShop = false
        lobbyAttempts = 0
        goTo(Step.WAIT_LOBBY)
        return true
    }

    /** @return true when the shop is using the screen: the scenario must not process this frame. */
    suspend fun onFrame(frame: Bitmap): Boolean {
        if (step == Step.IDLE) return false
        return try {
            handle(frame)
        } catch (e: Exception) {
            Log.e(TAG, "Player shop failed", e)
            goTo(Step.IDLE)
            false
        }
    }

    fun close() {
        step = Step.IDLE
        recognizer.close()
    }

    private suspend fun handle(frame: Bitmap): Boolean {
        val lines = read(frame, FULL_SCREEN, scale = 2)
        val elapsed = SystemClock.elapsedRealtime() - stepStartMs

        when (step) {
            Step.IDLE -> return false

            Step.WAIT_LOBBY -> {
                val transfers = lobbyTransfersButton(frame, lines)
                if (transfers == null) {
                    lobbySeenMs = 0L
                    if (elapsed > LOBBY_SEARCH_MS) goTo(Step.IDLE)
                    return false
                }

                // Lobby just seen: hold the scenario for a few seconds before touching anything.
                val now = SystemClock.elapsedRealtime()
                if (lobbySeenMs == 0L) lobbySeenMs = now
                if (now - lobbySeenMs < LOBBY_WAIT_MS) return true

                lobbyAttempts++
                toast("Bấm Transfers tại ${(transfers.centerX() * 100).toInt()}% ngang, ${(transfers.centerY() * 100).toInt()}% dọc")
                click(transfers.centerX(), transfers.centerY())
                goTo(Step.LIST)
                delay(TRANSFERS_WAIT_MS)
            }

            Step.LIST -> {
                if (lines.any { it.text.contains("LIVE TRANSFERS") }) {
                    buyFromList(frame, lines)
                } else if (elapsed > STEP_TIMEOUT_MS) {
                    // Probably a popup above the lobby: let the scenario close it, then try again.
                    if (lobbyTransfersButton(frame, lines) != null && lobbyAttempts < MAX_LOBBY_ATTEMPTS) goTo(Step.WAIT_LOBBY)
                    else goTo(Step.LEAVING)
                }
            }

            Step.DIALOG -> {
                val wanted = target
                val buyNow = lines.firstOrNull { it.text.contains("BUY NOW") }
                val rightPlayer = wanted != null && lines.any { it.text == normalizeDlsText(wanted.name) }

                if (buyNow != null && wanted != null && rightPlayer) {
                    val x = buyNow.box.centerX()
                    val y = buyNow.box.centerY()
                    val price = readNumber(frame, RectF(x - 0.022f, y - 0.070f, x + 0.050f, y - 0.018f))
                    if (price != null && price <= coins) {
                        targetPrice = price
                        click(BUY_X, BUY_Y)
                        toast("Đã bấm mua ${wanted.name} (${wanted.rating}) giá $price")
                        goTo(Step.AFTER_BUY)
                        delay(SCREEN_DELAY_MS)
                    } else {
                        closeDialog()
                    }
                } else if (elapsed > STEP_TIMEOUT_MS) {
                    closeDialog()
                }
            }

            Step.AFTER_BUY -> {
                // A purchase lowers the coins: only then is the player marked as bought.
                val bought = target
                if (bought != null) {
                    val after = readCoins(frame)
                    if (after != null && after < coins) {
                        DlsShopStore.markBought(appContext, bought, targetPrice)
                        toast("Đã mua ${bought.name}")
                        target = null
                    }
                }

                when {
                    lines.any { it.text.contains("STORE") } -> {
                        click(STORE_CLOSE_X, STORE_CLOSE_Y)
                        delay(SCREEN_DELAY_MS)
                    }
                    lines.any { it.text.contains("TAP TO SKIP") } -> {
                        click(SKIP_X, SKIP_Y)
                        delay(SCREEN_DELAY_MS)
                    }
                    lines.any { it.text.contains("PLAYER SIGNED") } -> closeDialog()
                    lines.any { it.text.contains("BUY NOW") } -> closeDialog()
                    elapsed > AFTER_BUY_TIMEOUT_MS -> goTo(Step.LEAVING)
                    // Otherwise the confetti is still playing: wait for the next frame.
                }
            }

            Step.LEAVING -> {
                if (lobbyTransfersButton(frame, lines) != null || elapsed > LEAVE_TIMEOUT_MS) {
                    goTo(Step.IDLE)
                    return false
                }
                if (lines.any { it.text.contains("BUY NOW") }) click(CLOSE_X, CLOSE_Y)
                else click(HOME_X, HOME_Y)
                delay(SCREEN_DELAY_MS)
            }
        }
        return true
    }

    /** Looks for a wanted player that can be paid on the Transfers screen. */
    private suspend fun buyFromList(frame: Bitmap, lines: List<Line>) {
        val money = readCoins(frame)
        if (money == null) {
            toast("Không đọc được số vàng, bỏ qua lần này")
            goTo(Step.LEAVING)
            return
        }

        val wanted = DlsShopStore.getWanted(appContext)
        for (line in lines) {
            val candidates = wanted.filter { normalizeDlsText(it.name) == line.text }
            if (candidates.isEmpty()) continue

            // The name under the photo is not enough (several players share it): the rating must match too.
            val x = line.box.centerX()
            val y = line.box.centerY()
            val rating = readNumber(frame, RectF(x - 0.040f, y - 0.092f, x + 0.008f, y - 0.040f))
            val player = candidates.firstOrNull { it.rating == rating } ?: continue

            val price = readNumber(frame, RectF(x - 0.015f, y + 0.035f, x + 0.037f, y + 0.080f))
            if (price == null || price > money) {
                toast("Thấy ${player.name} nhưng không đủ vàng")
                continue
            }

            target = player
            coins = money
            click(x, y)
            goTo(Step.DIALOG)
            delay(DIALOG_WAIT_MS)
            return
        }
        goTo(Step.LEAVING)
    }

    /** The point to click on the Transfers card: found by its picture first, by its title otherwise. */
    private fun lobbyTransfersButton(frame: Bitmap, lines: List<Line>): RectF? =
        transfersMatcher.find(frame)
            ?: lines.firstOrNull { it.text == "TRANSFERS" }?.box
                ?.takeIf { lines.any { line -> line.text.contains("MY CLUB") || line.text.contains("CAREER") } }

    private suspend fun closeDialog() {
        click(CLOSE_X, CLOSE_Y)
        goTo(Step.LEAVING)
        delay(SCREEN_DELAY_MS)
    }

    private fun goTo(next: Step) {
        Log.i(TAG, "Player shop: $step -> $next")
        step = next
        stepStartMs = SystemClock.elapsedRealtime()
        if (next != Step.WAIT_LOBBY) lobbySeenMs = 0L
    }

    /**
     * The coins box moves with the top bar (manager name shown or not), so read the whole right part of the bar and
     * keep the right most number. Gems are on the left of [COINS_MIN_X] and are never taken.
     */
    private fun readCoins(frame: Bitmap): Int? =
        read(frame, TOP_BAR, scale = 3)
            .filter { it.box.centerX() > COINS_MIN_X }
            .sortedByDescending { it.box.centerX() }
            .firstNotNullOfOrNull { line -> DIGITS.findAll(line.text).lastOrNull()?.value?.toIntOrNull() }

    /** Reads a number in [area], null if there is no readable number. */
    private fun readNumber(frame: Bitmap, area: RectF): Int? =
        read(frame, area, scale = 4).firstNotNullOfOrNull { line ->
            line.text.replace(" ", "").takeIf { text -> text.isNotEmpty() && text.all(Char::isDigit) }?.toIntOrNull()
        }

    private fun read(frame: Bitmap, area: RectF, scale: Int): List<Line> {
        val left = (area.left * frame.width).toInt().coerceIn(0, frame.width - 1)
        val top = (area.top * frame.height).toInt().coerceIn(0, frame.height - 1)
        val width = (area.width() * frame.width).toInt().coerceIn(1, frame.width - left)
        val height = (area.height() * frame.height).toInt().coerceIn(1, frame.height - top)

        val crop = Bitmap.createBitmap(frame, left, top, width, height)
        // ML Kit needs images of at least 32x32.
        val scaled = Bitmap.createScaledBitmap(
            crop, (width * scale).coerceAtLeast(32), (height * scale).coerceAtLeast(32), true,
        )
        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(scaled, 0)))

        val scaleX = scaled.width.toFloat() / width
        val scaleY = scaled.height.toFloat() / height
        return result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            // Commas and dots are thousands separators: "2,610" must stay one number.
            Line(
                text = normalizeDlsText(line.text.replace(Regex("(?<=\\d)[,.](?=\\d)"), "")),
                box = RectF(
                    (left + box.left / scaleX) / frame.width,
                    (top + box.top / scaleY) / frame.height,
                    (left + box.right / scaleX) / frame.width,
                    (top + box.bottom / scaleY) / frame.height,
                ),
            )
        }
    }

    private suspend fun click(x: Float, y: Float) {
        val size = screenSize()
        val gesture = GestureDescription.Builder().buildSingleStroke(
            path = Path().apply { moveTo(Point((x * size.x).toInt(), (y * size.y).toInt()), null) },
            durationMs = CLICK_DURATION_MS,
            random = null,
        )
        withContext(Dispatchers.Main) { androidExecutor.dispatchGesture(gesture) }
    }

    private suspend fun toast(message: String) = withContext(Dispatchers.Main) {
        Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val TAG = "PlayerShopper"

        val FULL_SCREEN = RectF(0f, 0f, 1f, 1f)
        val TOP_BAR = RectF(0.55f, 0f, 0.93f, 0.09f)
        const val COINS_MIN_X = 0.70f
        val DIGITS = Regex("\\d+")
        // Tọa độ đo trên màn LDPlayer/MuMu thật bằng trang lấy tọa độ (đơn vị: % vùng hình).
        const val CLOSE_X = 0.703f
        const val CLOSE_Y = 0.308f
        const val HOME_X = 0.034f
        const val HOME_Y = 0.104f
        const val BUY_X = 0.488f
        const val BUY_Y = 0.777f

        const val CLICK_DURATION_MS = 120L
        const val SCREEN_DELAY_MS = 1_000L
        const val LOBBY_WAIT_MS = 5_000L
        const val TRANSFERS_WAIT_MS = 2_000L
        const val DIALOG_WAIT_MS = 2_000L
        const val AFTER_BUY_TIMEOUT_MS = 8_000L
        const val STORE_CLOSE_X = 0.94f
        const val STORE_CLOSE_Y = 0.108f
        const val SKIP_X = 0.5f
        const val SKIP_Y = 0.5f
        const val STEP_TIMEOUT_MS = 8_000L
        const val LEAVE_TIMEOUT_MS = 15_000L
        const val LOBBY_SEARCH_MS = 3_000L
        const val MAX_LOBBY_ATTEMPTS = 3
    }
}
