package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String?,
    onBack: (() -> Unit)?,
    scrolls: Boolean = true,
    hero: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            if (title != null && hero) {
                HeroTopBar(title, behavior, actions)
            } else if (title != null) {
                LargeTopAppBar(
                    title = { Text(title) },
                    navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(SonaraIcons.Back, "Back") } },
                    actions = actions,
                    scrollBehavior = behavior,
                )
            }
        },
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .then(if (LocalStyleExtras.current.nothing) Modifier.dotGrid() else Modifier)
                .padding(padding)
                .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun Modifier.dotGrid(): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val step = 32.dp.toPx()
        val radius = 1.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 4
            while (x < size.width) {
                drawCircle(color, radius, Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

private val HERO_HEIGHT = 176.dp
private val HERO_COLLAPSED_HEIGHT = 64.dp
private val HERO_TEXT = 72.dp
private const val HERO_COLLAPSED_SCALE = 0.36f

@Composable
fun HeroTitle(title: String, modifier: Modifier = Modifier) {
    val extras = LocalStyleExtras.current
    val dot = MaterialTheme.colorScheme.tertiary
    // Sized in dp: it is already far larger than any text setting, and must fit one line.
    val textSize = with(LocalDensity.current) { HERO_TEXT.toSp() }
    Text(
        title,
        modifier
            .drawBehind {
                if (extras.nothing) drawCircle(dot, 5.dp.toPx(), Offset(size.width + 12.dp.toPx(), size.height * 0.76f))
            }
            .semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        fontSize = textSize,
        lineHeight = textSize,
        fontWeight = extras.heroWeight,
        fontFamily = extras.heroFont,
        maxLines = 1,
        softWrap = false,
    )
}

/** Oversized title that shrinks into a normal bar as the page scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeroTopBar(title: String, behavior: TopAppBarScrollBehavior, actions: @Composable RowScope.() -> Unit) {
    val density = LocalDensity.current
    val state = behavior.state
    val limit = with(density) { (HERO_COLLAPSED_HEIGHT - HERO_HEIGHT).toPx() }
    SideEffect { if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit }
    val collapsed = (state.heightOffset / limit).coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .background(lerp(colors.surface, colors.surfaceContainer, collapsed))
            .statusBarsPadding()
            .height(HERO_HEIGHT + (HERO_COLLAPSED_HEIGHT - HERO_HEIGHT) * collapsed),
    ) {
        HeroTitle(
            title,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 14.dp - 2.dp * collapsed)
                // The full-size text is taller than the collapsed bar; without this it is cut before being scaled.
                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                .graphicsLayer {
                    val scale = 1 + (HERO_COLLAPSED_SCALE - 1) * collapsed
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 1f)
                },
        )
        Row(
            Modifier.align(Alignment.TopEnd).height(HERO_COLLAPSED_HEIGHT).padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
private fun IconLabel(icon: ImageVector?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
fun SectionCard(title: String, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) =
    SectionCard({ IconLabel(icon) { Text(cardTitle(title), style = MaterialTheme.typography.titleMedium) } }, content = content)

/** Card whose title line is also its switch, with a coloured light and [status] beside the switch. */
@Composable
fun SwitchCard(
    title: String,
    status: String,
    statusColor: Color,
    icon: ImageVector,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = SectionCard(
    header = {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconLabel(icon, Modifier.weight(1f)) {
                Text(cardTitle(title), style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlowingDot(statusColor)
                Text(status, style = MaterialTheme.typography.bodyLarge)
            }
            Switch(checked, onCheckedChange = null)
        }
    },
    spacing = 22.dp,
    content = content,
)

/** Card that folds down to its title line. [pinned] stays visible either way. */
@Composable
fun CollapsibleCard(
    title: String,
    icon: ImageVector,
    collapsed: Boolean,
    onCollapse: (Boolean) -> Unit,
    pinned: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = SectionCard(
    header = {
        val turn by animateFloatAsState(if (collapsed) 180f else 0f, label = "arrow")
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (collapsed) "Expand" else "Minimise", role = Role.Button) { onCollapse(!collapsed) }
                .semantics { stateDescription = if (collapsed) "Minimised" else "Expanded" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconLabel(icon, Modifier.weight(1f)) {
                Text(cardTitle(title), style = MaterialTheme.typography.titleMedium)
            }
            Icon(SonaraIcons.Collapse, contentDescription = null, Modifier.graphicsLayer { rotationZ = turn })
        }
    },
) {
    AnimatedVisibility(!collapsed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    pinned()
}

/** A small light. The words beside it carry the meaning, so it is not described. */
@Composable
private fun GlowingDot(color: Color) {
    Canvas(Modifier.size(8.dp)) {
        val glow = 12.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.6f), Color.Transparent), center, glow), glow)
        drawCircle(color)
    }
}

