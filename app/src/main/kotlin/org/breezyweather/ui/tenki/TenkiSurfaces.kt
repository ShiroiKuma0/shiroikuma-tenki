/*
 * 白い熊 天気 (shiroikuma-tenki) fork: drop-in replacements for the Material 3 dialogs and buttons
 * that carry the house border by default.
 *
 * A file opts in by changing one import — `androidx.compose.material3.AlertDialog` becomes
 * `org.breezyweather.ui.tenki.AlertDialog` — so call sites stay untouched and a screen upstream
 * adds later is styled the moment its imports are switched.
 *
 * SPDX-License-Identifier: LGPL-3.0-only
 */

package org.breezyweather.ui.tenki

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.breezyweather.tenki.LocalTenkiUi
import org.breezyweather.tenki.TenkiRole
import androidx.compose.material3.AlertDialog as Material3AlertDialog
import androidx.compose.material3.Button as Material3Button
import androidx.compose.material3.FilledTonalButton as Material3FilledTonalButton
import androidx.compose.material3.OutlinedButton as Material3OutlinedButton
import androidx.compose.material3.TextButton as Material3TextButton
import androidx.compose.material3.PlainTooltip as Material3PlainTooltip

/**
 * The house outline. Draws nothing when the border width is 0 — the knob's own "draw nothing" — and
 * nothing at all when the 白い熊 天気 UI is switched off, so upstream's look comes back whole.
 */
@Composable
fun Modifier.tenkiOutline(shape: Shape, color: Color? = null): Modifier {
    val ui = LocalTenkiUi.current
    if (!ui.enabled || ui.borderWidth <= 0) return this
    return border(ui.borderWidth.dp, color ?: Color(ui.borderColor), shape)
}

/** The border stroke for widgets that take one directly (cards, buttons). */
/**
 * The house pill: never filled — transparent ground, the label and frame in their roles, the main
 * action of a block in a thick 3 dp frame, every other one in 1.25 dp. Upstream's Material look
 * while the UI page is switched off.
 */
@Composable
private fun pillColors(material: ButtonColors): ButtonColors {
    val ui = LocalTenkiUi.current
    if (!ui.enabled) return material
    val label = Color(ui.role(TenkiRole.PILL_LABEL))
    return ButtonDefaults.outlinedButtonColors(
        containerColor = Color.Transparent,
        contentColor = label,
        disabledContainerColor = Color.Transparent,
        disabledContentColor = label.copy(alpha = 0.38f)
    )
}

@Composable
private fun pillBorder(main: Boolean, enabled: Boolean, material: BorderStroke?): BorderStroke? {
    val ui = LocalTenkiUi.current
    if (!ui.enabled) return material
    val frame = Color(ui.role(TenkiRole.PILL_FRAME))
    return BorderStroke(if (main) 3.dp else 1.25.dp, if (enabled) frame else frame.copy(alpha = 0.38f))
}

@Composable
private fun dialogColor(role: TenkiRole, material: Color): Color {
    val ui = LocalTenkiUi.current
    return if (ui.enabled) Color(ui.role(role)) else material
}

@Composable
fun tenkiBorderStroke(color: Color? = null): BorderStroke? {
    val ui = LocalTenkiUi.current
    if (!ui.enabled || ui.borderWidth <= 0) return null
    return BorderStroke(ui.borderWidth.dp, color ?: Color(ui.borderColor))
}

/** Fully round pills for every button, so a tappable thing never reads as plain text. */
@Composable
private fun pillShape(): Shape = RoundedCornerShape(50)

// ----------------------------------------------------------------------------- dialog

/**
 * `AlertDialog` with the house border. Same parameter list as the Material 3 one, so switching the
 * import is the whole change.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = dialogColor(TenkiRole.DIALOG_GROUND, AlertDialogDefaults.containerColor),
    iconContentColor: Color = dialogColor(TenkiRole.DIALOG_TITLE, AlertDialogDefaults.iconContentColor),
    titleContentColor: Color = dialogColor(TenkiRole.DIALOG_TITLE, AlertDialogDefaults.titleContentColor),
    textContentColor: Color = dialogColor(TenkiRole.DIALOG_TEXT, AlertDialogDefaults.textContentColor),
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    Material3AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.tenkiOutline(shape, if (LocalTenkiUi.current.enabled) Color(LocalTenkiUi.current.role(TenkiRole.DIALOG_FRAME)) else null),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties
    )
}

// ---------------------------------------------------------------------------- buttons

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = pillShape(),
    colors: ButtonColors = pillColors(ButtonDefaults.textButtonColors()),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = pillBorder(false, enabled, tenkiBorderStroke()),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = Material3TextButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    elevation = elevation,
    border = border,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    content = content
)

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = pillShape(),
    colors: ButtonColors = pillColors(ButtonDefaults.buttonColors()),
    elevation: ButtonElevation? = if (LocalTenkiUi.current.enabled) null else ButtonDefaults.buttonElevation(),
    border: BorderStroke? = pillBorder(true, enabled, tenkiBorderStroke(MaterialTheme.colorScheme.outline)),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = Material3Button(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    elevation = elevation,
    border = border,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    content = content
)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = pillShape(),
    colors: ButtonColors = pillColors(ButtonDefaults.outlinedButtonColors()),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = pillBorder(false, enabled, tenkiBorderStroke() ?: ButtonDefaults.outlinedButtonBorder(enabled)),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = Material3OutlinedButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    elevation = elevation,
    border = border,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    content = content
)

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = pillShape(),
    colors: ButtonColors = pillColors(ButtonDefaults.filledTonalButtonColors()),
    elevation: ButtonElevation? = if (LocalTenkiUi.current.enabled) null else ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = pillBorder(false, enabled, tenkiBorderStroke()),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = Material3FilledTonalButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    elevation = elevation,
    border = border,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    content = content
)

// ----------------------------------------------------------------------------- switch

/**
 * `Switch` in the house look: an outlined pill with a solid dot, right in the on colour, left in
 * the off colour — never filled, never Material's white ring. Upstream's while the page is off.
 * Same leading parameters as the Material 3 one, so switching the import is the whole change.
 */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val ui = LocalTenkiUi.current
    if (!ui.enabled) {
        androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled)
        return
    }
    val color = Color(ui.role(if (checked) TenkiRole.SWITCH_ON else TenkiRole.SWITCH_OFF))
        .copy(alpha = if (enabled) 1f else 0.4f)
    androidx.compose.foundation.layout.Box(
        modifier
            .size(44.dp, 24.dp)
            .border(2.dp, color, RoundedCornerShape(50))
            .then(
                if (onCheckedChange != null && enabled) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 5.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        androidx.compose.foundation.layout.Box(Modifier.size(14.dp).background(color, RoundedCornerShape(50)))
    }
}

// ----------------------------------------------------------------------------- tooltip

/**
 * `PlainTooltip` in the house look: the ground with a thin accent frame and accent text — the same
 * as the View world's long-press label. Upstream's while the page is off.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun androidx.compose.material3.TooltipScope.PlainTooltip(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val ui = LocalTenkiUi.current
    if (!ui.enabled) {
        Material3PlainTooltip(modifier = modifier, content = content)
        return
    }
    val shape = RoundedCornerShape(12.dp)
    Material3PlainTooltip(
        modifier = modifier.border(1.25.dp, Color(ui.role(TenkiRole.MENU_FRAME)), shape),
        shape = shape,
        contentColor = Color(ui.role(TenkiRole.MENU_LABEL)),
        containerColor = Color(ui.role(TenkiRole.MENU_GROUND)),
        content = content
    )
}
