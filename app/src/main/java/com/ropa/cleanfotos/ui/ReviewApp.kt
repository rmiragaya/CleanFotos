package com.ropa.cleanfotos.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ropa.cleanfotos.*
import com.ropa.cleanfotos.R
import com.ropa.cleanfotos.data.MediaLibrary

@Composable
fun ReviewApp(
    state: ReviewState,
    model: ReviewViewModel,
    asked: Boolean,
    requestAccess: () -> Unit,
    openSettings: () -> Unit,
    retry: () -> Unit,
) {
    var showAlbums by rememberSaveable { mutableStateOf(false) }
    var batchKeys by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let { text ->
            snackbar.showSnackbar(text)
            model.clearMessage()
        }
    }
    val deck = state.deck
    val partial = state.access == Access.SELECTED
    val openAlbums = { showAlbums = true }
    val openFolder = { model.showFolder(true) }
    val openReview = {
        if (deck != null && deck.marked.isEmpty() && deck.folder.isNotEmpty()) openFolder()
        else batchKeys = ArrayList(deck?.marked.orEmpty().take(MediaLibrary.MAX_TRASH_BATCH).map { it.key })
    }
    val closeReview = { batchKeys = null }
    val batch = remember(deck?.marked, batchKeys) {
        reviewedBatch(deck?.marked.orEmpty(), batchKeys.orEmpty())
    }
    LaunchedEffect(batch.isEmpty(), state.access, deck == null, state.working) {
        if (state.access == Access.NONE ||
            (deck != null && !state.working && batchKeys?.isNotEmpty() == true && batch.isEmpty())
        ) closeReview()
        if (state.access == Access.NONE) showAlbums = false
    }
    Box(Modifier.fillMaxSize()) {
        when {
            state.access == Access.NONE -> Welcome(asked, requestAccess, openSettings)
            state.loadFailed -> CenterMessage(
                "No pudimos leer las fotos",
                "Revisá los permisos y volvé a intentar.",
                "Reintentar", retry, "Abrir ajustes", openSettings,
            )
            state.moving -> {
                BackHandler { }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Moviendo fotos a CleanFotos…")
                }
            }
            deck == null || (state.folderOpen && state.working) -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            state.folderOpen -> FinishScreen(deck.folder, partial, { model.showFolder(false) }, retry)
            batchKeys != null -> {
                BackHandler { closeReview() }
                MarkedScreen(
                    batch, state.working, closeReview, model::unmark,
                    requestTrash = model::prepareTrash, requestMove = model::prepareMove,
                    totalMarked = deck.marked.size, folderSize = deck.folder.size,
                    openFolder = openFolder,
                )
            }
            deck.albums.isEmpty() && deck.folder.isEmpty() -> CenterMessage(
                if (partial) "Sin fotos seleccionadas" else "Sin fotos en el dispositivo",
                "Clean Fotos muestra las imágenes locales a las que tiene acceso.",
                if (partial) "Elegir más fotos" else "Actualizar",
                if (partial) requestAccess else retry, "Abrir ajustes", openSettings,
            )
            deck.current == null && deck.marked.isEmpty() && deck.folder.isNotEmpty() -> CenterMessage(
                "¡Todo revisado!",
                "Hay fotos en la carpeta CleanFotos. Revisalas en Google Fotos antes de enviarlas a la papelera.",
                "Ver CleanFotos (${deck.folder.size})", openFolder,
                "Álbumes y orden", openAlbums,
                if (deck.canUndo) model::undo else null,
            )
            deck.current == null -> CenterMessage(
                if (deck.filter.album == null) "¡Todo revisado!" else "¡Álbum revisado!",
                if (deck.marked.isNotEmpty()) "Tus fotos marcadas siguen en el celular hasta que confirmes."
                else "Ya viste todas las fotos disponibles en esta selección.",
                if (deck.marked.isNotEmpty()) "Revisar marcadas (${deck.marked.size})" else "Álbumes y orden",
                if (deck.marked.isNotEmpty()) openReview else openAlbums,
                if (deck.marked.isNotEmpty()) "Álbumes y orden" else "Actualizar fotos",
                if (deck.marked.isNotEmpty()) openAlbums else retry,
                if (deck.canUndo) model::undo else null,
            )
            else -> Viewer(
                deck, state.working, model::decide, model::undo, openAlbums, openReview, partial,
            )
        }
        if (state.working && !state.moving && deck != null && state.request == null && batchKeys != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().height(2.dp))
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 12.dp),
        )
    }

    if (showAlbums && deck != null) {
        AlbumSheet(
            deck, partial, { showAlbums = false }, model::changeFilter,
            requestAccess, openSettings, model::resetKept,
        )
    }
}

