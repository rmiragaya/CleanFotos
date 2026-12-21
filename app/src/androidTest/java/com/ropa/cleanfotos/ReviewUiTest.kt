package com.ropa.cleanfotos

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ropa.cleanfotos.ui.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReviewUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun permissionRequestRequiresAnExplicitTap() {
        var requested = false
        compose.setContent { CleanTheme { Welcome(false, { requested = true }, {}) } }
        compose.onNodeWithText("Dar acceso a mis fotos").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertFalse(requested) }
        compose.onNodeWithText("Dar acceso a mis fotos").performClick()
        compose.runOnIdle { assertTrue(requested) }
    }

    @Test
    fun markedPhotoCanBeRemovedWithoutOpeningTheSystemDialog() {
        val photo = sample()
        var removed: String? = null
        var requested = false
        compose.setContent {
            CleanTheme {
                MarkedScreen(listOf(photo), false, {}, { removed = it }, { requested = true }, { requested = true })
            }
        }
        compose.onNodeWithContentDescription("Quitar ${photo.name}").performClick()
        compose.runOnIdle {
            assertEquals(photo.key, removed)
            assertFalse(requested)
        }
    }

    @Test
    fun folderRequiresConfirmationAndNeverFallsBackToLocalTrash() {
        val photo = sample()
        var moved = emptyList<Photo>()
        var requestedTrash = false
        compose.setContent {
            CleanTheme {
                MarkedScreen(listOf(photo), false, {}, {}, { requestedTrash = true }, { moved = it })
            }
        }
        compose.onNodeWithText("Preparar para Google Fotos (1)").performClick()
        compose.onNodeWithText("Cancelar").performClick()
        compose.runOnIdle { assertTrue(moved.isEmpty()) }
        compose.onNodeWithText("Preparar para Google Fotos (1)").performClick()
        compose.onNodeWithText("Mover fotos").performClick()
        compose.runOnIdle {
            assertEquals(listOf(photo), moved)
            assertFalse(requestedTrash)
        }
    }

    @Test
    fun deviceTrashIsAnIndependentAction() {
        val photo = sample()
        var requested = emptyList<Photo>()
        compose.setContent {
            CleanTheme {
                MarkedScreen(listOf(photo), false, {}, {}, { requested = it }, { error("Unexpected move") })
            }
        }
        compose.onNodeWithText("Usar solo la papelera del celular").performClick()
        compose.runOnIdle { assertEquals(listOf(photo), requested) }
    }

    @Test
    fun folderScreenWarnsWhenPermissionIsPartial() {
        val photo = sample()
        compose.setContent {
            CleanTheme { FinishScreen(listOf(photo), true, {}, {}) }
        }
        compose.onNodeWithText("Acceso parcial.", substring = true).assertExists()
        compose.onNodeWithText("Abrir Google Fotos").assertIsDisplayed()
        compose.onNodeWithText("Usar solo la papelera del celular").assertDoesNotExist()
    }

    @Test
    fun tappingToInspectDoesNotDecideAndSwipingLeftMarksOnlyTheDisplayedPhoto() {
        val photo = sample()
        val actions = mutableListOf<Pair<Photo, Choice>>()
        val deck = DeckState(
            Filter(), mapOf("Test" to 1), 1, 1, photo, null, emptyList(), false, false,
        )
        compose.setContent {
            CleanTheme {
                Viewer(deck, false, { item, choice -> actions.add(item to choice) }, {}, {}, {}, false)
            }
        }
        compose.waitUntil(timeoutMillis = 6000) {
            compose.onAllNodesWithTag("photo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("photo").performTouchInput { click() }
        compose.onNodeWithContentDescription("Revisar marcadas").assertDoesNotExist()
        compose.onNodeWithTag("photo").performTouchInput { click() }
        compose.onNodeWithContentDescription("Revisar marcadas").assertExists()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        compose.onNodeWithTag("photo").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf(photo to Choice.MARK), actions) }
    }

    // Synthetic image in the test app's own cache. No access to personal photos is needed.
    private fun sample(): Photo {
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "sample.png")
        val bitmap = Bitmap.createBitmap(80, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Photo(file.toURI().toString(), 1L, 2L, 3L, file.length(), "Test", file.name, false)
    }
}
