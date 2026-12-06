package com.mathis.mandala.editing

import com.mathis.mandala.core.Favorite
import com.mathis.mandala.core.MandalaParameters
import com.mathis.mandala.core.SettingsJson

/**
 * Which copied background pictures may be deleted, shared by both apps (REV-6 finding 17).
 *
 * Every pick copies the photo into the app's `backgrounds` folder as `background-<millis>.jpg`, and the
 * settings refer to it by a `file:` URL. Favourites, the history and the current settings each keep their
 * own picture, so a picture may only go once nothing stored refers to it any more. The apps resolve a
 * stored URL by its file name (the folder's path changes between installs), and so does this rule.
 */
object BackgroundCleanup {
    private const val PREFIX = "background-"
    private const val SUFFIX = ".jpg"

    /** The file name a stored picture URL points to, as the apps look it up. */
    fun fileName(url: String): String = url.substringAfterLast('/')

    /** The file names the given settings refer to. */
    fun referenced(kept: List<MandalaParameters>): Set<String> =
        kept.mapNotNullTo(mutableSetOf()) { p -> p.baseLayer.imageURL?.let(::fileName)?.takeIf { it.isNotEmpty() } }

    /**
     * The pictures among [files] (names in the `backgrounds` folder) that may be deleted: the app's own
     * pictures that none of [kept] refers to. Anything else in the folder is left alone, and so is a
     * picture made at or after [startedAtMillis], since it may have been picked while the clean-up ran
     * and not be in the stored settings yet.
     */
    fun unused(files: List<String>, kept: List<MandalaParameters>, startedAtMillis: Long): List<String> {
        val inUse = referenced(kept)
        return files.filter { name ->
            val made = name.removePrefix(PREFIX).removeSuffix(SUFFIX).toLongOrNull()
            name.startsWith(PREFIX) && name.endsWith(SUFFIX) && made != null && made < startedAtMillis && name !in inUse
        }
    }

    /**
     * [unused] from the stored files' texts (null where a file does not exist): [settings] in the format of
     * `last-settings.json` (the current settings, Android's live wallpaper), [favorites] as `favorites.json`,
     * [history] as `history.json`. If any text cannot be read, nothing is deleted: an unreadable favourites
     * file must not cost the user the pictures of every favourite.
     */
    fun unusedFromStores(
        files: List<String>,
        settings: List<String?>,
        favorites: String?,
        history: String?,
        startedAtMillis: Long,
    ): List<String> {
        val kept = try {
            settings.filterNotNull().map { SettingsJson.decode(it) } +
                (favorites?.let { SettingsJson.decodeFavorites(it) } ?: emptyList<Favorite>()).map { it.parameters } +
                (history?.let { SettingsJson.decodeList(it) } ?: emptyList())
        } catch (e: Exception) {
            return emptyList()
        }
        return unused(files, kept, startedAtMillis)
    }
}
