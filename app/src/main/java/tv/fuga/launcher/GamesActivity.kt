package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/** Catalogue de jeux, filtré par catégorie. */
class GamesActivity : StageActivity() {
    private enum class Cat { CASINO, MAFIA, FOOTBALL, STRATEGY, BOARD }

    /**
     * Un jeu : écran FUGA, appli installée, ou site officiel.
     * [publisher] + [name] retrouvent l'appli de l'éditeur quand son nom de paquet exact n'est pas listé.
     */
    private class Game(
        val name: String, val cat: Cat, val art: Int, val x: Float, val y: Float, val w: Float,
        val screen: Class<*>? = null, val site: String? = null,
        val packages: List<String> = emptyList(), val publisher: String? = null,
    )

    private val games = listOf(
        Game("FUGA Roulette", Cat.CASINO, R.drawable.game_0, 45f, 235f, 336f, screen = RouletteActivity::class.java),
        Game("FUGA Blackjack", Cat.CASINO, R.drawable.game_1, 403f, 235f, 333f, screen = BlackjackActivity::class.java),
        // Adresse officielle à confirmer : aucun lien tant qu'elle n'est pas sûre.
        Game("Braqueurs", Cat.MAFIA, R.drawable.game_2, 760f, 235f, 342f),
        Game("MPG Football", Cat.FOOTBALL, R.drawable.game_3, 1126f, 235f, 357f,
            site = "https://mpg.football", packages = listOf("com.monpetitgazon.monpetitgazonapp")),
        Game("Online Soccer\nManager", Cat.FOOTBALL, R.drawable.game_4, 1507f, 235f, 368f,
            site = "https://www.onlinesoccermanager.com", packages = listOf("com.gamebasics.osm")),
        Game("Forge of Empires", Cat.STRATEGY, R.drawable.game_5, 45f, 605f, 285f,
            site = "https://www.forgeofempires.com", publisher = "com.innogames."),
        Game("Elvenar", Cat.STRATEGY, R.drawable.game_6, 356f, 605f, 273f,
            site = "https://www.elvenar.com", publisher = "com.innogames."),
        Game("Tribal Wars 2", Cat.STRATEGY, R.drawable.game_7, 655f, 605f, 281f,
            site = "https://www.tribalwars2.com", publisher = "com.innogames."),
        Game("Board Game Arena", Cat.BOARD, R.drawable.game_8, 962f, 605f, 314f, site = "https://boardgamearena.com"),
        Game("Replay Poker", Cat.CASINO, R.drawable.game_9, 1302f, 605f, 308f, site = "https://www.replaypoker.com"),
        Game("Lichess", Cat.BOARD, R.drawable.game_10, 1636f, 605f, 239f,
            site = "https://lichess.org", packages = listOf("org.lichess.mobileV2", "org.lichess.mobileapp")),
    )

