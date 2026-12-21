package com.ropa.cleanfotos.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ropa.cleanfotos.Photo

@Composable
internal fun FinishScreen(
    photos: List<Photo>,
    partial: Boolean,
    close: () -> Unit,
    refresh: () -> Unit,
) {
    val context = LocalContext.current
    var previewKey by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(onBack = close)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = 740.dp).fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Glyph.Back, "Volver", close)
            Text(
                "CleanFotos", Modifier.weight(1f).padding(start = 12.dp),
                fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = refresh) { Text("Actualizar") }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(102.dp),
            modifier = Modifier.widthIn(max = 740.dp).fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (partial) {
                        Text(
                            "Acceso parcial. Google Fotos puede mostrar más fotos en esta carpeta.",
                            color = Gold, fontSize = 14.sp, lineHeight = 20.sp,
                        )
                    }
                    if (photos.isNotEmpty()) {
                        Instructions()
                        Text(
                            if (photos.size == 1) "1 foto visible" else "${photos.size} fotos visibles",
                            fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                        )
                        Text(
                            "La carpeta puede incluir fotos de otras tandas. Tocá una miniatura para ampliarla.",
                            color = Soft, fontSize = 14.sp, lineHeight = 20.sp,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    } else {
                        Text("Sin fotos visibles en esta carpeta", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Text("Podés revisar la biblioteca y la papelera en Google Fotos.", color = Soft)
                    }
                }
            }
            items(photos, key = { it.key }) { photo ->
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Panel)
                        .clickable { previewKey = photo.key },
                    contentAlignment = Alignment.Center,
                ) {
                    Symbol(Glyph.Album, tint = Soft)
                    AsyncImage(
                        photoRequest(photo), "Ampliar ${photo.name}",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    )
                }
            }
        }

        PrimaryButton(
            "Abrir Google Fotos", { launchPhotos(context) },
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(vertical = 12.dp),
            icon = Glyph.Album,
        )
    }

    previewKey?.let { key ->
        photos.firstOrNull { it.key == key }?.let { photo ->
            FolderPreview(photo) { previewKey = null }
        }
    }
}

@Composable
private fun Instructions() {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Terminá en Google Fotos", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Step("1", "Entrá a Colecciones → En este dispositivo → CleanFotos.")
        Step("2", "Revisá la cuenta y toda la carpeta. Activá su copia de seguridad si hace falta y esperá a que termine.")
        Step("3", "Revisá la carpeta, seleccioná solo las fotos que quieras borrar y elegí Mover a la papelera.")
        Text(
            "«Borrar del dispositivo» deja la copia en la nube.",
            color = Gold, fontSize = 14.sp, lineHeight = 20.sp,
        )
    }
}

@Composable
private fun Step(number: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(24.dp).background(Mint.copy(alpha = .13f), CircleShape), contentAlignment = Alignment.Center) {
            Text(number, color = Mint, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Text(detail, color = Snow, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun FolderPreview(photo: Photo, close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Glyph.Close, "Cerrar vista previa", close)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(photo.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${formatDate(photo.taken)} · ${formatSize(photo.size)}", color = Soft, fontSize = 14.sp)
                }
            }
            AsyncImage(
                photoRequest(photo), photo.name, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

private fun launchPhotos(context: Context) {
    val error = try {
        val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
        if (intent != null) {
            context.startActivity(intent)
            return
        }
        "No se encontró Google Fotos. Verificá que esté instalada y habilitada."
    } catch (_: ActivityNotFoundException) {
        "No se encontró Google Fotos en este celular."
    } catch (_: SecurityException) {
        "No se pudo iniciar Google Fotos. Abrila desde tu pantalla de inicio."
    }
    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
}
