package com.buzbuz.smartautoclicker.feature.smart.config.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.ArrayAdapter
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

/** Lets the user tick the players to buy after each match. */
internal fun Context.showPlayerListDialog() {
    val themed = getDynamicColorsContext(R.style.AppTheme)
    val wanted = DlsShopStore.getWantedIds(this).toMutableSet()
    var shown: List<DlsPlayer> = emptyList()

    val list = ListView(themed).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }

    fun filter(query: String) {
        val search = normalizeDlsText(query)
        // Ticked players first.
        shown = DLS_PLAYERS
            .filter { normalizeDlsText(it.name).contains(search) }
            .sortedByDescending { it.id in wanted }
        list.adapter = ArrayAdapter(themed, android.R.layout.simple_list_item_multiple_choice, shown.map { it.label })
        shown.forEachIndexed { index, player -> list.setItemChecked(index, player.id in wanted) }
    }

    list.setOnItemClickListener { _, _, position, _ ->
        val id = shown[position].id
        if (list.isItemChecked(position)) wanted.add(id) else wanted.remove(id)
    }

    val search = EditText(themed).apply {
        hint = "Gõ tên cầu thủ, ví dụ: vini"
        isSingleLine = true
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })
    }

    val content = LinearLayout(themed).apply {
        orientation = LinearLayout.VERTICAL
        addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }
    filter("")

    MaterialAlertDialogBuilder(themed)
        .setTitle("Cầu thủ muốn mua")
        .setView(content)
        .setPositiveButton("Lưu") { _, _ -> DlsShopStore.setWantedIds(this, wanted) }
        .setNegativeButton("Hủy", null)
        .create()
        .showAsOverlay()
}
