package br.joao.launcher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Jogos seguidos (sininho). O São Paulo já vem seguido; tocar no sininho dele deixa de seguir.
 * Fica guardado até o dia dos jogos virar (2h).
 */
class Seguidos(context: Context) {
    private val prefs = context.getSharedPreferences("jogos_seguidos", Context.MODE_PRIVATE)
    private val _ids = MutableStateFlow(carregar())
    /** Muda a cada toque no sininho (as telas observam para redesenhar). */
    val ids: StateFlow<Set<String>> = _ids

    private fun carregar(): Set<String> {
        val dia = Jogos.today().toString()
        if (prefs.getString("dia", null) != dia) {
            prefs.edit().putString("dia", dia).putStringSet("ids", emptySet()).apply()
            return emptySet()
        }
        return prefs.getStringSet("ids", emptySet())!!.toSet()
    }

    private fun conferirDia() {
        if (prefs.getString("dia", null) != Jogos.today().toString()) _ids.value = carregar()
    }

    /** Jogo de um time sempre seguido (São Paulo, Liverpool…): o sininho já vem ligado. */
    private fun fixo(g: Game) = g.sport == Sport.FUTEBOL && (TimesFixos.de(g.a.name) != null || TimesFixos.de(g.b.name) != null)

    fun segue(g: Game): Boolean {
        conferirDia()
        val s = _ids.value
        return if (fixo(g)) "-${g.id}" !in s else g.id in s
    }

    fun alternar(g: Game) {
        conferirDia()
        val key = if (fixo(g)) "-${g.id}" else g.id
        val novo = _ids.value.toMutableSet().apply { if (!remove(key)) add(key) }
        _ids.value = novo
        prefs.edit().putString("dia", Jogos.today().toString()).putStringSet("ids", novo).apply()
    }

    /** Seguidos do dia: São Paulo primeiro, depois por horário. */
    fun de(games: List<Game>): List<Game> =
        games.filter { segue(it) }.sortedWith(compareBy<Game>({ if (it.isSaoPaulo) 0 else 1 }, { it.start }))
}
