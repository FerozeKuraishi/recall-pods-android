package app.recall.pods.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.recall.pods.R
import coil3.compose.AsyncImage

// ---- brand ------------------------------------------------------------------------------------

/** The Recall mark from the desktop app: a rounded tile with two open rings and a dot. */
@Composable
fun BrandMark(size: Dp = 34.dp) {
    val c = Recall.colors
    val rings = remember { PathParser().parsePathString("M25 12a10 10 0 1 0 3 13M21 12a6 6 0 1 0 4 9").toPath() }
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 40f
        drawRoundRect(c.accent, cornerRadius = CornerRadius(12f * k))
        scale(k, pivot = Offset.Zero) {
            drawPath(rings, c.onAccent, style = Stroke(width = 2f, cap = StrokeCap.Round))
            drawCircle(c.onAccent, radius = 2f, center = Offset(21f, 19f))
        }
    }
}

@Composable
fun BrandHeader(modifier: Modifier = Modifier, page: String? = null, trailing: @Composable () -> Unit = {}) {
    val c = Recall.colors
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandMark(34.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("Recall", fontFamily = Serif, fontSize = 27.sp, lineHeight = 28.sp, letterSpacing = (-0.8).sp, color = c.text)
            // Names the page when its label is too wide for the navigation bar.
            if (page != null) Text(page, style = MaterialTheme.typography.titleSmall, color = c.accent, modifier = Modifier.semantics { heading() })
            else Text("Pods · the latest, on this phone.", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = c.muted)
        }
        trailing()
    }
}

// ---- type -------------------------------------------------------------------------------------

/** Small spaced capitals above a heading, optionally with the accent dot. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = Recall.colors.muted, dot: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (dot) { Box(Modifier.size(5.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(8.dp)) }
        Text(text.uppercase(), color = color, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp)
    }
}

/** A serif heading whose second part is italic and green, as in "Good ideas deserve *a second listen.*" */
@Composable
fun AccentTitle(plain: String, accent: String? = null, size: Int = 34, modifier: Modifier = Modifier) {
    val c = Recall.colors
    Text(
        buildAnnotatedString {
            append(plain)
            if (accent != null) { append("\n"); withStyle(SpanStyle(color = c.accent, fontStyle = FontStyle.Italic)) { append(accent) } }
        },
        modifier = modifier, fontFamily = Serif, fontSize = size.sp, lineHeight = (size * 1.12).sp,
        letterSpacing = (-size / 28f).sp, color = c.text,
    )
}

@Composable
fun PageHeading(eyebrow: String, plain: String, accent: String? = null, body: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 18.dp)) {
        Eyebrow(eyebrow)
        Spacer(Modifier.height(10.dp))
        AccentTitle(plain, accent)
        if (body != null) {
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Recall.colors.muted)
        }
    }
}

// ---- surfaces ---------------------------------------------------------------------------------

/** Bordered panel. `hero` uses the green-grey wash of the web app's hero and player panel. */
@Composable
fun RecallCard(
    modifier: Modifier = Modifier, hero: Boolean = false, padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Recall.colors
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp), color = if (hero) c.hero else c.surface, border = BorderStroke(1.dp, c.border)) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    val c = Recall.colors
    Column(
        modifier.fillMaxWidth().padding(20.dp).dashedBorder(c.border, 8.dp).padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = c.text)
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    drawRoundRect(
        color, cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
    )
}

/** The horizontal stats row: big serif numbers with a small caption, separated by hairlines. */
@Composable
fun StatStrip(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val c = Recall.colors
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
        stats.forEachIndexed { i, (value, label) ->
            if (i > 0) Box(Modifier.width(1.dp).height(52.dp).background(c.border))
            Column(Modifier.weight(1f).padding(start = if (i == 0) 0.dp else 14.dp, end = 6.dp)) {
                Text(value, fontFamily = Serif, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, color = c.text, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = c.muted)
            }
        }
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Recall.colors.border))

@Composable
fun SectionHeading(eyebrow: String, title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 26.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Eyebrow(eyebrow, color = Recall.colors.muted)
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Recall.colors.text)
        }
        trailing()
    }
}

// ---- buttons ----------------------------------------------------------------------------------

/** The way back at the top of a page, with a full-size touch target. */
@Composable
fun BackLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Recall.colors
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClick).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp), tint = c.muted)
        Spacer(Modifier.width(8.dp)); Text(text, fontSize = 12.sp, color = c.muted)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, trailingIcon: ImageVector? = null) {
    val c = Recall.colors
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
        if (trailingIcon != null) { Spacer(Modifier.width(8.dp)); Icon(trailingIcon, null, Modifier.size(17.dp)) }
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = Recall.colors.text) {
    val c = Recall.colors
    OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surface, contentColor = color),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
    }
}

/** Little rounded tag: "On phone", "Kept", "Played". */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, strong: Boolean = false, icon: ImageVector? = null) {
    val c = Recall.colors
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (strong) c.accentSoft else Color.Transparent)
            .border(1.dp, if (strong) Color.Transparent else c.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(11.dp), tint = if (strong) c.accent else c.muted)
        Text(text, fontSize = 10.sp, lineHeight = 14.sp, color = if (strong) c.accent else c.muted, fontWeight = FontWeight.Medium)
    }
}

// ---- artwork ----------------------------------------------------------------------------------

private val SMALL_WORDS = setOf("a", "an", "the", "of", "and", "&", "in", "on", "for", "to", "with")

/** "A Brief History of Mathematics" -> "BH", "30 Animals That Made Us Smarter" -> "3A". */
fun initials(title: String): String {
    val words = title.split(Regex("[\\s\\-:,|]+")).filter { it.isNotBlank() }
    val main = words.filter { it.lowercase() !in SMALL_WORDS }.ifEmpty { words }
    return main.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "R" }
}

@Composable
fun ShowArt(url: String?, title: String, size: Dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp)) =
    ShowArtBox(url, title, modifier.size(size), shape)

/** Same as [ShowArt] but sized by the caller's modifier (e.g. full-width grid tiles). */
@Composable
fun ShowArtBox(url: String?, title: String, modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    val (bg, ink) = Recall.tone(title)
    BoxWithConstraints(modifier.clip(shape).background(bg)) {
        val size = minOf(maxWidth, maxHeight)
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension * 0.55f
            val center = Offset(this.size.width * 0.92f, this.size.height * 0.62f)
            for (i in 0..2) drawCircle(ink.copy(alpha = 0.18f), radius = r + i * r * 0.16f, center = center, style = Stroke(1f))
        }
        // Sized from the tile, not the text setting, so the letters always fit.
        val density = LocalDensity.current
        val initialsSize = with(density) { (size * 0.42f).toSp() }
        val lineHeight = with(density) { (size * 0.44f).toSp() }
        val spacing = with(density) { (size / -40f).toSp() }
        Text(
            initials(title), color = ink, fontFamily = Serif, fontStyle = FontStyle.Italic,
            fontSize = initialsSize, lineHeight = lineHeight, letterSpacing = spacing,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = size * 0.12f)
                .clearAndSetSemantics {},
            maxLines = 1, softWrap = false
        )
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/**
 * Closes the keyboard once a dialog with a text field has gone. While the dialog is open its own window holds the
 * keyboard, and Android then moves focus back to the screen's field, so this waits until the screen has focus again.
 */
@Composable
internal fun CloseKeyboardAfterDialog(open: Boolean) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    var wasOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open, windowFocused) {
        if (open) wasOpen = true
        else if (wasOpen && windowFocused) {
            withFrameNanos { }
            focus.clearFocus()
            keyboard?.hide()
            wasOpen = false
        }
    }
}
