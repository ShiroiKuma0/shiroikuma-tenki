/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import org.breezyweather.R

/**
 * shiroikuma fork: every colour of the fork's own surfaces as a role of its own — the text of a
 * pill, its frame, a switch on and off, a dialog's ground, title and body, each menu icon role, the
 * seven section-icon colours — settable on the UI page in the section the item belongs to.
 *
 * A role that 白い熊 never set follows its default, and most defaults are derived from the page's
 * foundation colours (the nine of [TenkiUiState.ColorSlot]), so changing the accent still carries
 * every yellow with it. Colours that carry a meaning (add is green, delete is red …) keep their
 * settled values as defaults. An override is stored as `role_<NAME>` in the UI page's own
 * preferences, so it travels in the export with everything else.
 */
enum class TenkiRole(val group: Group, @StringRes val label: Int, val default: (TenkiUiState) -> Int) {
    // ----------------------------------------------------------------- text
    HEADING(Group.TEXT, R.string.tenki_role_heading, { it.accentColor }),
    DIM_GOLD(Group.TEXT, R.string.tenki_role_dim_gold, { DIM_GOLD_DEFAULT }),
    LINK(Group.TEXT, R.string.tenki_role_link, { it.accentColor }),

    // ------------------------------------------------------------- controls
    PILL_FRAME(Group.CONTROLS, R.string.tenki_role_pill_frame, { it.accentColor }),
    PILL_LABEL(Group.CONTROLS, R.string.tenki_role_pill_label, { it.accentColor }),
    SWITCH_ON(Group.CONTROLS, R.string.tenki_role_switch_on, { it.accentColor }),
    SWITCH_OFF(Group.CONTROLS, R.string.tenki_role_switch_off, { SWITCH_OFF_DEFAULT }),
    SLIDER(Group.CONTROLS, R.string.tenki_role_slider, { it.accentColor }),
    FIELD_FRAME(Group.CONTROLS, R.string.tenki_role_field_frame, { it.accentColor }),

    // ------------------------------------------------------ dialogs, menus
    DIALOG_GROUND(Group.DIALOGS, R.string.tenki_role_dialog_ground, { it.background }),
    DIALOG_FRAME(Group.DIALOGS, R.string.tenki_role_dialog_frame, { it.accentColor }),
    DIALOG_TITLE(Group.DIALOGS, R.string.tenki_role_dialog_title, { it.accentColor }),
    DIALOG_TEXT(Group.DIALOGS, R.string.tenki_role_dialog_text, { it.textColor }),
    MENU_GROUND(Group.DIALOGS, R.string.tenki_role_menu_ground, { it.background }),
    MENU_FRAME(Group.DIALOGS, R.string.tenki_role_menu_frame, { it.accentColor }),
    MENU_LABEL(Group.DIALOGS, R.string.tenki_role_menu_label, { it.accentColor }),
    MENU_DIVIDER(Group.DIALOGS, R.string.tenki_role_menu_divider, { darker(it.accentColor) }),
    ICON_ADD(Group.DIALOGS, R.string.tenki_role_icon_add, { GREEN }),
    ICON_OPEN(Group.DIALOGS, R.string.tenki_role_icon_open, { LIGHT_BLUE }),
    ICON_SHARE(Group.DIALOGS, R.string.tenki_role_icon_share, { ORANGE }),
    ICON_PLACE(Group.DIALOGS, R.string.tenki_role_icon_place, { HEAVY_BLUE }),
    ICON_FLASH(Group.DIALOGS, R.string.tenki_role_icon_flash, { ROSE }),
    DELETE(Group.DIALOGS, R.string.tenki_role_delete, { RED }),

    // ------------------------------------------------------ cards and tabs
    TAB_FRAME(Group.CARDS, R.string.tenki_role_tab_frame, { it.accentColor }),
    TAB_LABEL(Group.CARDS, R.string.tenki_role_tab_label, { it.accentColor }),
    TAB_DIM(Group.CARDS, R.string.tenki_role_tab_dim, { SWITCH_OFF_DEFAULT }),

