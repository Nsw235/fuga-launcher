package tv.fuga.launcher

import android.view.Gravity
import android.widget.TextView
import java.text.NumberFormat
import java.util.Locale

/** En-tête commun : titre du jeu, solde de jetons fictifs. */
abstract class CasinoActivity : StageActivity() {
    private lateinit var balance: TextView

    protected fun number(n: Int): String =
        NumberFormat.getIntegerInstance(Locale.forLanguageTag(prefs.language)).format(n)

    protected fun header(title: Int) {
        plainStage(62f)
        stage.place(TextView(this).styled(44f, medium).apply { setText(title) }, 400f, 55f, 500f, 64f)
        balance = TextView(this).styled(44f, medium, Gravity.END)
        stage.place(balance, 1230f, 42f, 600f, 56f)
        stage.place(TextView(this).styled(30f, regular, Gravity.END).apply {
            setText(R.string.fake_chips)
            setTextColor(MUTED)
        }, 1230f, 98f, 600f, 42f)
    }

    protected fun showBalance(n: Int) { balance.text = getString(R.string.chips, number(n)) }
}
