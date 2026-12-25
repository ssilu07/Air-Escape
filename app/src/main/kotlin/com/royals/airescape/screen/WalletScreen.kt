package com.royals.airescape.screen

import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.RectF
import android.widget.EditText
import android.widget.LinearLayout
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.data.SupabaseClient
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Coin balance, UPI address and withdrawal requests. */
class WalletScreen(view: GameSurfaceView) : UiScreen(view) {
    private val amountOptions = listOf(100, 150, 200, 250)
    private var selectedCoinsIndex = 0
    private var currentUpiId: String = ""
    private var statusMessage: String? = null
    private var statusIsError: Boolean = false
    private val dateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    override val backTarget = { MenuScreen(view) }

    override fun onEnter() {
        currentUpiId = GameData.savedUpiId
        AdManager.showBanner()
        // Refresh wallet and transaction status from Supabase
        GameData.syncWithCloud { currentUpiId = GameData.savedUpiId }
    }

    override fun onExit() = AdManager.hideBanner()

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h, 170, 215)
        val headerBottom = header(c, "Wallet", balance = false) { view.setScreen(MenuScreen(view)) }
        val m = u * 5f
        list(c, RectF(0f, headerBottom, w, h)) {
            var y = headerBottom + u * 2f - scroll

            // Balance and progress toward the first payout
            val coins = GameData.totalCoins
            val bal = RectF(m, y, w - m, y + u * 42f)
            Ui.card(c, bal, u)
            Ui.text(c, "Your coins", bal.left + u * 5f, y + u * 7f, u * 4f, Ui.MUTED, bold = false)
            Ui.text(c, Ui.number(coins), bal.left + u * 5f, y + u * 16f, u * 10f, Ui.GOLD, maxWidth = bal.width() * 0.6f)
            Ui.text(c, "= ${Ui.rupees(coins)}", bal.right - u * 5f, y + u * 16f, u * 5.4f, Ui.GREEN, RIGHT)
            Ui.bar(c, RectF(bal.left + u * 5f, y + u * 25f, bal.right - u * 5f, y + u * 27.4f), coins / Constants.MIN_WITHDRAW_COINS.toFloat(), Ui.GREEN)
            val left = Constants.MIN_WITHDRAW_COINS - coins
            Ui.text(c, if (left > 0) "${Ui.number(left)} more coins until you can withdraw" else "You can withdraw now", bal.left + u * 5f, y + u * 31.5f, u * 3.7f, bold = false, maxWidth = bal.width() - u * 10f)
            Ui.text(c, "1 star = 1 coin. ${Constants.COINS_PER_RUPEE} coins = \u20B91. Minimum \u20B9${Constants.MIN_WITHDRAW_RUPEES}.", bal.left + u * 5f, y + u * 37f, u * 3.4f, Ui.MUTED, bold = false, maxWidth = bal.width() - u * 10f)
            y = bal.bottom + u * 8f

            // Destination
            Ui.text(c, "UPI ID", m, y, u * 4.4f)
            y += u * 5f
            val upi = RectF(m, y, w - m, y + u * 14f)
            Ui.card(c, upi, u)
            Ui.text(c, currentUpiId.ifBlank { "Add your UPI ID" }, upi.left + u * 5f, upi.centerY(), u * 4.4f, if (currentUpiId.isBlank()) Ui.MUTED else Ui.TEXT, bold = false, maxWidth = upi.width() - u * 20f)
            Icon.EDIT.draw(c, upi.right - u * 7f, upi.centerY(), u * 6f, Ui.SKY)
            tap(upi) { showUpiInputDialog() }
            y = upi.bottom + u * 8f

            // Amount
            Ui.text(c, "Amount", m, y, u * 4.4f)
            y += u * 5f
            val gap = u * 2.4f
            val cell = (w - 2 * m - gap * 3) / 4f
            amountOptions.forEachIndexed { i, rs ->
                val r = RectF(m + i * (cell + gap), y, m + i * (cell + gap) + cell, y + u * 17f)
                val on = i == selectedCoinsIndex
                Ui.card(c, r, u, if (on) Ui.SKY else Ui.CARD)
                Ui.text(c, "\u20B9$rs", r.centerX(), r.top + u * 6.5f, u * 5.4f, if (on) Ui.INK else Ui.TEXT, CENTER)
                Ui.text(c, Ui.number(rs * Constants.COINS_PER_RUPEE), r.centerX(), r.top + u * 12.5f, u * 3.5f, if (on) Ui.INK else Ui.MUTED, CENTER, bold = false)
                tap(r) { selectedCoinsIndex = i }
            }
            y += u * 21f
            val rs = amountOptions[selectedCoinsIndex]
            button(c, RectF(m, y, w - m, y + u * 14f), "WITHDRAW \u20B9$rs", Icon.WALLET, Ui.GREEN) { requestWithdraw() }
            y += u * 18f
            statusMessage?.let {
                y = Ui.paragraph(c, it, m, y, w - 2 * m, u * 3.9f, if (statusIsError) Ui.RED else Ui.GREEN) + u * 2f
            }

            // History
            y += u * 5f
            Ui.text(c, "Recent requests", m, y, u * 4.4f)
            y += u * 5f
            val history = GameData.getWithdrawalHistory()
            if (history.isEmpty()) {
                Ui.text(c, "No requests yet. Collect stars in flight to earn coins.", m, y + u * 3f, u * 3.8f, Ui.MUTED, bold = false, maxWidth = w - 2 * m)
                y += u * 9f
            }
            for (req in history) {
                val r = RectF(m, y, w - m, y + u * 15f)
                Ui.card(c, r, u)
                Ui.text(c, "\u20B9${String.format(Locale.US, "%.2f", req.rupeeAmount)} to ${req.upiId}", r.left + u * 4f, r.top + u * 5.4f, u * 4f, maxWidth = r.width() - u * 32f)
                Ui.text(c, dateFormat.format(Date(req.timestamp)), r.left + u * 4f, r.top + u * 10.6f, u * 3.4f, Ui.MUTED, bold = false)
                Ui.text(c, req.status, r.right - u * 4f, r.centerY(), u * 3.6f, if (req.status == "PENDING") Ui.GOLD else Ui.GREEN, RIGHT)
                y = r.bottom + u * 2.4f
            }
            Ui.text(c, "Player ID ${GameData.playerId}" + if (SupabaseClient.isSyncing) " (syncing)" else "", w / 2f, y + u * 5f, u * 3.3f, Ui.MUTED, CENTER, bold = false, maxWidth = w - 2 * m)
            scrollMax = y + u * 12f + scroll - (bottom - GameSurfaceView.bannerHeight)
        }
    }

    private fun requestWithdraw() {
        val rupee = amountOptions[selectedCoinsIndex]
        val coins = rupee * Constants.COINS_PER_RUPEE
        if (currentUpiId.isBlank() || !currentUpiId.contains("@")) {
            showUpiInputDialog()
        } else if (GameData.totalCoins < coins) {
            statusMessage = "Not enough coins yet. \u20B9$rupee needs ${Ui.number(coins)} coins."
            statusIsError = true
        } else confirmAndWithdraw()
    }

    private fun showUpiInputDialog() {
        val act = view.context
        val input = EditText(act).apply {
            hint = "yourname@upi or 9876543210@paytm"
            setText(currentUpiId)
            setSingleLine(true)
        }

        val container = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (act.resources.displayMetrics.density * 20).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(input)
        }

        AlertDialog.Builder(act)
            .setTitle("Enter UPI / Paytm ID")
            .setMessage("Withdrawal payment will be sent directly to this address:")
            .setView(container)
            .setPositiveButton("SAVE") { _, _ ->
                val upi = input.text.toString().trim()
                currentUpiId = upi
                GameData.savedUpiId = upi
                statusMessage = "UPI ID saved!"
                statusIsError = false
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun confirmAndWithdraw() {
        val rupee = amountOptions[selectedCoinsIndex]
        val coins = rupee * Constants.COINS_PER_RUPEE

        val act = view.context
        val coinFmt = java.text.NumberFormat.getIntegerInstance(Locale.US).format(coins)
        AlertDialog.Builder(act)
            .setTitle("Confirm Withdrawal")
            .setMessage("Withdraw \u20B9$rupee ($coinFmt Coins) to UPI ID:\n\n$currentUpiId\n\nProcess withdrawal request?")
            .setPositiveButton("CONFIRM") { _, _ ->
                val result = GameData.submitWithdrawal(currentUpiId, coins)
                statusMessage = result.second
                statusIsError = !result.first

                if (result.first) {
                    AlertDialog.Builder(act)
                        .setTitle("Request Received! \u2705")
                        .setMessage("Your request for \u20B9$rupee has been queued.\n\nTransaction ID: ${GameData.getWithdrawalHistory().firstOrNull()?.id ?: ""}\nPayment will be credited to $currentUpiId within 24-48 hours.")
                        .setPositiveButton("GREAT", null)
                        .show()
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }
}