    // -------------------------------------------------------- the UI page
    CHIP_FRAME(Group.PAGE, R.string.tenki_role_chip_frame, { it.accentColor }),
    CHIP_LABEL(Group.PAGE, R.string.tenki_role_chip_label, { it.accentColor }),
    PAGE_DIVIDER(Group.PAGE, R.string.tenki_role_page_divider, { darker(it.accentColor) }),
    FLASH(Group.PAGE, R.string.tenki_role_flash, { it.accentColor }),

    // ------------------------------------------------- the seven section colours
    SECTION_BASE(Group.SECTIONS, R.string.tenki_role_section_base, { it.accentColor }),
    SECTION_CONTROLS(Group.SECTIONS, R.string.tenki_role_section_controls, { GREEN }),
    SECTION_WORDS(Group.SECTIONS, R.string.tenki_role_section_words, { LIGHT_BLUE }),
    SECTION_FRAME(Group.SECTIONS, R.string.tenki_role_section_frame, { HEAVY_BLUE }),
    SECTION_OUTWARD(Group.SECTIONS, R.string.tenki_role_section_outward, { ORANGE }),
    SECTION_WARNING(Group.SECTIONS, R.string.tenki_role_section_warning, { RED }),
    SECTION_FLASH(Group.SECTIONS, R.string.tenki_role_section_flash, { ROSE }),
    ;

    /** Where on the UI page a role's swatch row sits. */
    enum class Group { TEXT, CONTROLS, DIALOGS, CARDS, PAGE, SECTIONS }

    val key get() = KEY_PREFIX + name

    /** The colour before the UI state exists — the house value, with the accent as yellow. */
    val fallback: Int get() = when (this) {
        DIM_GOLD -> DIM_GOLD_DEFAULT
        SWITCH_OFF, TAB_DIM -> SWITCH_OFF_DEFAULT
        ICON_ADD, SECTION_CONTROLS -> GREEN
        ICON_OPEN, SECTION_WORDS -> LIGHT_BLUE
        ICON_PLACE, SECTION_FRAME -> HEAVY_BLUE
        ICON_SHARE, SECTION_OUTWARD -> ORANGE
        DELETE, SECTION_WARNING -> RED
        ICON_FLASH, SECTION_FLASH -> ROSE
        DIALOG_GROUND, MENU_GROUND -> 0xFF000000.toInt()
        else -> 0xFFFFFF00.toInt()
    }

    /** The colour in force, for code outside composition (the View world). */
    fun current(): Int = TenkiUiState.peek()?.role(this) ?: fallback

    companion object {
        const val KEY_PREFIX = "role_"
        const val GREEN = 0xFF00A550.toInt()
        const val LIGHT_BLUE = 0xFF00B0FF.toInt()
        const val HEAVY_BLUE = 0xFF0066FF.toInt()
        const val ORANGE = 0xFFFF8000.toInt()
        const val RED = 0xFFFF0000.toInt()
        const val ROSE = 0xFFFF3D7F.toInt()
        const val DIM_GOLD_DEFAULT = 0xFF968228.toInt()
        const val SWITCH_OFF_DEFAULT = 0xFF8C8C00.toInt()

        /** The darker accent of dividers: derived, never a constant of its own. */
        fun darker(color: Int) = ColorUtils.blendARGB(color, 0xFF000000.toInt(), 0.45f)
    }
}

/** The stored overrides, observable, so a swatch changed on the page repaints everything at once. */
class TenkiRoleStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(TenkiUiConfig.PREFS, Context.MODE_PRIVATE)
    val overrides = mutableStateMapOf<String, Int>()

    init {
        reload()
    }

    fun reload() {
        overrides.clear()
        prefs.all.forEach { (k, v) -> if (k.startsWith(TenkiRole.KEY_PREFIX) && v is Int) overrides[k] = v }
    }

    fun set(role: TenkiRole, value: Int) {
        prefs.edit { putInt(role.key, value) }
        overrides[role.key] = value
    }

    fun reset(role: TenkiRole) {
        prefs.edit { remove(role.key) }
        overrides.remove(role.key)
    }

    fun resetAll() {
        prefs.edit { overrides.keys.forEach { remove(it) } }
        overrides.clear()
    }
}
