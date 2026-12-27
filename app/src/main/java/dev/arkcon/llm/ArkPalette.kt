package dev.arkcon.llm

/** Explicit colors for both themes and the shared light-grey composer. */
data class ArkPalette(
    val light:Boolean,
    val surface:Int,
    val drawer:Int,
    val text:Int,
    val muted:Int,
    val bubble:Int,
    val divider:Int,
    val loaded:Int,
    val loading:Int
) {
    val accent=0xFFDC143C.toInt()
    val composer=0xFFE2E3E6.toInt()
    val composerBorder=0xFFABADB2.toInt()
    val composerText=0xFF191A1D.toInt()
    val composerHint=0xFF56585E.toInt()
    val control=0xFF09090B.toInt()
    val controlIcon=0xFFFFFFFF.toInt()
    companion object {
        fun forLight(light:Boolean)=if(light) ArkPalette(
            true,0xFFF8F8FA.toInt(),0xFFFFFFFF.toInt(),0xFF18191C.toInt(),
            0xFF55575E.toInt(),0xFFE4E5E9.toInt(),0xFFACADB3.toInt(),
            0xFF177C42.toInt(),0xFF986300.toInt()
        ) else ArkPalette(
            false,0xFF000000.toInt(),0xFF0A0A0C.toInt(),0xFFFFFFFF.toInt(),
            0xFFB1B3C1.toInt(),0xFF26242B.toInt(),0xFF6C6C73.toInt(),
            0xFF34D37C.toInt(),0xFFFFD300.toInt()
        )
    }
}
