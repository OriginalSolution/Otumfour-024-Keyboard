package gh.otumfour.o24.ime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.ContextCompat
import gh.otumfour.o24.R

/**
 * Traditional Adinkra marks as hand-authored gold vector paths.
 * No photographs and no people. Each mark has a gold-on-clear form
 * and a gold-on-black form.
 */
object Adinkra {
    data class Symbol(val id: String, val name: String, val meaning: String)

    val all: List<Symbol> = listOf(
        Symbol("gye-nyame", "Gye Nyame", "Except God. Nothing is greater."),
        Symbol("sankofa", "Sankofa", "Go back and fetch it. Learn from what came before."),
        Symbol("dwennimmen", "Dwennimmen", "Ram's horns. Strength together with humility."),
        Symbol("adinkrahene", "Adinkrahene", "Chief of the Adinkra marks. Greatness and leadership."),
        Symbol("akoma", "Akoma", "The heart. Patience, goodwill, and endurance."),
        Symbol("nyame-dua", "Nyame Dua", "God's tree. God's presence and protection."),
        Symbol("fawohodie", "Fawohodie", "Independence and freedom."),
        Symbol("funtunfunefu", "Funtunfunefu Denkyemfunefu", "Siamese crocodiles. Unity in diversity."),
        Symbol("mate-masie", "Mate Masie", "What I hear, I keep. Wisdom and prudence."),
        Symbol("nkyinkyim", "Nkyinkyim", "Twistings. Initiative, dynamism, and versatility."),
        Symbol("ese-ne-tekrema", "Ese Ne Tekrema", "The teeth and the tongue. Friendship and interdependence."),
        Symbol("aya", "Aya", "The fern. Endurance and resourcefulness."),
        Symbol("bese-saka", "Bese Saka", "A bunch of cola nuts. Affluence, power, and abundance."),
        Symbol("duafe", "Duafe", "The wooden comb. Beauty, cleanliness, and care."),
        Symbol("hye-won-hye", "Hye Won Hye", "That which does not burn. Imperishability."),
        Symbol("osram-ne-nsoromma", "Osram Ne Nsoromma", "The moon and the star. Love, faith, and harmony."),
        Symbol("nea-onnim", "Nea Onnim", "He who does not know. Lifelong learning."),
        Symbol("akoben", "Akoben", "The war horn. Vigilance and a call to action."),
        Symbol("epa", "Epa", "Handcuffs. Law, justice, and slavery's warning."),
        Symbol("mpatapo", "Mpatapo", "The knot of reconciliation. Peacemaking."),
        Symbol("owo-foro-adobe", "Owo Foro Adobe", "A snake climbing the raffia tree. Steadfastness."),
        Symbol("nsoromma", "Nsoromma", "Child of the heavens. Guardianship."),
        Symbol("kintinkantan", "Kintinkantan", "Puffed-up pride. A warning against arrogance."),
        Symbol("wawa-aba", "Wawa Aba", "The seed of the wawa tree. Hardiness and perseverance."),
    )

    private val vectors: Map<String, Int> = mapOf(
        "gye-nyame" to R.drawable.adinkra_gye_nyame,
        "sankofa" to R.drawable.adinkra_sankofa,
        "dwennimmen" to R.drawable.adinkra_dwennimmen,
        "adinkrahene" to R.drawable.adinkra_adinkrahene,
        "akoma" to R.drawable.adinkra_akoma,
        "nyame-dua" to R.drawable.adinkra_nyame_dua,
        "fawohodie" to R.drawable.adinkra_fawohodie,
        "funtunfunefu" to R.drawable.adinkra_funtunfunefu,
        "mate-masie" to R.drawable.adinkra_mate_masie,
        "nkyinkyim" to R.drawable.adinkra_nkyinkyim,
        "ese-ne-tekrema" to R.drawable.adinkra_ese_ne_tekrema,
        "aya" to R.drawable.adinkra_aya,
        "bese-saka" to R.drawable.adinkra_bese_saka,
        "duafe" to R.drawable.adinkra_duafe,
        "hye-won-hye" to R.drawable.adinkra_hye_won_hye,
        "osram-ne-nsoromma" to R.drawable.adinkra_osram_ne_nsoromma,
        "nea-onnim" to R.drawable.adinkra_nea_onnim,
        "akoben" to R.drawable.adinkra_akoben,
        "epa" to R.drawable.adinkra_epa,
        "mpatapo" to R.drawable.adinkra_mpatapo,
        "owo-foro-adobe" to R.drawable.adinkra_owo_foro_adobe,
        "nsoromma" to R.drawable.adinkra_nsoromma,
        "kintinkantan" to R.drawable.adinkra_kintinkantan,
        "wawa-aba" to R.drawable.adinkra_wawa_aba,
    )

    fun byId(id: String): Symbol? = all.firstOrNull { it.id == id }

    fun bitmap(context: Context, id: String, size: Int, onBlack: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (onBlack) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#12110E") }
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.12f, size * 0.12f, fill)
        }
        val drawable = vectors[id]?.let { ContextCompat.getDrawable(context, it) } ?: return bitmap
        val inset = (size * 0.06f).toInt()
        drawable.setBounds(inset, inset, size - inset, size - inset)
        drawable.draw(canvas)
        return bitmap
    }
}