    private val tabs = mutableListOf<TextView>()
    private val cards = mutableListOf<View>()
    private var tab = 0
    private var last: View? = null

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (overlay != null) closeOverlay() else finish() }

    override fun restoreFocus() { last?.requestFocus() }

    override fun build() {
        plainStage(92f)
        tabs.clear()
        cards.clear()
        listOf(
            Triple(R.string.tab_all, 420f, 150f), Triple(R.string.tab_casino, 580f, 174f),
            Triple(R.string.tab_mafia, 764f, 174f), Triple(R.string.tab_football, 948f, 200f),
            Triple(R.string.tab_strategy, 1158f, 214f), Triple(R.string.tab_board, 1382f, 194f),
            Triple(R.string.tab_more, 1586f, 160f)
        ).forEachIndexed { i, (label, x, w) ->
            val t = focusable(TextView(this).styled(36f, regular, Gravity.CENTER_HORIZONTAL), tabBackground())
            t.setText(label)
            t.maxLines = 1
            t.setOnClickListener { tab = i; filter() }
            stage.place(t, x, 72f, w, 84f)
            tabs += t
        }
        games.forEach { g ->
            val card = focusable(FrameLayout(this), GradientDrawable().apply {
                setColor(0xFF08090A.toInt()); cornerRadius = 12 * k
            }).apply {
                clipToOutline = true
                contentDescription = g.name.replace('\n', ' ')
                foreground = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), border(4f, Color.WHITE))
                    addState(intArrayOf(), border(2f, 0xFF2C2E32.toInt()))
                }
                setOnClickListener { last = it; open(g) }
            }
            card.place(ImageView(this).apply {
                setImageResource(g.art)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, 0f, 0f, g.w, 265f)
            card.place(View(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x0008090A, 0xFF08090A.toInt())
                )
            }, 0f, 170f, g.w, 97f)
            card.place(TextView(this).styled(35f, medium, Gravity.CENTER_HORIZONTAL).apply {
                text = g.name
                setLineHeight(px(40f))
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            }, 0f, 220f, g.w, 92f)
            stage.place(card, g.x, g.y, g.w, 330f)
            cards += card
        }
        filter()
        cards.first().requestFocus()
    }

    private fun border(width: Float, color: Int) = GradientDrawable().apply {
        setColor(Color.TRANSPARENT); cornerRadius = 12 * k; setStroke(px(width).coerceAtLeast(1), color)
    }

    private fun tabBackground() = StateListDrawable().apply {
        fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
            setColor(fill); cornerRadius = 8 * k; setStroke(px(3f).coerceAtLeast(1), stroke)
        }
        val f = android.R.attr.state_focused
        val s = android.R.attr.state_selected
        addState(intArrayOf(f, s), shape(0xFFA4A9B8.toInt(), Color.WHITE))
        addState(intArrayOf(s), shape(0xFFA4A9B8.toInt(), Color.TRANSPARENT))
        addState(intArrayOf(f), shape(0xFF34363F.toInt(), Color.WHITE))
        addState(intArrayOf(), shape(Color.TRANSPARENT, Color.TRANSPARENT))
    }

    /** « Tous » et « Plus » montrent tout ; une catégorie range ses jeux sur la première ligne. */
    private fun filter() {
        tabs.forEachIndexed { i, t ->
            t.isSelected = i == tab
            t.setTextColor(if (i == tab) 0xFF15171B.toInt() else 0xFFB9BBBE.toInt())
        }
        val cat = Cat.entries.getOrNull(tab - 1)
        var x = 45f
        games.forEachIndexed { i, g ->
            val shown = cat == null || g.cat == cat
            cards[i].visibility = if (shown) View.VISIBLE else View.GONE
            if (!shown) return@forEachIndexed
            cards[i].layoutParams = (cards[i].layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = px(if (cat == null) g.x else x)
                topMargin = px(if (cat == null) g.y else 235f)
            }
            x += g.w + 24f
        }
    }

    private fun open(g: Game) {
        val label = g.name.replace('\n', ' ')
        if (g.screen != null) { startActivity(Intent(this, g.screen)); return }
        if (g.site == null) {
            message(getString(R.string.soon_title), getString(R.string.soon_text, label))
            return
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(g.site))
        val tries = listOfNotNull(
            appIntent(g, label),
            Apps.brave.installedPackage(this)?.let { Intent(web).setPackage(it) },
            web
        )
        for (i in tries) {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) { }
        }
        message(getString(R.string.open_failed, label), getString(R.string.no_browser))
    }

    private fun appIntent(g: Game, label: String): Intent? {
        ExternalApp(label, 0, *g.packages.toTypedArray()).intent(this)?.let { return it }
        val publisher = g.publisher ?: return null
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = packageManager.queryIntentActivities(main, 0).firstOrNull {
            it.activityInfo.packageName.startsWith(publisher) &&
                it.loadLabel(packageManager).toString().startsWith(label, ignoreCase = true)
        } ?: return null
        return packageManager.getLaunchIntentForPackage(hit.activityInfo.packageName)
    }
}
