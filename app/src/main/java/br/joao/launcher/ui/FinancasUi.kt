package br.joao.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.FinEstado
import br.joao.launcher.data.FinLancamento
import br.joao.launcher.data.FinResumo
import br.joao.launcher.data.Financas
import br.joao.launcher.data.FinancasRepository
import kotlinx.coroutines.launch

private val Chip = Color(0x14121417)
private const val OCULTO = "R$ •••"

// ------------------------------------------------------------------ pílula da tela inicial

/** Pílula "Finanças": toque = resumo do mês; toque longo = lançar direto. */
@Composable
fun FinancasPill(modifier: Modifier = Modifier, onClick: () -> Unit, onLongPress: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.height(44.dp).clip(shape).background(Palette.Glass).border(1.dp, Palette.GlassLine, shape)
            .semantics { contentDescription = "Abrir finanças. Toque longo para lançar um gasto" }
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }, onLongPress = { onLongPress() }) }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph("bank", 20.dp)
        Spacer(Modifier.width(9.dp))
        Txt("Finanças", 14.sp, weight = FontWeight.ExtraBold)
    }
}

// ------------------------------------------------------------------ painel

@Composable
fun FinancasSheet(
    repo: FinancasRepository,
    comecarLancando: Boolean,
    close: () -> Unit,
    abrirApp: () -> Unit,
    toast: (String) -> Unit,
) {
    var lancando by remember { mutableStateOf(comecarLancando) }
    // valores escondidos sempre que o painel abre
    var mostrar by remember { mutableStateOf(false) }
    val estado by repo.estado.collectAsState()
    LaunchedEffect(Unit) { repo.carregar() }
    BackHandler(enabled = lancando && !comecarLancando) { lancando = false }

    Box(
        Modifier.fillMaxSize().background(Color(0x66121417)).pointerInput(Unit) { detectTapGestures { close() } },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(top = 54.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Palette.Panel)
                .border(1.dp, Color(0x14121417), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total > 80.dp.toPx()) close() },
                        onVerticalDrag = { _, dy -> total += dy },
                    )
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 20.dp),
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Palette.Ink.copy(alpha = 0.25f)),
            )
            Spacer(Modifier.height(12.dp))
            when (val e = estado) {
                FinEstado.Carregando -> Txt("Carregando…", 13.sp, color = Palette.InkMuted, modifier = Modifier.padding(vertical = 30.dp))
                is FinEstado.Indisponivel -> Indisponivel(e.motivo, abrirApp)
                is FinEstado.Pronto ->
                    if (lancando) Lancar(e.r, repo, voltar = { if (comecarLancando) close() else lancando = false }, toast = toast, fechar = close)
                    else Resumo(e.r, mostrar, { mostrar = !mostrar }, lancar = { lancando = true }, abrirApp = abrirApp)
            }
        }
    }
}

@Composable
private fun Indisponivel(motivo: String, abrirApp: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt("Finanças", 22.sp, family = Fonts.Tech, weight = FontWeight.SemiBold)
        Txt(motivo, 14.sp, color = Palette.InkSoft)
        Botao("Abrir o app", principal = false, onClick = abrirApp)
    }
}

