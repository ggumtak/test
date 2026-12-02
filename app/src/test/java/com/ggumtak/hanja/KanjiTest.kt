package com.ggumtak.hanja

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KanjiTest {
    @Test
    fun parsesLine() {
        val k = Kanji.parse("気\t기운 기\t氣\tキ・ケ\tき\t6\t1\tspirit; mind; air")!!
        assertEquals("기운 기", k.hun)
        assertEquals("氣", k.variant)
        assertEquals(6, k.strokes)
        assertEquals("초등 1학년", k.gradeLabel)
        assertEquals("spirit, mind, air", k.meanings)
    }

    @Test
    fun kokujiAndEmptyFields() {
        val k = Kanji.parse("働\t\t\tドウ\tはたら.く\t13\t4\twork; (kokuji)")!!
        assertTrue(k.kokuji)
        assertEquals("work", k.meanings)
        assertEquals("초등 4학년", k.gradeLabel)
        val bare = Kanji.parse("乶\t볼 볼\t\t\t\t\t\t")!!
        assertEquals(0, bare.strokes)
        assertEquals("", bare.gradeLabel)
    }

    @Test
    fun rejectsBrokenLines() {
        assertNull(Kanji.parse(""))
        assertNull(Kanji.parse("気\t기운 기"))
    }

    @Test
    fun findsLinesInSortedBytes() {
        // Sorted by UTF-8 bytes: 気 (E6 B0 97) before 𠀋 (F0 A0 80 8B).
        val tsv = SortedTsv("気\ta\tb\n気候\tc\n𠀋\td\n".toByteArray())
        assertEquals("a\tb", tsv.find("気"))
        assertEquals("c", tsv.find("気候"))
        assertEquals("d", tsv.find("𠀋"))
        assertNull(tsv.find("気温"))
        assertNull(tsv.find(""))
        assertNull(SortedTsv(ByteArray(0)).find("気"))
    }

    @Test
    fun parsesGlossColumns() {
        val k = Kanji.parse("駅\t잇닿을 역\t驛\tエキ\t\t14\t3\tstation\t역(정거장)\t역")!!
        assertEquals("역(정거장)", k.gloss)
        assertEquals("역", k.englishKo)
        assertEquals("", Kanji.parse("気\t기운 기\t氣\tキ\tき\t6\t1\tspirit")!!.gloss)
        assertEquals("바 소", Kanji.parse("所\t바 소, 곳 소\t\tショ\tところ\t8\t3\tplace\t곳\t곳\t바 소")!!.hunStd)
    }

    /** The shipped data keeps the shinjitai → traditional 훈음 links the card depends on. */
    @Test
    fun shippedDataHasKoreanReadings() {
        val file = listOf("src/main/assets/kanji.tsv", "app/src/main/assets/kanji.tsv").map(::File).first { it.exists() }
        val tsv = SortedTsv(file.readBytes())
        fun k(ch: String) = Kanji.parse(ch + "\t" + tsv.find(ch)!!)!!
        assertEquals("기운 기", k("気").hun)
        assertEquals("氣", k("気").variant)
        assertEquals("鍊", k("錬").variant)
        assertEquals("넓을 광", k("広").hun)
        assertEquals("밝을 명", k("明").hun)
        assertTrue(k("円").hun.contains("둥글 원"))
        assertTrue(k("芸").hun.startsWith("재주 예"))
        assertTrue(k("働").kokuji)
        assertTrue(file.readLines().size > 13000)
        // Plain-Korean meanings for every 상용한자, most common use first.
        assertEquals("역(정거장)", k("駅").gloss)
        assertTrue(k("円").gloss.startsWith("엔"))
        assertTrue(k("所").gloss.startsWith("곳"))
        assertEquals("일하다", k("働").gloss)
        val missing = file.readLines().map { it.split('\t') }
            .filter { it.size >= 9 && it[6].toIntOrNull() in 1..8 && it[8].isEmpty() }.map { it[0] }
        assertEquals(emptyList<String>(), missing)
        val loan = k("貸").hunStd
        assertEquals("빌릴 대, 틀릴 특", loan)
        assertTrue(!ContextReading.acceptable("뀔 대", loan))
        assertTrue(ContextReading.acceptable("틀릴 특", loan))
        assertEquals("사라질 소", k("消").hunStd)
        assertEquals("바 소", k("所").hunStd)
        assertEquals("근본 본", k("本").hunStd)
        assertEquals("꽃부리 영", k("英").hunStd)
        assertEquals("붙일 첩", k("貼").hunStd)
        assertEquals("역 역", k("駅").hunStd)           // from 驛
        assertEquals("몸 체", k("体").hunStd)           // from 體, not 体's own 용렬할 분
        assertEquals("입술 순", k("唇").hunStd)         // from 脣; 唇 itself is 놀랄 진 in Korea
        assertEquals("즐길 락(낙), 노래 악, 좋아할 요", k("楽").hunStd)
        assertEquals(k("叱").hunStd, k("𠮟").hunStd)
        assertEquals("오른쪽 우", k("右").hunStd)
        assertEquals("쇠 금, 성씨 김", k("金").hunStd)
        assertEquals("돼지해머리 두", k("亠").hunStd)
        assertEquals("깃 우", k("羽").hunStd)
        assertEquals("일할 동", k("働").hunStd)
        assertEquals("가둘 수", k("囚").hunStd)
        assertEquals("늦을 만", k("晩").hunStd)
        assertEquals("기릴 포, 모을 부", k("褒").hunStd)
        assertEquals("상고할 계, 조아릴 계", k("稽").hunStd)
        assertEquals("간할 간", k("諌").hunStd)
        // Every 상용한자 (grade 1..6, 8) and 인명용한자 (grade 9..10) now has a verified Naver 훈음.
        val missingJoyo = file.readLines().mapNotNull(Kanji::parse)
            .filter { (it.grade in 1..6 || it.grade == 8) && it.hunStd.isEmpty() }.map { it.ch }
        assertEquals(emptyList<String>(), missingJoyo)
        val missingJinmei = file.readLines().mapNotNull(Kanji::parse)
            .filter { it.grade in 9..10 && it.hunStd.isEmpty() }.map { it.ch }
        assertEquals(emptyList<String>(), missingJinmei)
        val unverified = k("働").copy(hun = "미확인 동", hunStd = "")
        assertTrue("미확인 동" !in KanjiText.cardFacts(listOf(unverified)) { null })
        assertTrue("미확인 동" !in VocabNote.kanjiFacts(listOf(unverified)))
        // Every shipped headline must match the imported dictionary for this exact character.
        val dictionary = listOf("../tools/hun/hun.tsv", "tools/hun/hun.tsv").map(::File).first { it.exists() }
            .readLines().associate { line -> line.split('\t').let { it[0] to it[1] } }
        val shipped = file.readLines().mapNotNull(Kanji::parse).filter { it.hunStd.isNotEmpty() }
            .associate { it.ch to it.hunStd }
        assertEquals(dictionary, shipped)
        assertEquals("갈림길 기", k("岐").hun.substringBefore(","))
    }

    @Test
    fun fallbackHeadlineUsesRadicalOrKokujiInsteadOfGenericPrompt() {
        val kokuji = Kanji.parse("働\t\t\tドウ\tはたら.く\t13\t4\twork; (kokuji)")!!
        val rare = Kanji.parse("㐆\t\t\t\t\t6\t\tto follow")!!
        assertEquals("대죽머리 (부수)", Kanji.fallbackHeadline(null, "대죽머리"))
        assertEquals("여덟 팔 (부수)", Kanji.fallbackHeadline(rare, "여덟 팔"))
        assertEquals("일본 국자", Kanji.fallbackHeadline(kokuji, null))
        assertEquals("사전에 없는 한자", Kanji.fallbackHeadline(null, null))
        assertEquals("한국 훈음 없음", Kanji.fallbackHeadline(rare, null))
    }
}