@Composable
internal fun Welcome(asked: Boolean, requestAccess: () -> Unit, settings: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF172A2B), Night, Night)),
        ).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.ic_clean_fotos), null, Modifier.size(174.dp))
            Text("Clean Fotos", fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.4).sp)
            Text(
                "Revisá tu galería, una foto a la vez.",
                Modifier.padding(top = 8.dp), color = Soft, fontSize = 17.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            GuideRow(Coral, Glyph.Trash, "Izquierda", "Marcar para revisar")
            Spacer(Modifier.height(14.dp))
            GuideRow(Mint, Glyph.Check, "Derecha", "Conservar en el celular")
            Spacer(Modifier.height(32.dp))
            Text(
                "Podés deshacer cada gesto. Al final elegís si preparar una carpeta para Google Fotos o usar la papelera del celular.",
                color = Soft, textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(22.dp))
            PrimaryButton(
                if (asked) "Volver a pedir acceso" else "Dar acceso a mis fotos",
                requestAccess, Modifier.fillMaxWidth(), icon = Glyph.Album,
            )
            if (asked) {
                TextButton(settings) { Text("Abrir permisos en Ajustes") }
            } else if (Build.VERSION.SDK_INT >= 34) {
                Text(
                    "Podés elegir solo algunas para empezar.", color = Soft, textAlign = TextAlign.Center,
                    fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Symbol(Glyph.Lock, tint = Mint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("Clean Fotos funciona sin Internet", color = Soft, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun GuideRow(color: Color, icon: Glyph, title: String, detail: String) {
    Row(Modifier.widthIn(max = 300.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background(color.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
            Symbol(icon, tint = color)
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = color, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(detail, color = Snow, fontSize = 15.sp)
        }
    }
}

@Composable
private fun CenterMessage(
    title: String, detail: String, action: String, onClick: () -> Unit,
    secondary: String, onSecondary: () -> Unit, undo: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.ic_clean_fotos), null, Modifier.size(124.dp))
            Text(title, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(detail, Modifier.padding(vertical = 16.dp), color = Soft, textAlign = TextAlign.Center)
            PrimaryButton(action, onClick, Modifier.fillMaxWidth())
            TextButton(onSecondary) { Text(secondary) }
            if (undo != null) TextButton(undo) { Text("Deshacer última decisión") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumSheet(
    deck: DeckState, partial: Boolean, close: () -> Unit, filter: (Filter) -> Unit,
    choose: () -> Unit, settings: () -> Unit, reset: () -> Unit,
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    fun select(value: Filter) {
        filter(value)
        close()
    }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Night,
    ) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            item {
                Text("Álbumes y orden", fontWeight = FontWeight.Bold, fontSize = 23.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(false, true).forEach { oldest ->
                        FilterChip(
                            selected = deck.filter.oldestFirst == oldest,
                            onClick = { select(deck.filter.copy(oldestFirst = oldest)) },
                            label = { Text(if (oldest) "Más antiguas" else "Más recientes") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Night),
                        )
                    }
                }
                if (partial) {
                    TextButton(onClick = { close(); choose() }) { Text("Cambiar selección de fotos") }
                }
                AlbumRow(
                    if (partial) "Todas las seleccionadas" else "Todas las fotos",
                    deck.albums.values.sum(), deck.filter.album == null,
                ) { select(deck.filter.copy(album = null)) }
            }
            items(deck.albums.keys.toList()) { album ->
                AlbumRow(album, deck.albums.getValue(album), deck.filter.album == album) {
                    select(deck.filter.copy(album = album))
                }
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Panel)
                Text("Tocá la foto para ocultar los controles. Usá dos dedos para ampliar.", color = Soft, fontSize = 14.sp)
                TextButton(onClick = { close(); settings() }) { Text("Permisos de la app") }
                if (deck.hasKept) {
                    TextButton(onClick = { confirm = true }) { Text("Volver a ver las conservadas") }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("¿Reiniciar la revisión?") },
            text = { Text("Volverán a aparecer las fotos conservadas de todos los álbumes. Las marcadas seguirán en la selección.") },
            confirmButton = { TextButton({ reset(); close() }) { Text("Reiniciar") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun AlbumRow(name: String, count: Int, active: Boolean, select: () -> Unit) {
    Surface(onClick = select, shape = RoundedCornerShape(12.dp), color = if (active) Panel else Night) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 55.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count.toString(), color = Soft)
            if (active) Symbol(Glyph.Check, "Álbum seleccionado", Mint, Modifier.padding(start = 10.dp).size(19.dp))
        }
    }
}
