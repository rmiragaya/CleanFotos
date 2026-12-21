package com.ropa.cleanfotos.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ropa.cleanfotos.Photo

@Composable
internal fun MarkedScreen(
    batch: List<Photo>,
    working: Boolean,
    close: () -> Unit,
    unmark: (String) -> Unit,
    requestTrash: (List<Photo>) -> Unit,
    requestMove: (List<Photo>) -> Unit,
    totalMarked: Int = batch.size,
    folderSize: Int = 0,
    openFolder: () -> Unit = {},
) {
    var inspecting by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmMove by remember(batch) { mutableStateOf(false) }
    if (confirmMove && !working) {
        AlertDialog(
            onDismissRequest = { confirmMove = false },
            title = { Text("¿Mover a CleanFotos?") },
            text = {
                val target = if (batch.size == 1) "1 foto" else "${batch.size} fotos"
                Text(
                    "Vas a mover $target de sus álbumes a Pictures/CleanFotos. Después elegís qué borrar en Google Fotos." +
                        "\n\nSi la carpeta tiene copia de seguridad, Google puede subir fotos que antes solo estaban en tu celular.",
                )
            },
            confirmButton = {
                TextButton({
                    confirmMove = false
                    requestMove(batch)
                }) { Text("Mover fotos") }
            },
            dismissButton = { TextButton({ confirmMove = false }) { Text("Cancelar") } },
        )
    }
    val photo = batch.firstOrNull { it.key == inspecting }
    if (photo != null) {
        BackHandler { inspecting = null }
        InspectPhoto(photo, working, { inspecting = null }) {
            unmark(photo.key)
            inspecting = null
        }
        return
    }
    val more = totalMarked > batch.size
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.Back, "Volver", close)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Marcadas ($totalMarked)", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Todos los álbumes · ${formatSize(batch.sumOf { it.size })}", fontSize = 14.sp, color = Soft)
            }
        }
        if (batch.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Todavía no marcaste fotos.\nDeslizá hacia la izquierda para agregarlas acá.",
                    color = Soft, textAlign = TextAlign.Center,
                )
            }
            PrimaryButton("Volver a las fotos", close, Modifier.fillMaxWidth().padding(vertical = 14.dp))
            return
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (folderSize > 0) {
                        TextButton(openFolder, enabled = !working) {
                            Symbol(Glyph.Folder, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ver carpeta CleanFotos ($folderSize)")
                        }
                    }
                    Text(
                        if (more) "Esta tanda incluye ${batch.size} de $totalMarked fotos. El resto queda para otra revisión."
                        else "Tocá una foto para verla en grande o la cruz para quitarla.",
                        fontSize = 14.sp, lineHeight = 19.sp, color = Soft, modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            items(batch, key = { it.key }) { item ->
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Panel)
                        .clickable(enabled = !working) { inspecting = item.key },
                ) {
                    Symbol(Glyph.Album, tint = Soft, modifier = Modifier.align(Alignment.Center).size(24.dp))
                    AsyncImage(
                        model = photoRequest(item), contentDescription = "Ampliar ${item.name}",
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                    RoundButton(
                        Glyph.Close, "Quitar ${item.name}", { unmark(item.key) },
                        Modifier.align(Alignment.TopEnd).padding(3.dp), enabled = !working,
                    )
                }
            }
        }
        PrimaryButton(
            "Preparar para Google Fotos (${batch.size})",
            onClick = { confirmMove = true }, icon = Glyph.Folder, enabled = !working,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        TextButton(
            onClick = { requestTrash(batch) }, enabled = !working,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Symbol(Glyph.Trash, tint = Coral, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("Usar solo la papelera del celular", color = Coral)
        }
    }
}

@Composable
private fun InspectPhoto(photo: Photo, working: Boolean, close: () -> Unit, unmark: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.Back, "Volver a marcadas", close)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(photo.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatDate(photo.taken)} · ${formatSize(photo.size)}", fontSize = 14.sp, color = Soft)
            }
        }
        AsyncImage(
            model = photoRequest(photo), contentDescription = photo.name, contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        TextButton(
            onClick = { openInPhotos(context, photo) }, modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text("Abrir en Google Fotos") }
        PrimaryButton(
            "Quitar de marcadas", unmark, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            icon = Glyph.Undo, enabled = !working,
        )
    }
}

private fun openInPhotos(context: Context, photo: Photo) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(photo.uri), "image/*")
        .setPackage("com.google.android.apps.photos")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No se encontró Google Fotos en el celular.", Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "No se pudo abrir la foto. Revisá los permisos.", Toast.LENGTH_LONG).show()
    }
}
