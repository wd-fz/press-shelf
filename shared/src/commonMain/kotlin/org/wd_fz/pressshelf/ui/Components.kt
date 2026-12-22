package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.wd_fz.pressshelf.Workspace
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

internal val Ink @Composable get() = colorScheme.onBackground
internal val Accent @Composable get() = colorScheme.primary
internal val Muted @Composable get() = colorScheme.onSurfaceSecondary
internal val Highlight @Composable get() = colorScheme.tertiaryContainer
internal val Line @Composable get() = colorScheme.dividerLine
internal val Paper @Composable get() = colorScheme.surface
internal val DangerText @Composable get() = colorScheme.error
internal val Panel @Composable get() = colorScheme.background
internal val Apricot = Color(0xFFF59663)
internal val Edge = RoundedCornerShape(14.dp)
internal val LocalWide = staticCompositionLocalOf { false }
internal val LocalShort = staticCompositionLocalOf { false }
internal val LocalShelf = staticCompositionLocalOf<Workspace> { error("No open library") }

@Composable
internal fun Label(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    size: Int = 15,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    center: Boolean = false,
    serif: Boolean = false,
) {
    Text(
        text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.42).sp,
        fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif,
        fontWeight = weight, overflow = TextOverflow.Ellipsis, maxLines = maxLines,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

@Composable
internal fun Heading(title: String, modifier: Modifier = Modifier, size: Int = 25, center: Boolean = false) {
    Label(title, modifier.semantics { heading() }, size = size, weight = FontWeight.Bold, center = center, serif = true)
}

@Composable
internal fun Tag(text: String, color: Color = Accent) {
    Text(text.uppercase(), color = color, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, fontSize = 11.sp, lineHeight = 16.sp)
}

@Composable
internal fun Helper(text: String, modifier: Modifier = Modifier) = Label(text, modifier, color = Muted, size = 13)

@Composable
internal fun Gap(size: Int = 12) = Spacer(Modifier.size(size.dp))

@Composable
internal fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

internal enum class Kind { Primary, Secondary, Quiet, Danger }

@Composable
internal fun Action(
    text: String,
    modifier: Modifier = Modifier,
    icon: Icon? = null,
    kind: Kind = Kind.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when (kind) {
        Kind.Primary -> Accent
        Kind.Secondary -> Highlight
        Kind.Quiet, Kind.Danger -> Color.Transparent
    }
    val fg = when (kind) {
        Kind.Primary -> colorScheme.onPrimary
        Kind.Danger -> DangerText
        else -> Accent
    }
    val shown = if (enabled) fg else Muted
    Button(
        onClick, modifier, enabled = enabled, minHeight = (if (compact) 36 else 46).dp,
        minWidth = 1.dp, cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = (if (compact) 11 else 16).dp, vertical = 7.dp),
        colors = ButtonDefaults.buttonColors(
            color = bg, disabledColor = Paper, contentColor = fg, disabledContentColor = Muted,
        )
    ) {
        if (icon != null) {
            Glyph(icon, shown, if (compact) 17 else 19)
            Gap(8)
        }
        Label(text, color = shown, size = if (compact) 13 else 15, weight = FontWeight.SemiBold, center = true)
    }
}

@Composable
internal fun IconAction(
    icon: Icon,
    description: String,
    color: Color = Accent,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(44.dp).clip(Edge).background(background)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, color, 21) }
}

@Composable
internal fun Choice(text: String, selected: Boolean, icon: Icon? = null, onClick: () -> Unit) {
    val color = if (selected) Accent else Muted
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.clip(shape).background(if (selected) Highlight else Panel)
            .border(1.dp, if (selected) Highlight else Line, shape)
            .clickable(role = Role.Button, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = 13.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && icon != Icon.Close) Glyph(icon, color, 16)
        Label(text, color = color, weight = FontWeight.Medium, size = 13)
        if (icon == Icon.Close) Glyph(icon, color, 14)
    }
}

