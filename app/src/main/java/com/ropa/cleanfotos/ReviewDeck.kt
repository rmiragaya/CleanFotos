package com.ropa.cleanfotos

const val REVIEW_PATH = "Pictures/CleanFotos/"

data class Photo(
    val uri: String,
    val added: Long,
    val modified: Long,
    val taken: Long,
    val size: Long,
    val album: String,
    val name: String,
    val favorite: Boolean,
    val generation: Long = 0L,
    val relativePath: String = "",
) {
    // MediaStore can reuse an ID. Never inherit a selection based on the URI alone.
    val key = "$uri|$added|$modified|$taken|$size|$generation"
    val inReviewFolder get() = relativePath.trimEnd('/').equals(REVIEW_PATH.trimEnd('/'), ignoreCase = true)
}

enum class Choice { KEEP, MARK }

// The review grid can shrink, but removing a photo must never pull in an unseen one.
internal fun reviewedBatch(marked: List<Photo>, keys: List<String>): List<Photo> {
    if (keys.isEmpty()) return emptyList()
    val selected = keys.toHashSet()
    return marked.filter { it.key in selected }
}

interface ReviewLog {
    /** Oldest decision first. */
    fun read(): Map<String, Choice>
    fun record(key: String, choice: Choice)
    fun forget(keys: Collection<String>)
    fun forgetKept()
}

data class Filter(val album: String? = null, val oldestFirst: Boolean = false)

data class DeckState(
    val filter: Filter,
    val albums: Map<String, Int>,
    val total: Int,
    val remaining: Int,
    val current: Photo?,
    val next: Photo?,
    val marked: List<Photo>,
    val canUndo: Boolean,
    val hasKept: Boolean,
    val folder: List<Photo> = emptyList(),
) {
    val reviewed get() = total - remaining
}

/**
 * Single writer, owned by the ViewModel. Only [snapshot] leaves the worker thread.
 * A swipe commits one row and advances a queue, regardless of the size of the library.
 */
class ReviewDeck(
    photos: List<Photo>,
    private val log: ReviewLog,
    initialFilter: Filter = Filter(),
) {
    // Rebuild the folder from MediaStore on resume, even if the app was killed mid-move.
    private val split = photos.partition { it.inReviewFolder }
    private val folder = split.first
    private val reviewable = split.second
    private val albums = reviewable.groupingBy { it.album }.eachCount().toSortedMap()
    private val visible = reviewable.associateBy { it.key }
    private val decisions = linkedMapOf<String, Choice>()
    private val pending = ArrayDeque<Photo>()
    private val history = ArrayDeque<Photo>()
    private val marked = linkedMapOf<String, Photo>()
    private var filter = initialFilter.takeIf { it.album == null || it.album in albums }
        ?: initialFilter.copy(album = null)

    init {
        val protected = mutableListOf<String>()
        for ((key, choice) in log.read()) {
            // Partial permissions may hide photos temporarily. Keep their decisions private.
            val photo = visible[key] ?: continue
            if (choice == Choice.MARK && photo.favorite) {
                protected.add(key)
                continue
            }
            decisions[key] = choice
            if (choice == Choice.MARK) marked[key] = photo
        }
        if (protected.isNotEmpty()) log.forget(protected)
        filterBy(filter)
    }

    fun filterBy(value: Filter) {
        require(value.album == null || value.album in albums)
        filter = value
        pending.clear()
        history.clear()
        val ordered = if (value.oldestFirst) reviewable.asReversed() else reviewable
        for (photo in ordered) {
            if (matches(photo) && photo.key !in decisions) pending.addLast(photo)
        }
        for (key in decisions.keys) {
            val photo = visible.getValue(key)
            if (matches(photo)) history.addLast(photo)
        }
    }

    private fun matches(photo: Photo) = filter.album == null || photo.album == filter.album

    fun decide(key: String, choice: Choice): Boolean {
        val photo = pending.firstOrNull() ?: return false
        if (key != photo.key || (photo.favorite && choice == Choice.MARK)) return false
        log.record(key, choice)
        decisions[key] = choice
        if (choice == Choice.MARK) marked[key] = photo
        pending.removeFirst()
        history.addLast(photo)
        return true
    }

    fun undo() {
        val photo = history.lastOrNull() ?: return
        log.forget(listOf(photo.key))
        history.removeLast()
        decisions.remove(photo.key)
        marked.remove(photo.key)
        pending.addFirst(photo)
    }

    fun unmark(key: String) {
        val photo = marked[key] ?: return
        log.forget(listOf(key))
        decisions.remove(key)
        marked.remove(key)
        if (matches(photo)) {
            history.remove(photo)
            pending.addFirst(photo)
        }
    }

    fun resetKept() {
        log.forgetKept()
        decisions.entries.removeAll { it.value == Choice.KEEP }
        filterBy(filter)
    }

    fun snapshot() = DeckState(
        filter = filter,
        albums = albums,
        total = pending.size + history.size,
        remaining = pending.size,
        current = pending.firstOrNull(),
        next = pending.getOrNull(1),
        marked = marked.values.toList(),
        canUndo = history.isNotEmpty(),
        hasKept = decisions.size > marked.size,
        folder = folder,
    )
}