@Composable
private fun cardTitle(title: String) =
    if (LocalStyleExtras.current.nothing) title.uppercase(LocalConfiguration.current.locales[0]) else title

@Composable
private fun SectionCard(header: @Composable () -> Unit, spacing: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(spacing)) {
            header()
            content()
        }
    }
}

@Composable
fun SwitchRow(
    label: String,
    detail: String?,
    checked: Boolean,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

/** One-of-many choice that scrolls sideways instead of squeezing. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
fun formatted(value: Float, decimals: Int): String =
    String.format(LocalConfiguration.current.locales[0], "%.${decimals}f", value)

private const val MIDDLE_PULL = 0.04f

/**
 * Slider whose value can also be typed: tap the number. [logarithmic] suits frequencies and times, [centred] values that
 * go equally far up and down from zero.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValueSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    decimals: Int = 1,
    logarithmic: Boolean = false,
    icon: ImageVector? = null,
    centred: Boolean = false,
    onChange: (Float) -> Unit,
) {
    var typing by remember { mutableStateOf(false) }
    val text = "${if (centred && value > 0) "+" else ""}${formatted(value, decimals)}$unit"
    fun rounded(v: Float): Float {
        val scale = 10.0.pow(decimals)
        return (round(v * scale) / scale).toFloat().coerceIn(range)
    }
    val span = ln(range.endInclusive / range.start.coerceAtLeast(1e-6f))
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconLabel(icon, Modifier.weight(1f)) { Text(label) }
            TextButton({ typing = true }, Modifier.semantics { contentDescription = "$label, $text, type a value" }) {
                Text(text)
            }
        }
        val position = if (logarithmic) ln(value / range.start) / span else value
        val state = remember(range, logarithmic) { SliderState(position, trackRange = if (logarithmic) 0f..1f else range) }
        state.value = position
        Slider(
            state,
            onValueChange = {
                // The middle is hard to hit with a finger, so it pulls a little.
                val moved = if (centred && abs(it) < range.endInclusive * MIDDLE_PULL) 0f else it
                state.value = moved
                onChange(rounded(if (logarithmic) range.start * exp(moved * span) else moved))
            },
            track = { if (centred) SliderDefaults.CenteredTrack(it) else SliderDefaults.Track(it) },
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = text
            },
        )
    }
    if (typing) {
        NumberDialog(label, formatted(value, decimals), range, unit, { typing = false }) {
            onChange(rounded(it))
            typing = false
        }
    }
}

@Composable
private fun NumberDialog(
    label: String,
    initial: String,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val number = text.trim().replace(',', '.').replace('\u2212', '-').toFloatOrNull()?.takeIf { it in range }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            OutlinedTextField(
                text, { text = it },
                singleLine = true,
                isError = number == null,
                supportingText = { Text("${formatted(range.start, 1)} to ${formatted(range.endInclusive, 1)}$unit") },
                keyboardOptions = KeyboardOptions(
                    // Many number keyboards have no minus key.
                    keyboardType = if (range.start < 0) KeyboardType.Text else KeyboardType.Decimal,
                ),
            )
        },
        confirmButton = { TextButton({ number?.let(onConfirm) }, enabled = number != null) { Text("Set") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton({
                onDismiss()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
