package com.buzbuz.smartautoclicker.feature.smart.config.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView

import com.buzbuz.smartautoclicker.core.base.dls.DLS_PLAYERS
import com.buzbuz.smartautoclicker.core.base.dls.DlsPlayer
import com.buzbuz.smartautoclicker.core.base.dls.DlsShopStore
import com.buzbuz.smartautoclicker.core.base.dls.normalizeDlsText
import com.buzbuz.smartautoclicker.core.common.overlays.manager.OverlayManager.Companion.showAsOverlay
import com.buzbuz.smartautoclicker.core.ui.utils.getDynamicColorsContext
import com.buzbuz.smartautoclicker.feature.smart.config.R

import com.google.android.material.dialog.MaterialAlertDialogBuilder

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Two tabs: "Muốn mua" (tick the players to buy after each match) and "Đã mua" (what the shop bought, with price and
 * time). A bought player is never shown in "Muốn mua", and tapping one in "Đã mua" puts him back to be searched for.
 */
internal fun Context.showPlayerListDialog() {
    val context = this
    val themed = getDynamicColorsContext(R.style.AppTheme)
    val dateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    val boughtIds = DlsShopStore.getBought(context).map { it.player.id }.toSet()
    val wanted = DlsShopStore.getWantedIds(context).filterNot { it in boughtIds }.toMutableSet()
    var boughtTab = false
    var shownWanted: List<DlsPlayer> = emptyList()
    var shownBought: List<DlsShopStore.Bought> = emptyList()

    val list = ListView(themed)

    fun showWanted(query: String) {
        val search = normalizeDlsText(query)
        // Ticked players first.
        shownWanted = DLS_PLAYERS
            .filter { it.id !in boughtIds && normalizeDlsText(it.name).contains(search) }
            .sortedByDescending { it.id in wanted }
        list.choiceMode = ListView.CHOICE_MODE_MULTIPLE
        list.adapter = ArrayAdapter(themed, android.R.layout.simple_list_item_multiple_choice, shownWanted.map { it.label })
        shownWanted.forEachIndexed { index, player -> list.setItemChecked(index, player.id in wanted) }
    }

    fun showBought() {
        shownBought = DlsShopStore.getBought(context)
        list.choiceMode = ListView.CHOICE_MODE_NONE
        list.adapter = ArrayAdapter(
            themed,
            android.R.layout.simple_list_item_1,
            shownBought.map { "${it.player.label}  ·  ${it.price} vàng  ·  ${dateFormat.format(Date(it.timeMs))}" },
        )
    }

    list.setOnItemClickListener { _, _, position, _ ->
        if (boughtTab) {
            // Put him back in the search: he can be bought again.
            DlsShopStore.clearBought(context, shownBought[position].player)
            showBought()
        } else {
            val id = shownWanted[position].id
            if (list.isItemChecked(position)) wanted.add(id) else wanted.remove(id)
        }
    }

    val search = EditText(themed).apply {
        hint = "Gõ tên cầu thủ, ví dụ: vini"
        isSingleLine = true
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (!boughtTab) showWanted(s?.toString().orEmpty())
            }
        })
    }

    val wantedButton = Button(themed).apply { text = "Muốn mua" }
    val boughtButton = Button(themed).apply { text = "Đã mua" }

    fun selectTab(bought: Boolean) {
        boughtTab = bought
        search.isEnabled = !bought
        wantedButton.isEnabled = bought
        boughtButton.isEnabled = !bought
        if (bought) showBought() else showWanted(search.text.toString())
    }
    wantedButton.setOnClickListener { selectTab(false) }
    boughtButton.setOnClickListener { selectTab(true) }

    val tabs = LinearLayout(themed).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(wantedButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(boughtButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    val content = LinearLayout(themed).apply {
        orientation = LinearLayout.VERTICAL
        addView(tabs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }
    selectTab(false)

    MaterialAlertDialogBuilder(themed)
        .setTitle("Cầu thủ")
        .setView(content)
        .setPositiveButton("Lưu") { _, _ ->
            // Players bought since the dialog opened are never put back in the wanted list.
            val boughtNow = DlsShopStore.getBought(context).map { it.player.id }.toSet()
            DlsShopStore.setWantedIds(context, wanted - boughtNow)
        }
        .setNegativeButton("Hủy", null)
        .create()
        .showAsOverlay()
}