@Composable
internal fun Field(
    value: String,
    label: String,
    hint: String = "",
    lines: Int = 1,
    limit: Int = 4096,
    search: Boolean = false,
    secret: Boolean = false,
    onChange: (String) -> Unit,
) {
    val shelf = LocalShelf.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (!search) Label(label, weight = FontWeight.SemiBold, size = 14)
        BasicTextField(
            value, { changed ->
                if (changed.length <= limit) onChange(changed)
                else shelf.notify("$label can have up to $limit characters. The change was not applied.", true)
            },
            Modifier.fillMaxWidth().clip(Edge).background(Panel)
                .border(if (focused) 1.5.dp else 1.dp, if (focused) Accent else Line, Edge)
                .semantics { contentDescription = label },
            textStyle = TextStyle(color = Ink, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = FontFamily.SansSerif),
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else lines * 2,
            keyboardOptions = if (search) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default,
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focus.clearFocus()
            }),
            cursorBrush = SolidColor(Accent), interactionSource = interaction,
            decorationBox = { editor ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 14.dp, end = if (search) 4.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (search) {
                        Glyph(Icon.Find, Muted)
                        Gap(10)
                    }
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (value.isEmpty()) Label(hint, color = Muted, maxLines = if (search) 1 else 3)
                        editor()
                    }
                    if (search && value.isNotEmpty()) IconAction(Icon.Close, "Clear search") { onChange("") }
                }
            }
        )
    }
}

@Composable
internal fun Modal(
    title: String,
    dismiss: () -> Unit,
    confirm: String? = null,
    enabled: Boolean = true,
    onConfirm: () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    val shelf = LocalShelf.current
    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.widthIn(max = 510.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Panel).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading(title, Modifier.weight(1f), 22)
                IconAction(Icon.Close, "Close dialog", onClick = dismiss)
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), content = body,
            )
            shelf.notice?.takeIf { it.failure }?.let { Label(it.text, color = DangerText, size = 14) }
            if (confirm != null) {
                Gap(8)
                Action(confirm, Modifier.fillMaxWidth(), enabled = enabled, onClick = onConfirm)
            }
        }
    }
}

@Composable
internal fun Confirm(title: String, explanation: String, button: String, dismiss: () -> Unit, confirm: () -> Unit) {
    Modal(title, dismiss, button, onConfirm = { dismiss(); confirm() }) { Label(explanation) }
}

@Composable
internal fun PageHeader(title: String, back: Boolean = false, action: @Composable () -> Unit = {}) {
    val short = LocalShort.current
    Row(
        Modifier.fillMaxWidth().padding(
            start = if (back) 4.dp else 20.dp, end = 16.dp,
            top = if (short) 5.dp else 18.dp, bottom = if (short) 5.dp else 14.dp,
        ),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (back) IconAction(Icon.Back, "Back", onClick = LocalBackMotion.current::back)
        Heading(title, Modifier.weight(1f), size = if (back) 21 else 25)
        action()
    }
}

@Composable
internal fun Pane(
    list: @Composable () -> Unit,
    selected: Boolean,
    detail: @Composable () -> Unit,
) {
    if (LocalWide.current) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.46f).fillMaxHeight().background(Panel)) { list() }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            Box(Modifier.weight(0.54f).fillMaxHeight().background(Paper)) { detail() }
        }
    } else {
        Box(Modifier.fillMaxSize().background(Panel)) {
            if (selected && !LocalBackPreview.current) detail() else list()
        }
    }
}

@Composable
internal fun Empty(
    icon: Icon,
    title: String,
    help: String,
    scrollable: Boolean = true,
    action: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(bottom = if (scrollable) LocalBarPadding.current else 0.dp)
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(24.dp)).background(Highlight), contentAlignment = Alignment.Center) {
            Glyph(icon, Accent, 29)
        }
        Heading(title, size = 23, center = true)
        Label(help, Modifier.widthIn(max = 370.dp), Muted, center = true)
        action()
    }
}
