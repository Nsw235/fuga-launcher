package tv.fuga.launcher

import android.content.res.Resources

/**
 * Langues de FUGA. Pour en ajouter une : un dossier res/values-xx complet, puis une ligne ici.
 * tools/langues/check.py refuse la compilation s'il manque un texte.
 */
object Languages {
    val ALL = linkedMapOf(
        "fr" to "Français", "en" to "English", "es" to "Español",
        "pt" to "Português", "de" to "Deutsch", "it" to "Italiano"
    )

    /** Langue proposée au premier démarrage : celle d'Android si FUGA la connaît. */
    fun initial(): String = Resources.getSystem().configuration.locales[0].language.takeIf(ALL::containsKey) ?: "fr"
}
