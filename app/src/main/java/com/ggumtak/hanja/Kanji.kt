package com.ggumtak.hanja

/**
 * One line of assets/kanji.tsv (tools/build_kanji_data.py): the Korean 훈음 ([hun], taken from the traditional
 * form [variant] when the Japanese shape has none of its own), the Japanese readings and KANJIDIC's stroke
 * count, school grade and English meanings; for the 상용한자, [gloss] (what it means in Japanese, in plain modern
 * Korean, most common first) and [englishKo] (the English meanings in Korean) from tools/gloss; [hunStd] from tools/hun.
 */
data class Kanji(
    val ch: String,
    val hun: String,
    val variant: String,
    val on: String,
    val kun: String,
    val strokes: Int,
    val grade: Int,
    val english: String,
    val gloss: String = "",
    val englishKo: String = "",
    /** Offline Naver reading labels. Empty when the source has no verified label. */
    val hunStd: String = "",
) {
    /** Made in Japan (働, 込): no Korean reading exists. */
    val kokuji: Boolean get() = english.contains("(kokuji)")

    /** "초등 1학년", "상용한자", "인명용" or empty. */
    val gradeLabel: String
        get() = when (grade) {
            in 1..6 -> "초등 ${grade}학년"
            8 -> "상용한자"
            9, 10 -> "인명용"
            else -> ""
        }

    /** The English meanings without the "(kokuji)" marker. */
    val meanings: String
        get() = english.split("; ").filter { it.isNotBlank() && it != "(kokuji)" }.joinToString(", ")

    companion object {
        fun parse(line: String): Kanji? {
            val f = line.split('\t')
            if (f.size < 8 || f[0].isEmpty()) return null
            return Kanji(f[0], f[1], f[2], f[3], f[4], f[5].toIntOrNull() ?: 0, f[6].toIntOrNull() ?: 0, f[7],
                f.getOrElse(8) { "" }, f.getOrElse(9) { "" }, f.getOrElse(10) { "" })
        }

        /**
         * Headline when [Kanji.hunStd] has no verified Naver 훈음: a radical shape uses its Korean radical name,
         * Japanese kokuji says "일본 국자", an unlisted character says "사전에 없는 한자", otherwise "한국 훈음 없음".
         */
        fun fallbackHeadline(k: Kanji?, radicalLabel: String? = null): String = when {
            !radicalLabel.isNullOrEmpty() -> "$radicalLabel (부수)"
            k == null -> "사전에 없는 한자"
            k.kokuji -> "일본 국자"
            else -> "한국 훈음 없음"
        }
    }
}
