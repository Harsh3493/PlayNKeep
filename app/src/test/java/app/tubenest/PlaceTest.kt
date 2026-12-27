package app.tubenest

import app.tubenest.core.folderLabel
import app.tubenest.ui.Place
import app.tubenest.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceTest {
    @Test fun backOnAnyTabClosesTheApp() {
        Screen.entries.forEach { assertNull(Place(it).back(twoPane = false)) }
    }

    @Test fun backFromTheGuideReturnsToWhereItWasOpened() {
        assertEquals(Place(Screen.SETTINGS), Place(Screen.SETTINGS, guide = true).back(twoPane = false))
        assertEquals(Place(Screen.HOME), Place(Screen.SETTINGS, guide = true, from = Screen.HOME).back(twoPane = false))
    }

    @Test fun backFromSeeAllReturnsToHomeThenCloses() {
        val home = Place(Screen.LIBRARY, from = Screen.HOME).back(twoPane = false)
        assertEquals(Place(Screen.HOME), home)
        assertNull(home!!.back(twoPane = false))
    }

    @Test fun guideBesideSettingsIsNotAPageOfItsOwn() {
        assertNull(Place(Screen.SETTINGS, guide = true).back(twoPane = true))
    }

    @Test fun chosenFoldersHaveReadableNames() {
        assertEquals("Music/Clips", folderLabel("primary:Music/Clips"))
        assertEquals("Internal storage", folderLabel("primary:"))
        assertEquals("SD card/Songs", folderLabel("1A2B-3C4D:Songs"))
        assertEquals("SD card", folderLabel("1A2B-3C4D:"))
        assertEquals("Documents/PlayNKeep", folderLabel("home:PlayNKeep"))
        assertEquals("Download/Kids", folderLabel("raw:/storage/emulated/0/Download/Kids"))
        assertEquals("msd:42", folderLabel("msd:42"))
    }
}
