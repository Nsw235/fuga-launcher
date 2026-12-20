package tv.fuga.launcher

import android.content.Context

/** Réglages FUGA conservés sur la clé. */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("fuga", Context.MODE_PRIVATE)

    var language: String
        get() = p.getString("language", null) ?: Languages.initial()
        set(v) = p.edit().putString("language", v).apply()

    var setupDone: Boolean
        get() = p.getBoolean("setup_done", false)
        set(v) = p.edit().putBoolean("setup_done", v).apply()

    /** Écran du premier démarrage où reprendre après une coupure. */
    var setupStep: Int
        get() = p.getInt("setup_step", 0)
        set(v) = p.edit().putInt("setup_step", v).apply()

    /** Jetons fictifs, communs à la roulette et au blackjack. Aucune valeur, aucun achat. */
    var chips: Int
        get() = p.getInt("chips", START_CHIPS)
        set(v) = p.edit().putInt("chips", v).apply()

    companion object { const val START_CHIPS = 1000 }
}
