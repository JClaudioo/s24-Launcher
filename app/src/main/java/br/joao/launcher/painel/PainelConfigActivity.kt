package br.joao.launcher.painel

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import br.joao.launcher.LauncherApp
import br.joao.launcher.data.AppRepository
import br.joao.launcher.data.FinancasPrefs

/** Tela de configuração do painel lateral (estilo Café). */
class PainelConfigActivity : ComponentActivity() {

    private val todosApps by lazy {
        runCatching {
            AppRepository(this).load()
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Tela() }
    }

    override fun onResume() {
        super.onResume()
        // se ele voltou das permissões com o painel ligado, garante que subiu
        if (PainelPrefs.ativo(this)) PainelService.garantir(this)
    }

    private fun ligarOuDesligar(ligar: Boolean) {
        PainelPrefs.setAtivo(this, ligar)
        if (ligar) {
            if (Settings.canDrawOverlays(this)) {
                PainelService.garantir(this)
            } else {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                )
            }
        } else {
            startService(Intent(this, PainelService::class.java).setAction(PainelService.ACTION_DESLIGAR))
        }
    }

    private fun aplicarAlca() {
        // recria a alça na nova posição/lado, se o painel estiver ligado
        if (PainelPrefs.ativo(this) && Settings.canDrawOverlays(this)) {
            startService(Intent(this, PainelService::class.java).setAction(PainelService.ACTION_RECRIAR))
        }
    }

    /** Abre a tela do sistema para liberar o acesso a todos os arquivos (pasta do Syncthing). */
    private fun abrirAcessoArquivos() {
        runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    // ---------- UI ----------

    @Composable
    private fun Tela() {
        var ligado by remember { mutableStateOf(PainelPrefs.ativo(this)) }
        var lado by remember { mutableStateOf(PainelPrefs.lado(this)) }
        var colunas by remember { mutableIntStateOf(PainelPrefs.colunas(this)) }
        var alcaPos by remember { mutableIntStateOf(PainelPrefs.alcaPos(this)) }
        var alpha by remember { mutableIntStateOf(PainelPrefs.alpha(this)) }
        var telaCheia by remember { mutableStateOf(PainelPrefs.sumirTelaCheia(this)) }
        var finSync by remember { mutableStateOf(FinancasPrefs.ativo(this)) }
        val selecionados = remember {
            PainelPrefs.apps(this).ifEmpty {
                PainelPrefs.padraoApps.filter { p -> todosApps.any { it.packageName == p } }
            }.toMutableStateList()
        }

        Box(Modifier.fillMaxSize().background(Bg)) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 24.dp, bottom = 32.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Painel lateral", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Switch(
                            checked = ligado,
                            onCheckedChange = { ligado = it; ligarOuDesligar(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Verde,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Chip,
                            ),
                        )
                    }
                }

                item { Rotulo("POSIÇÃO") }
                item {
                    Cartao {
                        Text("Lado da tela", color = Ink, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Segmentos(
                            listOf("Esquerda" to "start", "Direita" to "end"),
                            lado,
                        ) { lado = it; PainelPrefs.setLado(this@PainelConfigActivity, it); aplicarAlca() }
                        Spacer(Modifier.height(16.dp))
                        Text("Altura da alça", color = Ink, fontSize = 14.sp)
                        Slider(
                            value = alcaPos / 100f,
                            onValueChange = { alcaPos = (it * 100).toInt() },
                            onValueChangeFinished = { PainelPrefs.setAlcaPos(this@PainelConfigActivity, alcaPos); aplicarAlca() },
                            colors = coresSlider(),
                        )
                    }
                }

                item { Rotulo("APARÊNCIA") }
                item {
                    Cartao {
                        Text("Colunas", color = Ink, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Segmentos(
                            listOf("2" to "2", "3" to "3", "4" to "4"),
                            colunas.toString(),
                        ) { colunas = it.toInt(); PainelPrefs.setColunas(this@PainelConfigActivity, colunas) }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Transparência", color = Ink, fontSize = 14.sp)
                            Spacer(Modifier.weight(1f))
                            Text(if (alpha >= 0xF4) "pouca" else if (alpha >= 0xE0) "média" else "alta", color = Sub, fontSize = 13.sp)
                        }
                        Slider(
                            value = (0xFF - alpha) / 63f,
                            onValueChange = { alpha = (0xFF - (it * 63).toInt()).coerceIn(0xC0, 0xFF) },
                            onValueChangeFinished = { PainelPrefs.setAlpha(this@PainelConfigActivity, alpha) },
                            colors = coresSlider(),
                        )
                    }
                }

                item { Rotulo("COMPORTAMENTO") }
                item {
                    Cartao {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Sumir em tela cheia", color = Ink, fontSize = 14.sp)
                                Text("Esconde a alça em jogos e vídeos", color = Sub, fontSize = 12.sp)
                            }
                            Switch(
                                checked = telaCheia,
                                onCheckedChange = { telaCheia = it; PainelPrefs.setSumirTelaCheia(this@PainelConfigActivity, it); aplicarAlca() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White, checkedTrackColor = Verde,
                                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Chip,
                                ),
                            )
                        }
                    }
                }

                item { Rotulo("FINANÇAS NO PC") }
                item {
                    Cartao {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Sincronizar com o PC", color = Ink, fontSize = 14.sp)
                                Text("Lançar e ver faturas pela ilha (Syncthing)", color = Sub, fontSize = 12.sp)
                            }
                            Switch(
                                checked = finSync,
                                onCheckedChange = {
                                    finSync = it
                                    FinancasPrefs.setAtivo(this@PainelConfigActivity, it)
                                    (application as? LauncherApp)?.atualizarFinancasSync()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White, checkedTrackColor = Verde,
                                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Chip,
                                ),
                            )
                        }
                        if (finSync) {
                            Spacer(Modifier.height(14.dp))
                            Text("Pasta (configure a mesma no Syncthing):", color = Sub, fontSize = 12.sp)
                            Text(FinancasPrefs.pasta(this@PainelConfigActivity), color = Ink, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 2.dp))
                            Spacer(Modifier.height(12.dp))
                            val temAcesso = Environment.isExternalStorageManager()
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(if (temAcesso) Chip else Accent)
                                    .clickable { abrirAcessoArquivos() }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (temAcesso) "Acesso aos arquivos concedido" else "Dar acesso aos arquivos",
                                    color = if (temAcesso) Sub else OnAccent, fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                item { Rotulo("APPS DO PAINEL") }
                items(todosApps, key = { it.packageName }) { app ->
                    val marcado = selecionados.contains(app.packageName)
                    LinhaApp(app.label, iconeApp(app.packageName), marcado) {
                        if (marcado) selecionados.remove(app.packageName) else selecionados.add(app.packageName)
                        PainelPrefs.setApps(this@PainelConfigActivity, selecionados.toList())
                    }
                }
            }
        }
    }

    @Composable
    private fun Rotulo(t: String) =
        Text(t, color = Sub, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp))

    @Composable
    private fun Cartao(conteudo: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(14.dp))
                .background(Card).padding(14.dp),
            content = conteudo,
        )
    }

    @Composable
    private fun Segmentos(opcoes: List<Pair<String, String>>, atual: String, aoEscolher: (String) -> Unit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opcoes.forEach { (texto, valor) ->
                val sel = valor == atual
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (sel) Accent else Chip)
                        .clickable { aoEscolher(valor) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(texto, color = if (sel) OnAccent else Sub, fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
    }

    @Composable
    private fun LinhaApp(nome: String, icone: Drawable?, marcado: Boolean, aoTocar: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { aoTocar() }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) {
                Image(icone.toBitmap(96, 96).asImageBitmap(), null, Modifier.size(34.dp))
            } else {
                Spacer(Modifier.size(34.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(nome, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Checkbox(
                checked = marcado,
                onCheckedChange = { aoTocar() },
                colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = OnAccent, uncheckedColor = Sub),
            )
        }
    }

    @Composable
    private fun coresSlider() = SliderDefaults.colors(
        thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Chip,
    )

    private fun iconeApp(pkg: String): Drawable? = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()

    companion object {
        // Só modo escuro (Teatro), igual o painel.
        private val Bg = Color(0xFF1E2025)
        private val Card = Color(0xFF272A30)
        private val Ink = Color(0xFFF0F1F3)
        private val Sub = Color(0xFFA6ABB5)
        private val Chip = Color(0xFF343945)
        private val Accent = Color(0xFFFFCF4A)
        private val OnAccent = Color(0xFF1E2025)
        private val Verde = Color(0xFF5BBE8A)
    }
}
