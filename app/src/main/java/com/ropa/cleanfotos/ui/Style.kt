package com.ropa.cleanfotos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Night = Color(0xFF0C1118)
val Panel = Color(0xFF1B232E)
val Mint = Color(0xFF8AF5CF)
val Coral = Color(0xFFFF927F)
val Soft = Color(0xFFBCC6D3)
val Snow = Color(0xFFF6F9FE)
val Gold = Color(0xFFFFDA85)
val Glass = Color(0xCC151B24)

@Composable
fun CleanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Night, onBackground = Snow,
            surface = Night, onSurface = Snow,
            surfaceContainer = Panel, surfaceContainerHigh = Panel,
            primary = Mint, onPrimary = Night, secondary = Coral,
            onSurfaceVariant = Soft, error = Coral,
        ),
        content = { Surface(Modifier.fillMaxSize(), content = content) },
    )
}

enum class Glyph(val path: String) {
    Folder("M2 7V5Q2 3 4 3H9L12 6H20Q22 6 22 8V18Q22 20 20 20H4Q2 20 2 18V7ZM2 10H22"),
    Check("M4 12.5L9.2 17.7L20.3 6.6"),
    Undo("M8 4L3 9L8 14M3.5 9H14.5A6 6 0 0 1 14.5 21H10"),
    Trash("M3 6H21M9 6V4Q9 3 10 3H14Q15 3 15 4V6M5.5 6L6.5 19Q6.6 21 8.6 21H15.4Q17.4 21 17.5 19L18.5 6M10 10L10.3 17M14 10L13.7 17"),
    Star("M12 2L15 8.6L22 9.3L16.8 14.1L18.2 21.1L12 17.6L5.8 21.1L7.2 14.1L2 9.3L9 8.6Z"),
    Back("M20 12H4M11 5L4 12L11 19"),
    Down("M6 9L12 15L18 9"),
    Album("M6 3H18Q21 3 21 6V18Q21 21 18 21H6Q3 21 3 18V6Q3 3 6 3ZM3 17L8 12L11 15L16 10L21 15M8 7A1 1 0 1 0 8 9A1 1 0 1 0 8 7"),
    Close("M6 6L18 18M6 18L18 6"),
    Lock("M7.5 10V7A4.5 4.5 0 0 1 16.5 7V10M6.5 10H17.5Q19.5 10 19.5 12V19Q19.5 21 17.5 21H6.5Q4.5 21 4.5 19V12Q4.5 10 6.5 10ZM12 14V17"),
}

@Composable
fun Symbol(
    icon: Glyph,
    description: String? = null,
    tint: Color = LocalContentColor.current,
    modifier: Modifier = Modifier.size(24.dp),
) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(
                width = if (icon == Glyph.Check) 2.5f else 1.85f,
                cap = StrokeCap.Round, join = StrokeJoin.Round,
            ))
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Mint,
    icon: Glyph? = null,
    enabled: Boolean = true,
) {
    Button(
        onClick, modifier.heightIn(min = 56.dp), enabled,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Night),
    ) {
        if (icon != null) {
            Symbol(icon, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundButton(
    icon: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick, modifier.size(48.dp), enabled = enabled, color = Glass, shape = CircleShape,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Symbol(icon, description, if (enabled) Snow else Soft.copy(alpha = 0.38f))
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-AR"))
fun formatDate(millis: Long): String =
    if (millis > 0L) dateFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    else "Sin fecha"

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1e9)
    bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1e6)
    else -> "${maxOf(1, bytes / 1_000L)} kB"
}
