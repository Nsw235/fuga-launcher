package tv.fuga.launcher

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import kotlin.math.min

/** Roulette européenne en jetons fictifs. */
class RouletteActivity : CasinoActivity() {
    private class Cell(val key: String, val x: Float, val y: Float, val w: Float)

    private val cells = mutableListOf<Cell>()
    private val badges = mutableListOf<TextView>()
    private val bets = linkedMapOf<String, Int>()
    private var chip = 10
    private var angle = 0f
    private var spinning: ValueAnimator? = null
    /** Solde affiché pendant que la roue tourne : le gain est déjà enregistré, mais pas encore montré. */
    private var shown: Int? = null
    private var status = ""
    private lateinit var wheel: WheelView
    private lateinit var statusText: TextView
    private lateinit var chipButton: TextView
    private lateinit var spinButton: TextView

    override fun onDestroy() { spinning?.cancel(); super.onDestroy() }

    override fun build() {
        spinning?.end()
        header(R.string.roulette)
        cells.clear()
        badges.clear()
        if (status.isEmpty()) status = getString(R.string.place_bets)
        wheel = WheelView(this).apply { rotation = angle }
        stage.place(wheel, 70f, 190f, 620f, 620f)
        stage.place(WheelMarker(this), 70f, 190f, 620f, 620f)
        statusText = TextView(this).styled(40f, medium, Gravity.CENTER_HORIZONTAL)
        stage.place(statusText, 40f, 840f, 680f, 60f)

        val outside = 0xFF0D0F11.toInt()
        for (row in 0..2) for (col in 0..11) {
            val n = col * 3 + 3 - row
            cell("n$n", n.toString(), 840f + col * 76, 200f + row * 106, 72f, 102f, WheelView.cellColor(n), 34f)
        }
        val zero = cell("n0", "0", 760f, 200f, 76f, 314f, WheelView.cellColor(0), 34f)
        listOf(R.string.dozen1, R.string.dozen2, R.string.dozen3).forEachIndexed { i, s ->
            cell("d$i", getString(s), 840f + i * 304, 526f, 300f, 86f, outside, 30f)
        }
        listOf(
            Triple("low", R.string.low, outside), Triple("even", R.string.even, outside),
            Triple("red", R.string.red, WheelView.cellColor(1)), Triple("black", R.string.black, WheelView.cellColor(2)),
            Triple("odd", R.string.odd, outside), Triple("high", R.string.high, outside)
        ).forEachIndexed { i, (key, s, color) ->
            cell(key, getString(s), 840f + i * 152, 620f, 148f, 86f, color, 30f)
        }
        chipButton = buttonAt("", 760f, 800f, 250f, 92f) { if (idle()) { chip = when (chip) { 10 -> 50; 50 -> 100; else -> 10 }; refresh() } }
        buttonAt(getString(R.string.clear), 1030f, 800f, 230f, 92f) {
            if (idle()) { bets.clear(); status = getString(R.string.place_bets); refresh() }
        }
        spinButton = buttonAt("", 1280f, 800f, 300f, 92f, onClick = ::spin)
        buttonAt(getString(R.string.quit), 1600f, 800f, 230f, 92f) { finish() }
        refresh()
        zero.requestFocus()
    }

    private fun idle() = spinning == null

    private fun cell(key: String, label: String, x: Float, y: Float, w: Float, h: Float, color: Int, size: Float): TextView {
        fun shape(stroke: Int, width: Float) = GradientDrawable().apply {
            setColor(color); cornerRadius = 6 * k; setStroke(px(width).coerceAtLeast(1), stroke)
        }
        val bg = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE, 5f))
            addState(intArrayOf(), shape(0xFF3A3C40.toInt(), 3f))
        }
        val v = focusable(TextView(this).styled(size, medium, Gravity.CENTER_HORIZONTAL), bg)
        v.text = label
        v.maxLines = 1
        v.setOnClickListener { place(key) }
        stage.place(v, x, y, w, h)
        cells += Cell(key, x, y, w)
        return v
    }

    private fun onTable() = bets.values.sum()

    private fun place(key: String) {
        if (!idle()) return
        val amount = min(chip, prefs.chips - onTable())
        if (amount <= 0) return
        bets[key] = (bets[key] ?: 0) + amount
        status = getString(R.string.total_bet, number(onTable()))
        refresh()
    }

    private fun spin() {
        if (!idle()) return
        if (bets.isEmpty()) {
            if (prefs.chips <= 0) {
                prefs.chips = Prefs.START_CHIPS
                status = getString(R.string.refilled)
            } else {
                status = getString(R.string.place_bets)
            }
            refresh()
            return
        }
        val n = Roulette.spin()
        val won = bets.entries.sumOf { (key, v) -> v * Roulette.returns(key, n) }
        val left = prefs.chips - onTable()
        prefs.chips = left + won // enregistré tout de suite : quitter ne change pas le résultat
        shown = left
        status = getString(R.string.no_more_bets)
        val from = angle
        val target = -Roulette.WHEEL.indexOf(n) * 360f / 37
        val to = from + ((target - from) % 360f) - 360f * 6
        spinning = ValueAnimator.ofFloat(from, to).apply {
            duration = 5000
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener { angle = it.animatedValue as Float; wheel.rotation = angle }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    angle = to % 360f
                    wheel.rotation = angle
                    spinning = null
                    shown = null
                    bets.clear()
                    val name = when {
                        n == 0 -> "0"
                        Roulette.isRed(n) -> "$n ${getString(R.string.red).lowercase()}"
                        else -> "$n ${getString(R.string.black).lowercase()}"
                    }
                    status = if (won > 0) getString(R.string.result_win, name, number(won))
                    else getString(R.string.result_lose, name)
                    refresh()
                }
            })
        }
        refresh()
        spinning?.start()
    }

    private fun refresh() {
        showBalance(shown ?: (prefs.chips - onTable()))
        statusText.text = status
        chipButton.text = getString(R.string.chip_value, chip)
        spinButton.setText(if (prefs.chips <= 0 && bets.isEmpty() && idle()) R.string.refill else R.string.spin)
        badges.forEach(stage::removeView)
        badges.clear()
        cells.forEach { c ->
            val v = bets[c.key] ?: return@forEach
            val b = TextView(this).styled(20f, medium, Gravity.CENTER_HORIZONTAL).apply {
                text = v.toString()
                maxLines = 1
                setTextColor(0xFF111111.toInt())
                background = GradientDrawable().apply {
                    setColor(0xFFF2F2F3.toInt()); cornerRadius = 23 * k; setStroke(px(4f).coerceAtLeast(1), 0xFF8F939B.toInt())
                }
            }
            val w = if (v >= 1000) 62f else 46f
            stage.place(b, c.x + c.w + 8f - w, c.y - 12f, w, 46f)
            badges += b
        }
    }
}
