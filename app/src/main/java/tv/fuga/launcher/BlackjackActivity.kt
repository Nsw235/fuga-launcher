package tv.fuga.launcher

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** Blackjack en jetons fictifs : le croupier s'arrête à 17, le blackjack paie 3 pour 2. */
class BlackjackActivity : CasinoActivity() {
    private var game = Blackjack()
    private var bet = 50
    private var status = ""
    private val dynamic = mutableListOf<View>()
    private var focusKey = ""

    /** Pendant une main, Retour est ignoré pour ne pas perdre sa mise par erreur. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (!game.playing) finish() }

    override fun build() {
        header(R.string.blackjack)
        dynamic.clear()
        if (status.isEmpty() && !game.playing) status = getString(R.string.choose_bet)
        refresh()
    }

    private fun maxBet() = (prefs.chips / 10 * 10).coerceAtMost(500)

    private fun deal() {
        bet = bet.coerceIn(10, maxBet())
        prefs.chips -= bet
        game = Blackjack()
        game.deal(bet)
        after()
    }

    private fun double() {
        if (!canDouble()) return
        prefs.chips -= game.bet
        game.double()
        after()
    }

    private fun canDouble() = game.player.size == 2 && prefs.chips >= game.bet

    private fun after() {
        status = when (game.result) {
            null -> ""
            Blackjack.Result.BUST -> getString(R.string.bust)
            Blackjack.Result.BLACKJACK -> getString(R.string.bj_win)
            Blackjack.Result.DEALER_BLACKJACK -> getString(R.string.bj_dealer)
            Blackjack.Result.WIN -> getString(R.string.win)
            Blackjack.Result.PUSH -> getString(R.string.push)
            Blackjack.Result.LOSE -> getString(R.string.lose)
        }
        if (game.result != null) {
            prefs.chips += game.payout()
            if (prefs.chips >= 10) bet = bet.coerceAtMost(maxBet())
        }
        refresh()
    }

    private fun refresh() {
        dynamic.forEach(stage::removeView)
        dynamic.clear()
        showBalance(prefs.chips)
        val playing = game.playing
        if (game.player.isNotEmpty()) {
            line(if (playing) getString(R.string.dealer) else getString(R.string.dealer_total, Blackjack.total(game.dealer)), 185f)
            line(getString(R.string.you_total, Blackjack.total(game.player), game.bet), 843f)
        }
        hand(game.dealer, 215f, playing)
        hand(game.player, 570f, false)
        add(TextView(this).styled(48f, medium, Gravity.CENTER_HORIZONTAL).apply { text = status }, 260f, 480f, 1400f, 66f)
        buttons(playing)
    }

    private fun add(v: View, x: Float, y: Float, w: Float, h: Float) {
        stage.place(v, x, y, w, h)
        dynamic += v
    }

    private fun line(s: String, centerY: Float) =
        add(TextView(this).styled(30f, regular, Gravity.CENTER_HORIZONTAL).apply { text = s; setTextColor(MUTED) },
            460f, centerY - 22f, 1000f, 44f)

    private fun hand(cards: List<Card>, y: Float, hideSecond: Boolean) {
        val left = 960f - (cards.size * 186f - 16f) / 2
        cards.forEachIndexed { i, c -> add(card(c, hideSecond && i == 1), left + i * 186f, y, 170f, 240f) }
    }

    private fun card(c: Card, hidden: Boolean): View {
        val v = FrameLayout(this)
        v.background = GradientDrawable().apply {
            cornerRadius = 14 * k
            setColor(if (hidden) 0xFF101216.toInt() else 0xFFF4F4F5.toInt())
            if (hidden) setStroke(px(5f).coerceAtLeast(1), 0xFFF4F4F5.toInt())
        }
        if (hidden) {
            v.place(image(R.drawable.logo_crown), 30f, 74f, 110f, 91.5f)
            return v
        }
        val color = if (c.suit % 2 == 1) 0xFFB3202B.toInt() else 0xFF15171B.toInt()
        val rank = when (c.rank) {
            1 -> "A"
            11 -> getString(R.string.card_jack)
            12 -> getString(R.string.card_queen)
            13 -> getString(R.string.card_king)
            else -> c.rank.toString()
        }
        v.place(TextView(this).styled(46f, medium).apply { text = rank; setTextColor(color) }, 16f, 8f, 100f, 56f)
        v.place(TextView(this).styled(104f, regular, Gravity.END).apply {
            text = "${"♠♥♣♦"[c.suit]}\uFE0E"
            setTextColor(color)
            maxLines = 1
        }, 20f, 110f, 132f, 124f)
        return v
    }

    private class Choice(val key: String, val label: String, val w: Float = 260f, val on: Boolean = true, val run: () -> Unit)

    private fun buttons(playing: Boolean) {
        val quit = Choice("quit", getString(R.string.quit)) { finish() }
        val list = when {
            playing -> listOf(
                Choice("hit", getString(R.string.hit)) { game.hit(); after() },
                Choice("stand", getString(R.string.stand)) { game.stand(); after() },
                Choice("double", getString(R.string.double_down), on = canDouble(), run = ::double)
            )
            prefs.chips < 10 -> listOf(
                Choice("refill", getString(R.string.refill)) {
                    prefs.chips = Prefs.START_CHIPS; bet = 50; status = getString(R.string.refilled); refresh()
                }, quit
            )
            else -> listOf(
                Choice("less", getString(R.string.bet_less)) { bet = (bet - 10).coerceAtLeast(10); refresh() },
                Choice("deal", getString(R.string.deal, bet), 400f, run = ::deal),
                Choice("more", getString(R.string.bet_more)) { bet = (bet + 10).coerceAtMost(maxBet()); refresh() },
                quit
            )
        }
        var x = 960f - (list.sumOf { (it.w + 20f).toDouble() }.toFloat() - 20f) / 2
        val views = list.map { c ->
            val b = buttonAt(c.label, x, 900f, c.w, 92f) { focusKey = c.key; c.run() }
            if (!c.on) b.alpha = .35f
            dynamic += b
            x += c.w + 20f
            b
        }
        val wanted = list.indexOfFirst { it.key == focusKey }
        val fallback = list.indexOfFirst { it.key == "deal" }.coerceAtLeast(0)
        views[if (wanted >= 0) wanted else fallback].requestFocus()
    }
}
