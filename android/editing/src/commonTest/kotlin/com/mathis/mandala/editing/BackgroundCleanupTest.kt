package com.mathis.mandala.editing

import com.mathis.mandala.core.BaseLayerType
import com.mathis.mandala.core.Favorite
import com.mathis.mandala.core.MandalaParameters
import com.mathis.mandala.core.SettingsJson
import kotlin.test.Test
import kotlin.test.assertEquals

/** Only pictures nothing refers to any more are deleted (REV-6 finding 17). */
class BackgroundCleanupTest {
    private fun withPicture(url: String?): MandalaParameters = Editing.initial(1uL).let { p ->
        p.copy(baseLayer = p.baseLayer.copy(isEnabled = true, type = BaseLayerType.IMAGE, imageURL = url))
    }

    private val files = listOf("background-100.jpg", "background-200.jpg", "background-300.jpg", "background-400.jpg")

    @Test
    fun picturesOfFavouritesHistoryAndSettingsStay() {
        // An Android URL and an iOS URL from another install are both matched by file name.
        val kept = listOf(
            withPicture("file:/data/user/0/app/files/backgrounds/background-100.jpg"),
            withPicture("file:///var/mobile/Containers/Data/Application/OTHER/Library/Application%20Support/backgrounds/background-300.jpg"),
            withPicture(null),
        )
        assertEquals(listOf("background-200.jpg", "background-400.jpg"), BackgroundCleanup.unused(files, kept, startedAtMillis = 1_000))
    }

    @Test
    fun aPictureMadeWhileTheCleanUpRunsStays() {
        assertEquals(listOf("background-100.jpg", "background-200.jpg"), BackgroundCleanup.unused(files, emptyList(), startedAtMillis = 300))
    }

    @Test
    fun otherFilesInTheFolderAreLeftAlone() {
        val odd = listOf("notes.txt", "background-abc.jpg", "background-100.png", "picture.jpg", "background-100.jpg")
        assertEquals(listOf("background-100.jpg"), BackgroundCleanup.unused(odd, emptyList(), startedAtMillis = 1_000))
    }

    @Test
    fun theStoredFilesAreReadInEveryFormat() {
        val settings = SettingsJson.encode(withPicture("file:/x/backgrounds/background-100.jpg"))
        val favorites = SettingsJson.encodeFavorites(
            listOf(Favorite(id = "a", parameters = withPicture("file:/x/backgrounds/background-200.jpg"))),
        )
        val history = SettingsJson.encodeList(listOf(withPicture("file:/x/backgrounds/background-300.jpg")))
        val unused = BackgroundCleanup.unusedFromStores(files, listOf(settings, null), favorites, history, startedAtMillis = 1_000)
        assertEquals(listOf("background-400.jpg"), unused)
    }

    @Test
    fun anUnreadableStoreDeletesNothing() {
        val unused = BackgroundCleanup.unusedFromStores(files, listOf(null), favorites = "{ not json", history = null, startedAtMillis = 1_000)
        assertEquals(emptyList(), unused)
    }

    @Test
    fun aFavouriteWithNoLayersAlsoProtectsTheOriginalPhotos() {
        val broken = """[{"id":"a","parameters":{"layers":[]}}]"""
        assertEquals(emptyList(), BackgroundCleanup.unusedFromStores(files, emptyList(), broken, null, 1_000))
    }

    @Test
    fun aStoreThatExistsButCannotBeReadDeletesNothing() {
        // The app could not read a file that is there (data protection, a read error): its text is null like a
        // missing file's, so only the flag tells them apart.
        val unused = BackgroundCleanup.unusedFromStores(files, listOf(null), favorites = null, history = null, startedAtMillis = 1_000, unreadable = true)
        assertEquals(emptyList(), unused)
    }
}
