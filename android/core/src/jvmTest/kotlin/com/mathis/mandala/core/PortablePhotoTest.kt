package com.mathis.mandala.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A saved settings file carries its background photo, and opening it takes the photo out again (REV-6). */
class PortablePhotoTest {
    private val photo = MandalaParameters().let {
        it.copy(baseLayer = it.baseLayer.copy(isEnabled = true, type = BaseLayerType.IMAGE, imageURL = "file:///data/x/backgrounds/background-1.jpg"))
    }

    @Test
    fun onlyAnImageBackgroundCarriesItsPhoto() {
        assertEquals("file:///data/x/backgrounds/background-1.jpg", PortablePhoto.wanted(photo))
        assertNull(PortablePhoto.wanted(photo.copy(baseLayer = photo.baseLayer.copy(type = BaseLayerType.GRADIENT))))
        assertNull(PortablePhoto.wanted(photo.copy(baseLayer = photo.baseLayer.copy(isEnabled = false))))
        assertNull(PortablePhoto.wanted(MandalaParameters()))
    }

    @Test
    fun thePhotoSurvivesTheFileAndIsTakenOutWhenOpened() {
        val text = SettingsJson.encode(PortablePhoto.attach(photo, "QUJD"))
        assertTrue(text.contains("\"imageData\":\"QUJD\""))
        // Inside baseLayer, next to imageURL, where the macOS app keeps it as an unknown field.
        assertTrue(text.substringAfter("\"baseLayer\":").substringBefore("}").contains("imageData"))

        val opened = SettingsJson.decode(text)
        assertEquals("QUJD", PortablePhoto.carried(opened))
        val stored = PortablePhoto.detach(opened, "file:///new/backgrounds/background-2.jpg")
        assertNull(PortablePhoto.carried(stored))
        assertEquals("file:///new/backgrounds/background-2.jpg", stored.baseLayer.imageURL)
        assertTrue(!SettingsJson.encode(stored).contains("imageData"))
        assertEquals(photo.baseLayer.copy(imageURL = "file:///new/backgrounds/background-2.jpg"), stored.baseLayer)
    }

    @Test
    fun anUnreadablePhotoKeepsTheOldUrl() {
        val stored = PortablePhoto.detach(PortablePhoto.attach(photo, "not base64"), null)
        assertNull(PortablePhoto.carried(stored))
        assertEquals(photo.baseLayer.imageURL, stored.baseLayer.imageURL)
        assertEquals(photo.extras, stored.extras)
    }
}
