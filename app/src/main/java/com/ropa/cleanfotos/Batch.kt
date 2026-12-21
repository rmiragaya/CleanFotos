package com.ropa.cleanfotos

internal enum class Destination { GOOGLE_PHOTOS_FOLDER, DEVICE_TRASH }

/** Only the frozen list that was shown in the confirmation can be acted upon. */
internal class Batch(val destination: Destination, photos: List<Photo>) {
    val items = photos.toList()

    fun problem(deck: DeckState): String? {
        val marked = deck.marked.toHashSet()
        if (items.isEmpty() || items.distinctBy { it.uri }.size != items.size ||
            items.any { it !in marked || it.favorite || it.inReviewFolder }
        ) return "La selección cambió. Revisá las fotos antes de confirmar."

        if (destination == Destination.DEVICE_TRASH) return null
        if (items.any { it.relativePath.isBlank() }) {
            return "No se pudo verificar la carpeta de origen de una foto."
        }
        val volumes = items.map { it.volume }.distinct()
        if (volumes.size != 1) return "Separá las fotos de la tarjeta SD y las del celular en dos tandas."
        val names = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
        deck.folder.filter { it.volume == volumes.first() }.forEach { names.add(it.name) }
        val conflict = items.firstOrNull { !names.add(it.name) }
        if (conflict != null) return "Nombre repetido: ${conflict.name}. Quitá esa foto de la tanda o cambiale el nombre."
        return null
    }

    private val Photo.volume get() = uri.substringAfter("content://media/").substringBefore('/')

    suspend fun complete(
        log: ReviewLog,
        moveApproved: suspend (List<Photo>) -> Set<String>,
    ): Int {
        val keys = items.map { it.key }
        val completed = when (destination) {
            // With createTrashRequest the system itself already performed the change.
            Destination.DEVICE_TRASH -> keys
            Destination.GOOGLE_PHOTOS_FOLDER -> keys.intersect(moveApproved(items))
        }
        if (completed.isNotEmpty()) log.forget(completed)
        return completed.size
    }
}
