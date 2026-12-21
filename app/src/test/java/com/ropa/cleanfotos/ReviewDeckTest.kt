package com.ropa.cleanfotos

import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewDeckTest {
    private val newest = photo(3, "Camera")
    private val middle = photo(2, "Screenshots")
    private val oldest = photo(1, "Camera")
    private val photos = listOf(newest, middle, oldest)
    private val log = MemoryLog()

    @Test
    fun folderIsSeparateFromSwipeQueueAndSurvivesExternalChanges() {
        val moved = newest.copy(album = "CleanFotos", relativePath = REVIEW_PATH)
        val other = middle.copy(album = "CleanFotos", relativePath = "DCIM/CleanFotos/")
        val nested = oldest.copy(relativePath = "Pictures/CleanFotos/private/")
        log.record(moved.key, Choice.MARK)
        val first = ReviewDeck(listOf(moved, other, nested), log).snapshot()
        assertEquals(listOf(moved), first.folder)
        assertTrue(first.marked.isEmpty())
        assertEquals(2, first.remaining)
        assertEquals(other, first.current)
        assertEquals(nested, first.next)
        val onlyFolder = ReviewDeck(listOf(moved), log).snapshot()
        assertNull(onlyFolder.current)
        assertEquals(1, onlyFolder.folder.size)
        assertTrue(ReviewDeck(listOf(other), log).snapshot().folder.isEmpty())
    }

    @Test
    fun selectionRejectsDuplicateFileNamesAndUnreviewedItems() {
        val source = newest.copy(relativePath = "DCIM/Camera/")
        val collision = middle.copy(relativePath = "Pictures/Messaging/", name = source.name.uppercase())
        val deck = ReviewDeck(listOf(source, collision), log)
        val move = Batch(Destination.GOOGLE_PHOTOS_FOLDER, listOf(source))
        assertTrue(move.problem(deck.snapshot()) != null)
        deck.decide(source.key, Choice.MARK)
        assertNull(move.problem(deck.snapshot()))
        deck.decide(collision.key, Choice.MARK)
        val both = Batch(Destination.GOOGLE_PHOTOS_FOLDER, listOf(source, collision))
        assertTrue(both.problem(deck.snapshot()) != null)
        val staged = collision.copy(relativePath = REVIEW_PATH)
        val refreshed = ReviewDeck(listOf(source, staged), log).snapshot()
        assertTrue(move.problem(refreshed) != null)
        assertNull(Batch(Destination.DEVICE_TRASH, listOf(source)).problem(refreshed))
    }

    @Test
    fun onlyVerifiedMovesRemoveRecordsAndUnrelatedDecisionsAreProtected() = runTest {
        val deck = ReviewDeck(photos, log)
        photos.forEach { deck.decide(it.key, Choice.MARK) }
        val batch = Batch(Destination.GOOGLE_PHOTOS_FOLDER, photos.take(2))
        val completed = batch.complete(log) { approved ->
            assertEquals(photos.take(2), approved)
            setOf(newest.key, oldest.key)
        }
        assertEquals(1, completed)
        assertEquals(listOf(middle.key, oldest.key), log.read().keys.toList())
    }

    @Test
    fun failedFolderTransferKeepsAllMarksForRetry() = runTest {
        log.record(newest.key, Choice.MARK)
        val batch = Batch(Destination.GOOGLE_PHOTOS_FOLDER, listOf(newest))
        assertEquals(0, batch.complete(log) { emptySet() })
        assertEquals(Choice.MARK, log.read()[newest.key])
    }

    @Test
    fun approvedDeviceTrashNeverRelocatesFiles() = runTest {
        log.record(newest.key, Choice.MARK)
        val batch = Batch(Destination.DEVICE_TRASH, listOf(newest))
        assertEquals(1, batch.complete(log) { error("Unexpected move") })
        assertTrue(log.read().isEmpty())
    }

    @Test
    fun removingAnItemCannotSilentlyExpandTheReviewedBatch() {
        val marked = (1..201).map { photo(it.toLong(), "Camera") }
        val original = marked.take(200).map { it.key }
        val remaining = reviewedBatch(marked.drop(1), original)
        assertEquals(marked.subList(1, 200), remaining)
        assertFalse(marked.last() in remaining)
        assertTrue(reviewedBatch(marked.takeLast(1), original).isEmpty())
    }

    @Test
    fun staleOrRepeatedSwipesCannotDecideTheNextPhoto() {
        val deck = ReviewDeck(photos, log)
        assertFalse(deck.decide(middle.key, Choice.MARK))
        assertTrue(deck.decide(newest.key, Choice.KEEP))
        assertFalse(deck.decide(newest.key, Choice.MARK))

        val state = deck.snapshot()
        assertEquals(middle, state.current)
        assertEquals(oldest, state.next)
        assertEquals(1, state.reviewed)
        assertEquals(mapOf(newest.key to Choice.KEEP), log.read())
    }

    @Test
    fun newlyFavoritedPhotoLosesItsPreviousMarkAndCannotBeMarkedAgain() {
        log.record(newest.key, Choice.MARK)
        val favorite = newest.copy(favorite = true)
        val deck = ReviewDeck(listOf(favorite), log)
        assertTrue(deck.snapshot().marked.isEmpty())
        assertTrue(log.read().isEmpty())
        assertFalse(deck.decide(favorite.key, Choice.MARK))
        assertEquals(favorite, deck.snapshot().current)
        assertTrue(deck.decide(favorite.key, Choice.KEEP))
        assertNull(deck.snapshot().current)
        assertFalse(deck.decide(favorite.key, Choice.KEEP))
    }

    @Test
    fun reloadedDeckUndoesInDecisionOrderEvenWhenSortOrderChanges() {
        val first = ReviewDeck(photos, log, Filter(oldestFirst = true))
        assertTrue(first.decide(oldest.key, Choice.MARK))
        assertTrue(first.decide(middle.key, Choice.KEEP))

        val reloaded = ReviewDeck(photos, log)
        assertEquals(newest, reloaded.snapshot().current)
        assertEquals(listOf(oldest), reloaded.snapshot().marked)
        reloaded.undo()
        assertEquals(middle, reloaded.snapshot().current)
        assertEquals(newest, reloaded.snapshot().next)
        reloaded.undo()
        assertEquals(oldest, reloaded.snapshot().current)
        assertEquals(middle, reloaded.snapshot().next)
        assertFalse(reloaded.snapshot().canUndo)
        assertTrue(reloaded.snapshot().marked.isEmpty())
        assertTrue(log.read().isEmpty())
    }

    @Test
    fun albumScopesProgressAndUndoButMarkedListIncludesAllVisibleAlbums() {
        val deck = ReviewDeck(photos, log)
        deck.decide(newest.key, Choice.KEEP)
        deck.decide(middle.key, Choice.MARK)
        deck.filterBy(Filter("Camera", oldestFirst = true))
        val state = deck.snapshot()
        assertEquals(mapOf("Camera" to 2, "Screenshots" to 1), state.albums)
        assertEquals(2, state.total)
        assertEquals(1, state.remaining)
        assertEquals(oldest, state.current)
        deck.undo()
        assertEquals(newest, deck.snapshot().current)
        assertEquals(listOf(middle), deck.snapshot().marked)
        assertFalse(deck.snapshot().canUndo)
        deck.unmark(middle.key)
        assertEquals(2, deck.snapshot().remaining)
        deck.filterBy(Filter("Screenshots"))
        assertEquals(middle, deck.snapshot().current)
        assertFalse(deck.snapshot().canUndo)
    }

    @Test
    fun partialAccessHidesInaccessibleMarksWithoutErasingThem() {
        log.record(middle.key, Choice.MARK)
        val partial = ReviewDeck(listOf(newest, oldest), log, Filter("Screenshots", true))
        val state = partial.snapshot()
        assertEquals(Filter(oldestFirst = true), state.filter)
        assertEquals(oldest, state.current)
        assertTrue(state.marked.isEmpty())
        assertFalse(state.canUndo)
        assertEquals(listOf(middle), ReviewDeck(photos, log).snapshot().marked)
    }

    @Test
    fun replacementAtSameUriDoesNotInheritAMark() {
        log.record(newest.key, Choice.MARK)
        val replacements = listOf(
            newest.copy(added = newest.added + 1),
            newest.copy(modified = newest.modified + 1),
            newest.copy(taken = newest.taken + 1),
            newest.copy(size = newest.size + 1),
            newest.copy(generation = newest.generation + 1),
        )
        for (replacement in replacements) {
            val state = ReviewDeck(listOf(replacement), log).snapshot()
            assertEquals(replacement, state.current)
            assertTrue(state.marked.isEmpty())
        }
    }

    @Test
    fun unmarkReturnsPhotoToQueueExactlyOnceAndRemovesItFromUndo() {
        val deck = ReviewDeck(photos, log)
        deck.decide(newest.key, Choice.MARK)
        deck.decide(middle.key, Choice.KEEP)
        deck.unmark(newest.key)
        deck.unmark(newest.key)
        assertEquals(newest, deck.snapshot().current)
        deck.undo()
        assertEquals(middle, deck.snapshot().current)
        assertEquals(newest, deck.snapshot().next)
        assertEquals(3, deck.snapshot().remaining)
        assertFalse(deck.snapshot().canUndo)
    }

    @Test
    fun resetKeptPreservesTheSelectionAndRespectsTheCurrentSort() {
        log.record(newest.key, Choice.KEEP)
        log.record(middle.key, Choice.MARK)
        log.record(oldest.key, Choice.KEEP)
        val deck = ReviewDeck(photos, log, Filter(oldestFirst = true))
        assertTrue(deck.snapshot().hasKept)
        deck.resetKept()
        val state = deck.snapshot()
        assertFalse(state.hasKept)
        assertEquals(oldest, state.current)
        assertEquals(newest, state.next)
        assertEquals(listOf(middle), state.marked)
        assertEquals(mapOf(middle.key to Choice.MARK), log.read())
    }

    @Test
    fun failedWritesLeaveQueueMarksAndHistoryUntouched() {
        log.record(newest.key, Choice.KEEP)
        log.record(middle.key, Choice.MARK)
        val deck = ReviewDeck(photos, log)
        val before = deck.snapshot()
        log.failWrites = true
        assertThrows(IOException::class.java) { deck.decide(oldest.key, Choice.MARK) }
        assertEquals(before, deck.snapshot())
        assertThrows(IOException::class.java) { deck.undo() }
        assertEquals(before, deck.snapshot())
        assertThrows(IOException::class.java) { deck.unmark(middle.key) }
        assertEquals(before, deck.snapshot())
        assertThrows(IOException::class.java) { deck.resetKept() }
        assertEquals(before, deck.snapshot())
    }

    private fun photo(id: Long, album: String) = Photo(
        uri = "content://media/external/images/media/$id",
        added = id,
        modified = id,
        taken = id * 1000,
        size = 4096,
        album = album,
        name = "$id.jpg",
        favorite = false,
    )

    private class MemoryLog : ReviewLog {
        private val entries = linkedMapOf<String, Choice>()
        var failWrites = false

        override fun read() = entries.toMap()

        override fun record(key: String, choice: Choice) {
            if (failWrites) throw IOException()
            entries[key] = choice
        }

        override fun forget(keys: Collection<String>) {
            if (failWrites) throw IOException()
            entries.keys.removeAll(keys.toSet())
        }

        override fun forgetKept() {
            if (failWrites) throw IOException()
            entries.values.removeAll { it == Choice.KEEP }
        }
    }
}
