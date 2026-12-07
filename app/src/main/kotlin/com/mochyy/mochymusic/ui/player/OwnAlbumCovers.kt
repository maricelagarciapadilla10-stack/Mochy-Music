// a song's own animated cover, kept on the phone: a gif or webp in the "albumcovers" folder of any installed module, named like the song's album (or the song), plays over the cover with no internet

package com.mochyy.mochymusic.ui.player

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.ui.player.styles.movingPictureRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer

/** the picture to play for the song now playing, null while there is none or the animated covers are off; looked for off the main thread */
@Composable
internal fun rememberOwnAlbumCover(album: String, title: String, enabled: Boolean): File? {
    val context = LocalContext.current.applicationContext
    return produceState<File?>(null, album, title, enabled) {
        value = if (enabled) withContext(Dispatchers.IO) { OwnAlbumCovers.find(context, album, title) } else null
    }.value
}

/** the gif or webp playing as a loop, filling the cover the way a canvas does */
@Composable
internal fun OwnAlbumCoverPicture(file: File, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(file) { movingPictureRequest(context, file) }
    AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

internal object OwnAlbumCovers {
    // a module's zip is unpacked under module_files/<its id>/, so this folder name inside the zip is the one looked in
    private const val FolderName = "albumcovers"
    // a part of an album's name shorter than this is too common to tell albums apart
    private const val MinPartLength = 4
    private val Pictures = Regex("""\.(gif|webp)$""", RegexOption.IGNORE_CASE)
    private val Accents = Regex("\\p{Mn}+")
    private val NotLetters = Regex("[^\\p{L}\\p{N}]+")

    private class Cover(val key: String, val file: File)

    /** the song's own picture first, then its album's, then one named with a whole-word part of the album's name ("nadie sabe" for "nadie sabe lo que va a pasar mañana (deluxe)") */
    fun find(context: Context, album: String, title: String): File? {
        val albumKey = keyOf(album)
        val titleKey = keyOf(normalizeCanvasSongTitle(title))
        if (albumKey.isEmpty() && titleKey.isEmpty()) return null
        val covers = installed(context)
        if (covers.isEmpty()) return null
        covers.firstOrNull { titleKey.isNotEmpty() && it.key == titleKey }?.let { return it.file }
        covers.firstOrNull { albumKey.isNotEmpty() && it.key == albumKey }?.let { return it.file }
        if (albumKey.isEmpty()) return null
        val padded = " $albumKey "
        return covers
            .filter { it.key.length >= MinPartLength && padded.contains(" ${it.key} ") }
            .maxByOrNull { it.key.length }
            ?.file
    }

    // every picture of every installed module's albumcovers folder, in a steady order so two modules with the same album always give the same one
    private fun installed(context: Context): List<Cover> {
        val modules = File(context.filesDir, "module_files").listFiles() ?: return emptyList()
        return modules
            .filter { it.isDirectory }
            .flatMap { File(it, FolderName).listFiles().orEmpty().asList() }
            .filter { it.isFile && Pictures.containsMatchIn(it.name) }
            .sortedBy { it.path }
            .map { Cover(keyOf(it.nameWithoutExtension), it) }
            .filter { it.key.isNotEmpty() }
    }

    // letters and numbers only, lower case and without accents, so "Mañana", "manana" and "MAÑANA!" are the same name
    private fun keyOf(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Accents, "")
            .lowercase()
            .replace(NotLetters, " ")
            .trim()
}