@Composable
private fun Resumo(r: FinResumo, mostrar: Boolean, alternar: () -> Unit, lancar: () -> Unit, abrirApp: () -> Unit) {
    fun v(c: Long) = if (mostrar) Financas.reais(c) else OCULTO
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(r.mes.uppercase(), 13.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            // olho riscado = valores escondidos; tocar mostra
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Chip).tap(if (mostrar) "Esconder valores" else "Mostrar valores", alternar),
                contentAlignment = Alignment.Center,
            ) { Glyph(if (mostrar) "eye" else "eye_off", 22.dp) }
        }
        Column {
            Txt("Total dos cartões", 12.sp, color = Palette.InkMuted)
            Txt(if (mostrar) Financas.reais(r.totalCartoes) else "R$ •••••", 34.sp, family = Fonts.Display, weight = FontWeight.Black)
        }
        // Cada cartão no mês: fechada ✓, aberta ou sem gastos (igual à aba Faturas em "Todos")
        r.cartoes.forEach { c ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(c.nome, 13.5.sp, color = if (c.situacao == "sem gastos") Palette.InkMuted else Palette.InkSoft, modifier = Modifier.weight(1f))
                Txt(
                    if (c.situacao == "fechada") "fechada ✓" else c.situacao, 11.5.sp, weight = FontWeight.SemiBold,
                    color = when (c.situacao) { "fechada" -> Color(0xFF1E7A4C); "aberta" -> Color(0xFFB0201A); else -> Palette.InkMuted },
                )
                if (c.situacao != "sem gastos") {
                    Spacer(Modifier.width(10.dp))
                    Txt(v(c.valor), 13.5.sp, weight = FontWeight.Bold)
                }
            }
        }
        if (r.faltam.isNotEmpty()) {
            Txt(
                "Falta fechar ${r.faltam.joinToString(", ")}. Depois o mês vira sozinho.", 12.sp, color = Color(0xFFB0201A),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Red.copy(alpha = 0.12f)).padding(10.dp),
            )
        }
        Rotulo("Fora do cartão")
        LinhaValor("Pix e débito", v(r.semCartao))
        LinhaValor("Entrou", v(r.entrou))
        if (r.pessoas.isNotEmpty()) {
            Rotulo("Quem gastou")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                r.pessoas.forEach { p ->
                    val parte = if (r.gasto > 0) (p.valor * 100 / r.gasto).toInt() else 0
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x24121417), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Txt("${p.nome} $parte%", 11.5.sp, weight = FontWeight.SemiBold, color = Palette.InkSoft)
                        Txt(v(p.valor), 17.sp, weight = FontWeight.Bold)
                    }
                }
            }
        }
        if (r.ultimos.isNotEmpty()) {
            Rotulo("Últimos lançamentos")
            r.ultimos.forEach { u ->
                val parc = if (u.parcelas > 1) " · ${u.parcelas}x" else ""
                LinhaValor("${u.descricao} · ${u.pessoa} · ${u.origem}$parc", (if (u.receita) "+ " else "") + v(u.valor))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Botao("+ Lançar", principal = true, onClick = lancar, modifier = Modifier.weight(1f))
            Botao("Abrir app", principal = false, onClick = abrirApp, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Lancar(r: FinResumo, repo: FinancasRepository, voltar: () -> Unit, toast: (String) -> Unit, fechar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var receita by remember { mutableStateOf(false) }
    var centavos by remember { mutableLongStateOf(0L) }
    var descricao by remember { mutableStateOf("") }
    var categoria by remember { mutableStateOf<Long?>(null) }
    // forma: "C<id>" = cartão, "PIX", "DEBITO"
    var forma by remember { mutableStateOf(r.cartoes.firstOrNull()?.let { "C${it.id}" } ?: "PIX") }
    var parcelas by remember { mutableIntStateOf(1) }
    var adiantar by remember { mutableIntStateOf(0) }
    var pessoa by remember { mutableStateOf(r.pessoas.firstOrNull()?.id) }
    var salvando by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }

    val cartao = if (!receita && forma.startsWith("C")) r.cartoes.firstOrNull { "C${it.id}" == forma } else null
    val n = if (receita) 1 else parcelas
    val temFatura = cartao != null || n > 1
    val base = cartao?.faturaAberta ?: r.mesAtual
    val categorias = r.categorias.filter { it.receita == receita }
    val pode = centavos > 0 && descricao.isNotBlank() && pessoa != null && categorias.any { it.id == categoria } && !salvando

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipFin("Despesa", !receita) { receita = false; categoria = null; adiantar = 0 }
                ChipFin("Receita", receita) { receita = true; categoria = null; parcelas = 1; adiantar = 0 }
            }
            Box(Modifier.size(40.dp).tap("Fechar", voltar), contentAlignment = Alignment.Center) { Glyph("close", 20.dp, tint = Palette.InkSoft) }
        }
        // Valor: digita só números, os centavos entram pela direita (como na maquininha)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("Valor", 12.sp, color = Palette.InkMuted)
            val texto = Financas.reais(centavos)
            BasicTextField(
                value = TextFieldValue(texto, TextRange(texto.length)),
                onValueChange = { tv -> centavos = tv.text.filter(Char::isDigit).take(10).toLongOrNull() ?: 0L },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                textStyle = TextStyle(color = Palette.Ink, fontSize = 34.sp, fontFamily = Fonts.Display, fontWeight = FontWeight.Black, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Palette.Red),
                modifier = Modifier.fillMaxWidth().focusRequester(foco).semantics { contentDescription = "Valor" },
            )
        }
        BasicTextField(
            value = descricao,
            onValueChange = { descricao = it.take(80) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            textStyle = TextStyle(color = Palette.Ink, fontSize = 15.sp, fontFamily = Fonts.Body),
            cursorBrush = SolidColor(Palette.Red),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Chip).padding(horizontal = 12.dp, vertical = 12.dp)) {
                    if (descricao.isEmpty()) Txt("Descrição (ex.: Mercado)", 15.sp, color = Palette.InkMuted)
                    inner()
                }
            },
            modifier = Modifier.semantics { contentDescription = "Descrição" },
        )
        Rotulo("Categoria")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categorias.forEach { k -> ChipFin(k.nome, categoria == k.id) { categoria = k.id } }
        }
        if (!receita) {
            Rotulo("Como pagou")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                r.cartoes.forEach { c -> ChipFin(c.nome, forma == "C${c.id}") { forma = "C${c.id}"; adiantar = 0 } }
                ChipFin("Pix", forma == "PIX") { forma = "PIX"; adiantar = 0 }
                ChipFin("Débito", forma == "DEBITO") { forma = "DEBITO"; adiantar = 0 }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Parcelas", 13.sp, color = Palette.InkSoft, modifier = Modifier.weight(1f))
                Passo("−") { if (parcelas > 1) parcelas-- }
                Txt("${parcelas}x", 15.sp, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
                Passo("+") { if (parcelas < 48) parcelas++ }
            }
        }
        if (temFatura) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(if (n > 1) "Primeira parcela" else "Fatura", 13.sp, color = Palette.InkSoft, modifier = Modifier.weight(1f))
                Passo("‹") { if (adiantar > 0) adiantar-- }
                Txt(Financas.mesCurto(base + adiantar), 15.sp, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
                Passo("›") { if (adiantar < 14) adiantar++ }
            }
        }
        if (receita) {
            // Receita pode voltar no tempo: é assim que uma entrada abate uma fatura que já fechou
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Mês", 13.sp, color = Palette.InkSoft, modifier = Modifier.weight(1f))
                Passo("‹") { if (adiantar > -24) adiantar-- }
                Txt(Financas.mesCurto(base + adiantar), 15.sp, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
                Passo("›") { if (adiantar < 12) adiantar++ }
            }
            if (adiantar != 0) {
                Txt(
                    "Entra em ${Financas.mesCurto(base + adiantar)}" +
                        if (adiantar < 0) ", mesmo com a fatura desse mês já fechada." else ".",
                    11.5.sp, color = Palette.InkSoft,
                )
            }
        }
        Rotulo("De quem")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            r.pessoas.forEach { p -> ChipFin(p.nome, pessoa == p.id) { pessoa = p.id } }
        }
        Spacer(Modifier.height(4.dp))
        Botao(
            when {
                salvando -> "Salvando…"
                n > 1 -> "Salvar nas $n parcelas"
                else -> "Salvar"
            },
            principal = true,
            modifier = Modifier.fillMaxWidth().alpha(if (pode) 1f else 0.4f),
        ) {
            if (!pode) return@Botao
            salvando = true
            scope.launch {
                val res = Financas.lancar(
                    ctx,
                    FinLancamento(
                        receita = receita, valor = centavos, descricao = descricao.trim(), pessoaId = pessoa!!, categoriaId = categoria!!,
                        forma = if (cartao != null) "CARTAO" else if (forma == "DEBITO") "DEBITO" else "PIX",
                        cartaoId = cartao?.id, parcelas = n,
                        adiantar = if (temFatura || receita) adiantar else 0,
                        mes = if ((temFatura || receita) && adiantar != 0) base + adiantar else null,
                    ),
                )
                salvando = false
                res.onSuccess { mes ->
                    // o Finanças devolve o mês em que gravou: é a confirmação de que a receita
                    // caiu onde você pediu, e não no mês corrente
                    toast(if (mes.isBlank()) "Lançado" else "Lançado · ${mes.lowercase()}")
                    repo.carregar(forcar = true)
                    fechar()
                }.onFailure { toast(it.message ?: "Não deu para lançar") }
            }
        }
    }
}

// ------------------------------------------------------------------ peças

@Composable
private fun Rotulo(t: String) = Txt(t, 12.sp, color = Palette.InkMuted, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun LinhaValor(nome: String, valor: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt(nome, 13.5.sp, color = Palette.InkSoft, maxLines = 1, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Txt(valor, 13.5.sp, weight = FontWeight.Bold)
    }
}

@Composable
private fun ChipFin(t: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Palette.Red else Chip)
            .tap(t, onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(t, 13.sp, weight = FontWeight.SemiBold, color = if (on) Color.White else Palette.Ink) }
}

@Composable
private fun Passo(t: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Chip).tap(t, onClick), contentAlignment = Alignment.Center) {
        Txt(t, 18.sp, weight = FontWeight.Bold)
    }
}

@Composable
private fun Botao(t: String, principal: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(if (principal) Palette.Red else Chip).tap(t, onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(t, 15.sp, weight = FontWeight.Bold, color = if (principal) Color.White else Palette.Ink) }
}
