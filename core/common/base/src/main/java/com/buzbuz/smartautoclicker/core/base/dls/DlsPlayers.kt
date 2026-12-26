package com.buzbuz.smartautoclicker.core.base.dls

import android.content.Context
import java.text.Normalizer

data class DlsPlayer(val name: String, val rating: Int, val position: String) {
    val id: String get() = "$name|$rating"
    val label: String get() = "$name  ·  $rating  ·  $position"
}

/** Upper case, without accents nor punctuation, so typed and OCR texts can be compared. */
fun normalizeDlsText(text: String): String =
    Normalizer.normalize(text.uppercase().replace("Ø", "O"), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^A-Z0-9 ]"), " ")
        .replace(Regex(" +"), " ")
        .trim()

/** The players the user wants to buy. */
object DlsShopStore {
    private const val PREFS = "dls_shop"
    private const val KEY_WANTED = "wanted"
    private const val KEY_BOUGHT = "bought"

    fun getWantedIds(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_WANTED, emptySet()).orEmpty().toSet()

    fun setWantedIds(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_WANTED, ids.toSet()).apply()
    }

    fun getWanted(context: Context): List<DlsPlayer> {
        val ids = getWantedIds(context)
        return DLS_PLAYERS.filter { it.id in ids }
    }

    /** A player bought by the shop, with the price paid and the time of purchase (epoch ms). */
    data class Bought(val player: DlsPlayer, val price: Int, val timeMs: Long)

    fun getBought(context: Context): List<Bought> =
        rawBought(context).mapNotNull { entry ->
            val parts = entry.split('#')
            val player = DLS_PLAYERS.firstOrNull { it.id == parts.getOrNull(0) } ?: return@mapNotNull null
            Bought(player, parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.getOrNull(2)?.toLongOrNull() ?: 0L)
        }.sortedByDescending { it.timeMs }

    /** Moves a player from the wanted list to the bought list, so the shop never searches for him again. */
    fun markBought(context: Context, player: DlsPlayer, price: Int) {
        val wanted = getWantedIds(context) - player.id
        val bought = rawBought(context).filterNot { it.startsWith("${player.id}#") }.toSet() +
            "${player.id}#$price#${System.currentTimeMillis()}"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_WANTED, wanted)
            .putStringSet(KEY_BOUGHT, bought)
            .apply()
    }

    /** Removes a player from the bought list, so he can be searched for again. */
    fun clearBought(context: Context, player: DlsPlayer) {
        val bought = rawBought(context).filterNot { it.startsWith("${player.id}#") }.toSet()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_BOUGHT, bought)
            .apply()
    }

    private fun rawBought(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_BOUGHT, emptySet()).orEmpty().toSet()
}

