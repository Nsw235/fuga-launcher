package tv.fuga.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CasinoRulesTest {
    private fun c(vararg r: Int) = r.map { Card(it, 0) }
    /** Cartes dans l'ordre de distribution : joueur, croupier, joueur, croupier, puis tirages. */
    private fun game(vararg r: Int) = Blackjack(c(*r).reversed().toMutableList())

    @Test fun rouletteHasSameHouseEdgeOnEveryBet() {
        assertEquals((0..36).toList(), Roulette.WHEEL.sorted())
        val bets = (0..36).map { "n$it" } + listOf("d0", "d1", "d2", "low", "high", "even", "odd", "red", "black")
        bets.forEach { b -> assertEquals(b, 36, (0..36).sumOf { Roulette.returns(b, it) }) }
    }

    @Test fun handTotals() {
        assertEquals(21, Blackjack.total(c(1, 13)))
        assertEquals(21, Blackjack.total(c(1, 1, 9)))
        assertEquals(12, Blackjack.total(c(1, 1, 10)))
        assertEquals(26, Blackjack.total(c(12, 11, 6)))
        assertEquals(52, Blackjack.newDeck().toSet().size)
    }

    @Test fun payouts() {
        val bj = game(1, 5, 13, 9).apply { deal(50) }
        assertEquals(Blackjack.Result.BLACKJACK, bj.result); assertEquals(125, bj.payout())
        val push = game(1, 1, 13, 13).apply { deal(50) }
        assertEquals(50, push.payout())
        val bust = game(10, 5, 6, 9, 10).apply { deal(50); hit() }
        assertEquals(Blackjack.Result.BUST, bust.result); assertEquals(0, bust.payout())
        val dbl = game(6, 10, 5, 7, 9).apply { deal(50); double() }
        assertEquals(100, dbl.bet); assertEquals(200, dbl.payout())
        val draws = game(10, 10, 9, 6, 10).apply { deal(50); stand() }
        assertEquals(3, draws.dealer.size); assertEquals(Blackjack.Result.WIN, draws.result)
        assertFalse(draws.playing)
    }
}
