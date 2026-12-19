package tv.fuga.launcher

import java.security.SecureRandom

/** Règles des jeux FUGA, en jetons fictifs. Sans dépendance Android, donc testables seules. */
object Roulette {
    /** Ordre des cases d'une roulette européenne. */
    val WHEEL = intArrayOf(
        0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
        5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
    )
    private val RED = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
    private val random = SecureRandom()

    fun isRed(n: Int) = n in RED
    fun spin() = random.nextInt(37)

    /** Total rendu pour 1 jeton misé, mise comprise. Paris : n0..n36, d0..d2, low, high, even, odd, red, black. */
    fun returns(bet: String, n: Int): Int = when (bet) {
        "low" -> if (n in 1..18) 2 else 0
        "high" -> if (n in 19..36) 2 else 0
        "even" -> if (n > 0 && n % 2 == 0) 2 else 0
        "odd" -> if (n % 2 == 1) 2 else 0
        "red" -> if (isRed(n)) 2 else 0
        "black" -> if (n > 0 && !isRed(n)) 2 else 0
        else -> {
            val v = bet.drop(1).toInt()
            if (bet[0] == 'n') (if (v == n) 36 else 0) else (if (n > 0 && (n - 1) / 12 == v) 3 else 0)
        }
    }
}

/** rank : 1 = as, 11 = valet, 12 = dame, 13 = roi. suit : 0 pique, 1 coeur, 2 trèfle, 3 carreau. */
data class Card(val rank: Int, val suit: Int)

class Blackjack(private var deck: MutableList<Card> = newDeck()) {
    enum class Result { BUST, BLACKJACK, DEALER_BLACKJACK, WIN, PUSH, LOSE }

    val player = mutableListOf<Card>()
    val dealer = mutableListOf<Card>()
    var bet = 0
        private set
    var result: Result? = null
        private set
    val playing get() = player.isNotEmpty() && result == null

    fun deal(amount: Int) {
        bet = amount
        repeat(2) { player += draw(); dealer += draw() }
        if (total(player) == 21 || total(dealer) == 21) settle()
    }

    fun hit() {
        player += draw()
        if (total(player) > 21) settle() else if (total(player) == 21) stand()
    }

    fun stand() {
        while (total(dealer) < 17) dealer += draw()
        settle()
    }

    fun double() {
        bet *= 2
        player += draw()
        if (total(player) > 21) settle() else stand()
    }

    /** Jetons rendus au joueur, mise comprise. */
    fun payout() = when (result) {
        Result.BLACKJACK -> bet * 5 / 2
        Result.WIN -> bet * 2
        Result.PUSH -> bet
        else -> 0
    }

    private fun draw() = deck.removeAt(deck.size - 1)

    private fun settle() {
        val p = total(player)
        val d = total(dealer)
        val pb = p == 21 && player.size == 2
        val db = d == 21 && dealer.size == 2
        result = when {
            p > 21 -> Result.BUST
            pb && !db -> Result.BLACKJACK
            db && !pb -> Result.DEALER_BLACKJACK
            d > 21 || p > d -> Result.WIN
            p == d -> Result.PUSH
            else -> Result.LOSE
        }
    }

    companion object {
        fun newDeck(): MutableList<Card> =
            (0..3).flatMap { s -> (1..13).map { Card(it, s) } }.toMutableList().apply { shuffle(SecureRandom()) }

        fun total(hand: List<Card>): Int {
            var t = hand.sumOf { if (it.rank == 1) 11 else minOf(it.rank, 10) }
            var aces = hand.count { it.rank == 1 }
            while (t > 21 && aces-- > 0) t -= 10
            return t
        }
    }
}
