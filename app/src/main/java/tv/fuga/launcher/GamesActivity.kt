package tv.fuga.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/** Catalogue de jeux, filtré par catégorie. */
class GamesActivity : StageActivity() {
    private enum class Cat { CASINO, MAFIA, FOOTBALL, STRATEGY, BOARD, MORE }

    /**
     * Un jeu : écran FUGA, appli installée, ou site officiel.
     * [publisher] + [name] retrouvent l'appli de l'éditeur quand son nom de paquet exact n'est pas listé.
     */
    private class Game(
        val name: String, val cat: Cat, val art: Int, val x: Float, val y: Float, val w: Float,
        val screen: Class<*>? = null, val site: String? = null,
        val packages: List<String> = emptyList(), val publisher: String? = null,
        /** Dessin simple centré, au lieu d'une image pleine largeur. */
        val icon: Boolean = false,
        /** Image de l'écran de chargement, si elle est meilleure que celle de la vignette. */
        val splash: Int? = null,
    )

    private val games = listOf(
        Game("FUGA Roulette", Cat.CASINO, R.drawable.game_0, 45f, 235f, 336f, screen = RouletteActivity::class.java),
        Game("FUGA Blackjack", Cat.CASINO, R.drawable.game_1, 403f, 235f, 333f, screen = BlackjackActivity::class.java),
        Game("Braqueurs", Cat.MAFIA, R.drawable.game_2, 760f, 235f, 342f, site = "https://www.braqueurs.fr/", splash = R.drawable.load_braqueurs),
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
        Game("PlayStation", Cat.MORE, R.drawable.ic_games, 45f, 235f, 420f, icon = true),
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
            t.fit()
            t.setOnClickListener { tab = i; filter() }
            stage.place(t, x, 72f, w, 84f)
            tabs += t
        }
        tabs.forEachIndexed { i, t ->
            t.nextFocusLeftId = tabs[(i - 1).coerceAtLeast(0)].id
            t.nextFocusRightId = tabs[(i + 1).coerceAtMost(tabs.lastIndex)].id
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
                setOnClickListener { last = it; if (g.cat == Cat.MORE) playStation() else open(g) }
            }
            if (g.icon) card.place(image(g.art), g.w / 2 - 80f, 45f, 160f, 152f)
            else card.place(ImageView(this).apply {
                setImageResource(g.art)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, 0f, 0f, g.w, 265f)
            if (!g.icon) card.place(View(this).apply {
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

    /** « Tous » montre les 11 jeux de l'accueil ; un onglet range ses jeux sur la première ligne. */
    private fun filter() {
        tabs.forEachIndexed { i, t ->
            t.isSelected = i == tab
            t.setTextColor(if (i == tab) 0xFF15171B.toInt() else 0xFFB9BBBE.toInt())
        }
        val cat = Cat.entries.getOrNull(tab - 1)
        var x = 45f
        games.forEachIndexed { i, g ->
            val shown = if (cat == null) g.cat != Cat.MORE else g.cat == cat
            cards[i].visibility = if (shown) View.VISIBLE else View.GONE
            if (!shown) return@forEachIndexed
            cards[i].layoutParams = (cards[i].layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = px(if (cat == null) g.x else x)
                topMargin = px(if (cat == null) g.y else 235f)
            }
            x += g.w + 24f
        }
    }

    // --- PlayStation ---

    private val remotePlay = ExternalApp("PS Remote Play", 0, "com.playstation.remoteplay")

    /** Rappel des étapes, puis l'appli officielle de Sony. FUGA ne voit jamais le compte PSN. */
    private fun playStation() {
        val box = panel(700f, 1100f, logo = false)
        box.place(TextView(this).styled(48f, medium).apply { setText(R.string.ps_title); maxLines = 1 }, 60f, 45f, 980f, 70f)
        box.place(TextView(this).styled(34f, regular).apply {
            setText(R.string.ps_steps); maxLines = 8; setLineSpacing(0f, 1.45f); setTextColor(SOFT)
        }, 60f, 130f, 980f, 270f)
        box.place(TextView(this).styled(27f, regular).apply { setText(R.string.ps_private); setTextColor(0xFF8F9196.toInt()) }, 60f, 420f, 980f, 90f)
        fun action(label: Int, x: Float, w: Float, run: () -> Unit) =
            focusable(TextView(this).styled(36f, regular, Gravity.CENTER_HORIZONTAL), buttonBackground()).also { b ->
                b.setText(label)
                b.fit()
                b.setOnClickListener { closeOverlay(); run() }
                box.place(b, x, 550f, w, 92f)
            }
        val all = listOf(
            action(R.string.ps_play, 60f, 300f, ::launchRemotePlay),
            action(R.string.ps_pad, 380f, 400f, ::pairController),
            action(R.string.close, 800f, 240f) {}
        )
        all.forEachIndexed { i, v ->
            v.nextFocusUpId = v.id
            v.nextFocusDownId = v.id
            v.nextFocusLeftId = all[(i - 1).coerceAtLeast(0)].id
            v.nextFocusRightId = all[(i + 1).coerceAtMost(all.lastIndex)].id
        }
        all.first().requestFocus()
    }

    private fun launchRemotePlay() {
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.playstation.remoteplay")).setPackage("com.android.vending")
        for (i in listOfNotNull(remotePlay.intent(this), store)) {
            try { startActivity(i); return } catch (_: Exception) { }
        }
        message(getString(R.string.ps_missing), getString(R.string.ps_missing_text))
    }

    private fun pairController() {
        for (a in listOf(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS)) {
            try { startActivity(Intent(a)); return } catch (_: Exception) { }
        }
    }

    private fun open(g: Game) {
        val label = g.name.replace('\n', ' ')
        if (g.screen != null) { startActivity(Intent(this, g.screen)); return }
        loading(label, g.splash ?: g.art) { launch(g, label) }
    }

    private fun launch(g: Game, label: String) {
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
