package com.mathis.mandala.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The background photo inside a saved settings file, shared by both apps (REV-6, Codex 7; ADR-0003).
 *
 * The settings refer to the photo by a `file:` URL in the app's private folder, which another phone (or
 * this one after a reinstall) does not have. "Save settings" therefore carries the photo itself, as
 * base64 JPEG in `baseLayer.imageData` (like a favourite's `thumbnailData`). It is a field the macOS app
 * does not know: it keeps it and writes it back (ADR-0003). Opening the file stores the photo as a
 * background picture again and takes the field out, so it never travels on into the history or the
 * favourites. The base64 coding itself is the platform's; this object only places the field.
 */
object PortablePhoto {
    const val KEY = "imageData"
    private const val LAYER = "baseLayer"

    /** Whether saving these settings should carry their photo: an image background that names one. */
    fun wanted(params: MandalaParameters): String? {
        val base = params.baseLayer
        if (!base.isEnabled || base.type != BaseLayerType.IMAGE) return null
        return base.imageURL?.takeIf { it.isNotEmpty() }
    }

    /** The settings with the photo [base64] carried in the base layer. */
    fun attach(params: MandalaParameters, base64: String): MandalaParameters {
        val layer = params.extras[LAYER] as? JsonObject ?: JsonObject(emptyMap())
        val extras = JsonObject(params.extras + (LAYER to JsonObject(layer + (KEY to JsonPrimitive(base64)))))
        return params.copy(extras = extras)
    }

    /** The photo a file carried, as base64; null when there is none. */
    fun carried(params: MandalaParameters): String? =
        ((params.extras[LAYER] as? JsonObject)?.get(KEY))?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }

    /**
     * The settings without the carried photo, pointing at [imageURL] where the app stored it again; with
     * null the URL stays as the file had it (the photo could not be read, so colour 1 stands in).
     */
    fun detach(params: MandalaParameters, imageURL: String?): MandalaParameters {
        val layer = params.extras[LAYER] as? JsonObject
        val extras = if (layer == null || KEY !in layer) params.extras else {
            val rest = JsonObject(layer - KEY)
            JsonObject(if (rest.isEmpty()) params.extras - LAYER else params.extras + (LAYER to rest))
        }
        val base = if (imageURL == null) params.baseLayer else params.baseLayer.copy(imageURL = imageURL)
        return params.copy(extras = extras, baseLayer = base)
    }
}