val DLS_PLAYERS: List<DlsPlayer> = listOf(
    DlsPlayer("AKANJI", 80, "CB"),
    DlsPlayer("BARRIOS", 80, "CM"),
    DlsPlayer("SILVA", 80, "CM"),
    DlsPlayer("CALAFIORI", 80, "LB"),
    DlsPlayer("CUNHA", 80, "SS"),
    DlsPlayer("DIOMANDE", 80, "LW"),
    DlsPlayer("DUMFRIES", 80, "RB"),
    DlsPlayer("DYBALA", 80, "SS"),
    DlsPlayer("EKITIKÉ", 80, "CF"),
    DlsPlayer("EZE", 80, "AM"),
    DlsPlayer("DE ARRASCAETA", 80, "AM"),
    DlsPlayer("GIBBS-WHITE", 80, "AM"),
    DlsPlayer("HANCKO", 80, "CB"),
    DlsPlayer("HINCAPIÉ", 80, "LB"),
    DlsPlayer("HJULMAND", 80, "DM"),
    DlsPlayer("HUIJSEN", 80, "CB"),
    DlsPlayer("ISCO", 80, "AM"),
    DlsPlayer("JAMES", 80, "RB"),
    DlsPlayer("CANCELO", 80, "LB"),
    DlsPlayer("FÉLIX", 80, "SS"),
    DlsPlayer("KONATÉ", 80, "CB"),
    DlsPlayer("MANCINI", 80, "CB"),
    DlsPlayer("MBEUMO", 80, "RW"),
    DlsPlayer("MERINO", 80, "CM"),
    DlsPlayer("KIM", 80, "CB"),
    DlsPlayer("ORBÁN", 80, "CB"),
    DlsPlayer("OYARZABAL", 80, "CF"),
    DlsPlayer("PICKFORD", 80, "GK"),
    DlsPlayer("LEÃO", 80, "LW"),
    DlsPlayer("RODRYGO", 80, "RW"),
    DlsPlayer("RÜDIGER", 80, "CB"),
    DlsPlayer("SAFONOV", 80, "GK"),
    DlsPlayer("SAIBARI", 80, "AM"),
    DlsPlayer("SUÁREZ", 80, "CF"),
    DlsPlayer("TIELEMANS", 80, "CM"),
    DlsPlayer("TRINCÃO", 80, "AM"),
    DlsPlayer("WILLIAMS", 80, "LW"),
    DlsPlayer("YILDIZ", 80, "SS"),
    DlsPlayer("ZACCAGNI", 80, "LW"),
    DlsPlayer("ZAÏRE-EMERY", 80, "CM"),
    DlsPlayer("ANDERSON", 81, "DM"),
    DlsPlayer("BARCOLA", 81, "LW"),
    DlsPlayer("CARNESECCHI", 81, "GK"),
    DlsPlayer("COSTA", 81, "GK"),
    DlsPlayer("DOKU", 81, "LW"),
    DlsPlayer("MILITÃO", 81, "CB"),
    DlsPlayer("GARCÍA", 81, "CB"),
    DlsPlayer("TORRES", 81, "CF"),
    DlsPlayer("FODEN", 81, "AM"),
    DlsPlayer("GAKPO", 81, "LW"),
    DlsPlayer("GORDON", 81, "LW"),
    DlsPlayer("GRAVENBERCH", 81, "DM"),
    DlsPlayer("GUÉHI", 81, "CB"),
    DlsPlayer("GYÖKERES", 81, "CF"),
    DlsPlayer("SON", 81, "CF"),
    DlsPlayer("ISAK", 81, "CF"),
    DlsPlayer("PEDRO", 81, "CF"),
    DlsPlayer("LOCATELLI", 81, "DM"),
    DlsPlayer("MAC ALLISTER", 81, "CM"),
    DlsPlayer("MALEN", 81, "CF"),
    DlsPlayer("OLMO", 81, "AM"),
    DlsPlayer("PAVLIDIS", 81, "CF"),
    DlsPlayer("PULISIC", 81, "RW"),
    DlsPlayer("NEVES", 81, "DM"),
    DlsPlayer("RABIOT", 81, "CM"),
    DlsPlayer("DIAS", 81, "CB"),
    DlsPlayer("SEMENYO", 81, "RW"),
    DlsPlayer("SVILAR", 81, "GK"),
    DlsPlayer("HERNANDEZ", 81, "LB"),
    DlsPlayer("TCHOUAMÉNI", 81, "DM"),
    DlsPlayer("TONALI", 81, "DM"),
    DlsPlayer("ALEXANDER-ARNOLD", 81, "RB"),
    DlsPlayer("SIMÓN", 81, "GK"),
    DlsPlayer("ZUBIMENDI", 81, "DM"),
    DlsPlayer("GÜLER", 82, "RM"),
    DlsPlayer("CHERKI", 82, "AM"),
    DlsPlayer("CUCURELLA", 82, "LB"),
    DlsPlayer("DE BRUYNE", 82, "AM"),
    DlsPlayer("FERNÁNDEZ", 82, "CM"),
    DlsPlayer("DE JONG", 82, "CM"),
    DlsPlayer("LÓPEZ", 82, "AM"),
    DlsPlayer("GVARDIOL", 82, "LB"),
    DlsPlayer("TIMBER", 82, "RB"),
    DlsPlayer("KOUNDÉ", 82, "RB"),
    DlsPlayer("LAIMER", 82, "RB"),
    DlsPlayer("SALAH", 82, "RW"),
    DlsPlayer("MARTÍNEZ", 82, "GK"),
    DlsPlayer("MODRIĆ", 82, "CM"),
    DlsPlayer("OBLAK", 82, "GK"),
    DlsPlayer("ØDEGAARD", 82, "AM"),
    DlsPlayer("PALMER", 82, "AM"),
    DlsPlayer("ROGERS", 82, "AM"),
    DlsPlayer("THURAM", 82, "CF"),
    DlsPlayer("XHAKA", 82, "DM"),
    DlsPlayer("ALISSON", 83, "GK"),
    DlsPlayer("BARELLA", 83, "CM"),
    DlsPlayer("BASTONI", 83, "CB"),
    DlsPlayer("BREMER", 83, "CB"),
    DlsPlayer("GUIMARAES", 83, "CM"),
    DlsPlayer("CAICEDO", 83, "DM"),
    DlsPlayer("ÇALHANOĞLU", 83, "DM"),
    DlsPlayer("CUBARSI", 83, "CB"),
    DlsPlayer("DOUÉ", 83, "RW"),
    DlsPlayer("RUIZ", 83, "CM"),
    DlsPlayer("GRIMALDO", 83, "LB"),
    DlsPlayer("GARCÍA", 83, "GK"),
    DlsPlayer("KOBEL", 83, "GK"),
    DlsPlayer("LLORENTE", 83, "RB"),
    DlsPlayer("MAIGNAN", 83, "GK"),
    DlsPlayer("MARQUINHOS", 83, "CB"),
    DlsPlayer("MCTOMINAY", 83, "CM"),
    DlsPlayer("SAKA", 83, "RW"),
    DlsPlayer("WIRTZ", 83, "AM"),
    DlsPlayer("COURTOIS", 84, "GK"),
    DlsPlayer("DIMARCO", 84, "LWB"),
    DlsPlayer("DONNARUMMA", 84, "GK"),
    DlsPlayer("ALVAREZ", 84, "CF"),
    DlsPlayer("NEVES", 84, "CM"),
    DlsPlayer("MARTÍNEZ", 84, "CF"),
    DlsPlayer("DÍAZ", 84, "LW"),
    DlsPlayer("MENDES", 84, "LB"),
    DlsPlayer("PAZ", 84, "AM"),
    DlsPlayer("PACHO", 84, "CB"),
    DlsPlayer("SALIBA", 84, "CB"),
    DlsPlayer("SZOBOSZLAI", 84, "CM"),
    DlsPlayer("UPAMECANO", 84, "CB"),
    DlsPlayer("VINI JR.", 84, "LW"),
    DlsPlayer("VAN DIJK", 84, "CB"),
    DlsPlayer("FERNANDES", 85, "AM"),
    DlsPlayer("BELLINGHAM", 85, "AM"),
    DlsPlayer("GABRIEL", 85, "CB"),
    DlsPlayer("HAKIMI", 85, "RB"),
    DlsPlayer("KVARATSKHELIA", 85, "LW"),
    DlsPlayer("DEMBÉLÉ", 85, "CF"),
    DlsPlayer("PEDRI", 85, "CM"),
    DlsPlayer("RAYA", 85, "GK"),
    DlsPlayer("RICE", 85, "DM"),
    DlsPlayer("RODRI", 85, "DM"),
    DlsPlayer("VALVERDE", 85, "CM"),
    DlsPlayer("VITINHA", 85, "CM"),
    DlsPlayer("HAALAND", 86, "CF"),
    DlsPlayer("KANE", 86, "CF"),
    DlsPlayer("YAMAL", 86, "RW"),
    DlsPlayer("MBAPPÉ", 86, "CF"),
    DlsPlayer("OLISE", 86, "RW"),
    DlsPlayer("RAPHINHA", 86, "CF"),
)
