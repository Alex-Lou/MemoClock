package app.memoclock.sound

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import app.memoclock.R

/**
 * Alarm sounds: our own soft ones ("builtin:<name>", in res/raw) or one of
 * the phone's ("uri:<content uri>", chosen with the system picker).
 */
object Sounds {
    data class Builtin(val key: String, val label: String, val res: Int)

    val BUILTIN = listOf(
        Builtin("builtin:carillon", "Carillon", R.raw.carillon),
        Builtin("builtin:boite", "Boîte à musique", R.raw.boite),
        Builtin("builtin:ronron", "Ronron", R.raw.ronron),
        Builtin("builtin:gouttes", "Gouttes", R.raw.gouttes),
    )
    const val DEFAULT = "builtin:carillon"
    const val TIMER = "builtin:gouttes"

    fun uri(context: Context, key: String): Uri? = when {
        key.startsWith("builtin:") -> BUILTIN.firstOrNull { it.key == key }
            ?.let { Uri.parse("android.resource://${context.packageName}/${it.res}") }
        key.startsWith("uri:") -> Uri.parse(key.removePrefix("uri:"))
        else -> null
    }

    fun label(context: Context, key: String): String = when {
        key.startsWith("builtin:") -> BUILTIN.firstOrNull { it.key == key }?.label ?: "Carillon"
        key.startsWith("uri:") -> runCatching {
            RingtoneManager.getRingtone(context, Uri.parse(key.removePrefix("uri:")))?.getTitle(context)
        }.getOrNull() ?: "Sonnerie du téléphone"
        else -> "Carillon"
    }
}
