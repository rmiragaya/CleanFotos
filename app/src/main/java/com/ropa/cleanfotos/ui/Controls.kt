package com.ropa.cleanfotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ropa.cleanfotos.Choice
import com.ropa.cleanfotos.DeckState

@Composable
fun BoxScope.ViewerControls(
    deck: DeckState,
    partial: Boolean,
    canDecide: Boolean,
    canUndo: Boolean,
    onChoice: (Choice) -> Unit,
    undo: () -> Unit,
    albums: () -> Unit,
    review: () -> Unit,
) {
    val photo = deck.current ?: return
    val shade = Color.Black.copy(alpha = .87f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 500.dp
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(shade, Color.Transparent)))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = if (compact) 12.dp else 44.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = albums, modifier = Modifier.weight(1f, fill = false), shape = CircleShape, color = Glass) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Symbol(Glyph.Album, tint = Mint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(
                            deck.filter.album ?: if (partial) "Selección" else "Todas las fotos",
                            Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = Snow, fontWeight = FontWeight.Medium, fontSize = 15.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Symbol(Glyph.Down, "Álbumes y orden", Snow, Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(onClick = review, shape = CircleShape, color = Glass) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val folder = deck.marked.isEmpty() && deck.folder.isNotEmpty()
                        if (folder) Symbol(Glyph.Folder, "Ver CleanFotos", Mint, Modifier.size(21.dp))
                        else Symbol(Glyph.Trash, "Revisar marcadas", Coral, Modifier.size(21.dp))
                        Spacer(Modifier.width(7.dp))
                        Text((if (folder) deck.folder.size else deck.marked.size).toString(), color = Snow, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (!compact) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { deck.reviewed.toFloat() / deck.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    trackColor = Color.White.copy(alpha = .24f), color = Mint, gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, shade, Color.Black)))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 22.dp).padding(top = if (compact) 10.dp else 52.dp, bottom = if (compact) 6.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.widthIn(max = 530.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (photo.favorite) {
                            Symbol(Glyph.Star, "Favorita protegida", Gold, Modifier.size(19.dp))
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(
                            formatDate(photo.taken), color = Snow, fontWeight = FontWeight.SemiBold,
                            fontSize = if (compact) 15.sp else 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!compact) {
                        Text(
                            "${photo.album}  ·  ${formatSize(photo.size)}",
                            color = Soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    "${deck.reviewed + 1} de ${deck.total}",
                    Modifier.padding(start = 10.dp), color = Snow, fontWeight = FontWeight.Medium, fontSize = 14.sp,
                )
            }
            Spacer(Modifier.height(if (compact) 6.dp else 20.dp))
            Row(
                modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
            ) {
                DecisionButton(
                    icon = if (photo.favorite) Glyph.Lock else Glyph.Trash,
                    text = if (photo.favorite) "Protegida" else "Marcar",
                    color = if (photo.favorite) Gold else Coral,
                    compact = compact, enabled = canDecide,
                ) { onChoice(Choice.MARK) }
                DecisionButton(Glyph.Undo, "Deshacer", Glass, compact, canUndo, undo)
                DecisionButton(Glyph.Check, "Conservar", Mint, compact, canDecide) { onChoice(Choice.KEEP) }
            }
        }
    }
}

@Composable
private fun DecisionButton(
    icon: Glyph,
    text: String,
    color: Color,
    compact: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val undo = icon == Glyph.Undo
    Surface(
        onClick = onClick, enabled = enabled, color = Color.Transparent, shape = RoundedCornerShape(24.dp),
        modifier = Modifier.alpha(if (enabled) 1f else .45f),
    ) {
        Column(Modifier.widthIn(min = 82.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(if (compact) 50.dp else if (undo) 54.dp else 68.dp).background(color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Symbol(
                    icon, description = if (compact) text else null, tint = if (undo) Snow else Night,
                    modifier = Modifier.size(if (compact || undo) 24.dp else 31.dp),
                )
            }
            if (!compact) Text(text, Modifier.padding(top = 7.dp), color = Snow, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
