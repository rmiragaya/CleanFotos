package com.ropa.cleanfotos

import android.app.Application
import android.content.Context
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ropa.cleanfotos.data.LocalReviewLog
import com.ropa.cleanfotos.data.MediaLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Access { NONE, SELECTED, ALL }

data class ReviewState(
    val access: Access? = null,
    val deck: DeckState? = null,
    val working: Boolean = false,
    val loadFailed: Boolean = false,
    val message: String? = null,
    val request: IntentSender? = null,
    val folderOpen: Boolean = false,
    val moving: Boolean = false,
)

class ReviewViewModel(app: Application) : AndroidViewModel(app) {
    private val library = MediaLibrary(app)
    private val log = LocalReviewLog(app)
    private val preferences = app.getSharedPreferences("review_settings", Context.MODE_PRIVATE)
    private var deck: ReviewDeck? = null
    private val ui = MutableStateFlow(ReviewState())
    val state = ui.asStateFlow()

    private var busy = false
    private var refreshPending = false
    // Keep the exact consent target across rotation. Never replay a move after process death.
    private var awaitingConsent: Batch? = null

    // The user may revoke access or change the partial selection while we're in Settings.
    fun resume(access: Access) {
        val changed = ui.value.access != access
        val hideOldPhotos = changed || access == Access.SELECTED
        ui.value = ui.value.copy(access = access, deck = if (hideOldPhotos) null else ui.value.deck)
        if (busy) {
            refreshPending = true
        } else if (awaitingConsent == null) {
            refresh()
        }
    }

    private fun refresh() {
        if (ui.value.access == Access.NONE) {
            deck = null
            ui.value = ReviewState(access = Access.NONE)
            return
        }
        runExclusive(loading = true) {
            val filter = Filter(
                preferences.getString("album", null),
                preferences.getBoolean("oldest", false),
            )
            val photos = library.read()
            deck = ReviewDeck(photos, log, filter)
        }
    }

    fun decide(photo: Photo, choice: Choice) {
        if (photo.favorite && choice == Choice.MARK) {
            notify("Esta foto está en favoritas. Podés conservarla o quitarle la estrella en tu galería.")
            return
        }
        runExclusive { deck?.decide(photo.key, choice) }
    }

    fun undo() = runExclusive { deck?.undo() }
    fun unmark(key: String) = runExclusive { deck?.unmark(key) }
    fun changeFilter(filter: Filter) = runExclusive {
        deck?.filterBy(filter)
        preferences.edit().putString("album", filter.album)
            .putBoolean("oldest", filter.oldestFirst).apply()
    }
    fun resetKept() = runExclusive { deck?.resetKept() }

    fun showFolder(open: Boolean) {
        ui.value = ui.value.copy(folderOpen = open)
    }

    fun prepareTrash(photos: List<Photo>) = prepare(Batch(Destination.DEVICE_TRASH, photos))
    fun prepareMove(photos: List<Photo>) = prepare(Batch(Destination.GOOGLE_PHOTOS_FOLDER, photos))

    private fun prepare(batch: Batch) {
        if (busy || ui.value.working) return
        val snapshot = ui.value.deck ?: return
        batch.problem(snapshot)?.let {
            notify(it)
            return
        }
        busy = true
        ui.value = ui.value.copy(working = true)
        viewModelScope.launch {
            try {
                val sender = when (batch.destination) {
                    Destination.DEVICE_TRASH -> library.prepareTrash(batch.items)
                    Destination.GOOGLE_PHOTOS_FOLDER -> library.prepareMove(batch.items)
                }
                if (sender == null || refreshPending) {
                    notify("Revisá la selección. Alguna foto cambió o ya existe un archivo con ese nombre.")
                    refreshPending = true
                } else {
                    awaitingConsent = batch
                    ui.value = ui.value.copy(request = sender)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notify("No se pudo pedir permiso a Android. Revisá el acceso a tus fotos.")
                refreshPending = true
            } finally {
                finishWork()
            }
        }
    }

    fun consumeRequest() {
        ui.value = ui.value.copy(request = null)
    }

    fun consentResult(approved: Boolean, failedToLaunch: Boolean = false) {
        val batch = awaitingConsent
        awaitingConsent = null
        ui.value = ui.value.copy(request = null, working = false)
        if (!approved || batch == null) {
            notify(when {
                failedToLaunch -> "No se pudo abrir la confirmación de Android."
                batch == null -> "La sesión se reinició. Revisá las fotos pendientes."
                else -> "Cancelado. Se conserva la selección."
            })
            if (ui.value.access != null) refresh()
            return
        }

        val moving = batch.destination == Destination.GOOGLE_PHOTOS_FOLDER
        ui.value = ui.value.copy(moving = moving)
        refreshPending = true
        runExclusive {
            val count = batch.complete(log, library::moveApproved)
            withContext(Dispatchers.Main.immediate) {
                if (moving && count > 0) showFolder(true)
                notify(when {
                    !moving -> if (count == 1) "Foto en la papelera local" else "Fotos en la papelera local"
                    count == 0 -> "No se pudo verificar el traslado. Revisá la carpeta y las marcadas."
                    count < batch.items.size -> "Se movieron $count de ${batch.items.size}. Revisá las marcadas restantes."
                    count == 1 -> "Se movió 1 foto a CleanFotos."
                    else -> "Se movieron $count fotos a CleanFotos."
                })
            }
        }
    }

    fun clearMessage() = notify(null)
    private fun notify(text: String?) {
        ui.value = ui.value.copy(message = text)
    }

    // SQLite and queue mutations share one writer. Repeated taps while committing are ignored.
    private fun runExclusive(loading: Boolean = false, operation: suspend () -> Unit) {
        if (busy || ui.value.working) return
        busy = true
        ui.value = ui.value.copy(working = true, loadFailed = false)
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) {
                    operation()
                    deck?.snapshot()
                }
                if (!refreshPending) {
                    ui.value = ui.value.copy(deck = snapshot)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (loading) {
                    deck = null
                    ui.value = ui.value.copy(deck = null, loadFailed = true)
                } else {
                    notify(if (ui.value.moving) "No se pudo completar el traslado. Revisá la carpeta y las marcadas."
                        else "No se pudo guardar el cambio. Probá de nuevo.")
                }
            } finally {
                finishWork()
            }
        }
    }

    private fun finishWork() {
        busy = false
        if (awaitingConsent != null) return
        ui.value = ui.value.copy(working = false, moving = false)
        if (refreshPending) {
            refreshPending = false
            refresh()
        }
    }

    override fun onCleared() {
        log.close()
    }

}
