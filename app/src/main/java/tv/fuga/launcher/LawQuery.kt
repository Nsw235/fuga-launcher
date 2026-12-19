package tv.fuga.launcher

import java.text.Normalizer

/** Analyse de la recherche. Sans dépendance Android, donc testable seule. */
object LawQuery {
    /** Minuscules sans accents, en gardant exactement une lettre par lettre. */
    fun fold(s: String): String = buildString(s.length) {
        for (c in s) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
    }

    /** « L. 3121-27 » -> « l3121-27 » ; null si ce n'est pas un numéro d'article. */
    fun articleKey(q: String): String? {
        val k = fold(q).replace(Regex("^\\s*(article|art)\\b\\.?"), "").filter { it.isLetterOrDigit() || it == '-' }
        return k.takeIf { Regex("[a-z]{0,2}\\d[\\d-]*").matches(it) }
    }

    private fun words(q: String) =
        fold(q).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 || it.any(Char::isDigit) }

    /** Requête plein texte : tous les mots, avec début de mot à partir de 3 lettres. */
    fun match(q: String): String? =
        words(q).takeIf { it.isNotEmpty() }?.joinToString(" ") { if (it.length > 2) "$it*" else it }

    /** Extrait d'un article autour du premier mot cherché. */
    fun snippet(body: String, q: String): String {
        val flat = body.replace('\n', ' ')
        val folded = fold(flat)
        val at = words(q).map { w -> Regex("\\b${Regex.escape(w)}").find(folded)?.range?.first ?: -1 }
            .filter { it >= 0 }.minOrNull() ?: 0
        if (at < 40) return flat.take(140)
        val start = flat.indexOf(' ', at - 35).coerceIn(0, at) + 1
        return "… " + flat.substring(start.coerceAtMost(at), min(flat.length, start + 140))
    }

    private fun min(a: Int, b: Int) = if (a < b) a else b
}
