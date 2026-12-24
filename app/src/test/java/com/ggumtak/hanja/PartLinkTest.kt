package com.ggumtak.hanja

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PartLinkTest {
    private fun asset(name: String): File =
        listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }

    private val kanji = SortedTsv(asset("kanji.tsv").readBytes())
    private val parts = SortedTsv(asset("parts.tsv").readBytes())
    private val origins = SortedTsv(asset("origin.tsv").readBytes())

    private fun has(ch: String) = kanji.find(ch) != null

    /** Each part of [ch]'s 구성 line and the card it opens. */
    private fun links(ch: String): Map<String, String?> {
        val p = parts.find(ch)?.let { Parts.parse(ch + "\t" + it) }?.parts.orEmpty()
        val units = Kosei.parse(Origin.parse(origins.find(ch)!!)!!.kosei)!!
        return units.flatMap { u -> u.pieces.map { it to PartLink.target(it, u.note, ch, p, ::has) } }.toMap()
    }

    @Test
    fun aPartOpensItsOwnCardAndSoOnDown() {
        assertEquals(mapOf("亻" to "人", "則" to "則"), links("側"))
        assertEquals("貝", links("則")["貝"])
        assertEquals("刀", links("則")["刂"])
    }

    @Test
    fun aSideFormOpensTheCharacterItStandsFor() {
        val none = emptyList<Parts.Part>()
        assertEquals("肉", PartLink.target("月", "살", "胴", none, ::has))
        assertEquals("月", PartLink.target("月", "달", "明", none, ::has))
        assertEquals("玉", PartLink.target("王", "구슬", "球", none, ::has))
        assertEquals("王", PartLink.target("王", "임금 왕", "皇", none, ::has))
        fun part(e: String, o: String) = listOf(Parts.Part(e, o, true, false))
        assertEquals("阜", PartLink.target("阝", "언덕", "陸", part("阝", "阜"), ::has))
        assertEquals("邑", links("隣")["阝"])
        assertEquals("邑", PartLink.target("阝", "고을", "都", part("阝", "邑"), ::has))
    }

    @Test
    fun nothingToOpenIsNoLink() {
        val none = emptyList<Parts.Part>()
        // No card data, and the card it is already on.
        assertNull(PartLink.target("龶", "", "青", none, ::has))
        assertNull(PartLink.target("人", "사람", "人", none, ::has))
        assertNull(PartLink.target("刂", "칼", "刀", none, { it == "刀" }))
    }

    @Test
    fun everyLinkOfTheRealDataLeadsToAnotherKanjiWithACard() {
        var linked = 0
        for (line in asset("origin.tsv").readLines()) {
            val ch = line.substringBefore('\t')
            val kosei = Origin.parse(line.substringAfter('\t'))?.kosei.orEmpty()
            if (kosei.isEmpty() || kosei == "-") continue
            for ((piece, to) in links(ch)) {
                if (to == null) continue
                linked++
                assertTrue("$ch: $piece → $to", has(to) && to != ch)
            }
        }
        assertTrue("linked $linked", linked > 3000)
    }
}
