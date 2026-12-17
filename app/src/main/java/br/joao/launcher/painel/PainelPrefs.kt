package br.joao.launcher.painel

import android.content.Context

/** Ajustes do painel lateral. Simples por enquanto; a tela de config vem depois. */
object PainelPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("painel", Context.MODE_PRIVATE)

    fun ativo(c: Context) = sp(c).getBoolean("ativo", true)
    fun setAtivo(c: Context, v: Boolean) = sp(c).edit().putBoolean("ativo", v).apply()

    /** "end" (direita) por padrão; "start" seria a esquerda. */
    fun lado(c: Context): String = sp(c).getString("lado", "end") ?: "end"
    fun setLado(c: Context, v: String) = sp(c).edit().putString("lado", v).apply()

    /** Transparência do painel: 0..255 (quanto maior, mais opaco). Começa bem opaco. */
    fun alpha(c: Context): Int = sp(c).getInt("alpha", 0xF0)
    fun setAlpha(c: Context, v: Int) = sp(c).edit().putInt("alpha", v.coerceIn(0xC0, 0xFF)).apply()

    /** Colunas da grade (2 por padrão; 3 deixa o painel mais largo). */
    fun colunas(c: Context): Int = sp(c).getInt("colunas", 2).coerceIn(2, 4)
    fun setColunas(c: Context, v: Int) = sp(c).edit().putInt("colunas", v.coerceIn(2, 4)).apply()

    /** Posição vertical da alça: 0 (topo) a 100 (base); 50 = meio. */
    fun alcaPos(c: Context): Int = sp(c).getInt("alca_pos", 50).coerceIn(0, 100)
    fun setAlcaPos(c: Context, v: Int) = sp(c).edit().putInt("alca_pos", v.coerceIn(0, 100)).apply()

    /** Esconde a alça quando um app está em tela cheia (jogos, vídeo). */
    fun sumirTelaCheia(c: Context) = sp(c).getBoolean("sumir_tela_cheia", true)
    fun setSumirTelaCheia(c: Context, v: Boolean) = sp(c).edit().putBoolean("sumir_tela_cheia", v).apply()

    /** Apps escolhidos (pacotes, em ordem). Vazio = usa a lista padrão. */
    fun apps(c: Context): List<String> =
        sp(c).getString("apps", "")!!.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    fun setApps(c: Context, pkgs: List<String>) =
        sp(c).edit().putString("apps", pkgs.joinToString("\n")).apply()

    /** Lista padrão enquanto ele não escolhe (só entra o que estiver instalado). */
    val padraoApps = listOf(
        "com.whatsapp",
        "com.anthropic.claude",
        "com.sec.android.app.camera",
        "com.sec.android.app.popupcalculator",
        "com.android.chrome",
        "com.spotify.music",
    )
}
