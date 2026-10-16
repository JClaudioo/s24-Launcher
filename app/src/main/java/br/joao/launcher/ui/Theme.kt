package br.joao.launcher.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import br.joao.launcher.R

object Palette {
    val Ink = Color(0xFFF4F6F8)
    val InkSoft = Color(0xD1F4F6F8)
    val InkMuted = Color(0x9EF4F6F8)
    val Rule = Color(0x29FFFFFF)
    val Red = Color(0xFFE0352C)
    val Night = Color(0xFF0B0C0E)
    val Panel = Color(0xFF0F1012)
    val PillBg = Color(0xF2F4F6F8)
    val PillInk = Color(0xFF10161E)
    val PillInkSoft = Color(0xFF3A434E)
}

@OptIn(ExperimentalTextApi::class)
object Fonts {
    /** Títulos grandes (relógio, temperatura, porcentagens). */
    val Display = FontFamily(
        Font(R.font.archivo, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
        Font(R.font.archivo, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
    )

    /** Textos gerais. */
    val Body = FontFamily(
        Font(R.font.manrope, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.manrope, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.manrope, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.manrope, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )

    /** Títulos técnicos (dias da semana, categorias da gaveta). */
    val Tech = FontFamily(Font(R.font.chakra_petch, FontWeight.SemiBold))
}
