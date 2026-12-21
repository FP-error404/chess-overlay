package com.bot.chessoverlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardReaderTest {

    private val w = 540
    private val h = 1200
    private val cream = (240 shl 16) or (220 shl 8) or 170
    private val dark = (20 shl 16) or (20 shl 8) or 20
    private val gold = (200 shl 16) or (150 shl 8) or 10
    private val other = (30 shl 16) or (90 shl 8) or 80 // latar hijau

    /** Papan sintetis di setengah resolusi; `lit` berisi pasangan (col,row) yang di-highlight. */
    private fun synthetic(lit: Set<Pair<Int, Int>> = emptySet()): IntArray {
        val img = IntArray(w * h) { other }
        val sx = w / BoardGeometry.REF_W
        val sy = h / BoardGeometry.REF_H
        for (row in 0 until 8) for (col in 0 until 8) {
            val x0 = ((BoardGeometry.LEFT + col * BoardGeometry.CELL) * sx).toInt()
            val x1 = ((BoardGeometry.LEFT + (col + 1) * BoardGeometry.CELL) * sx).toInt()
            val y0 = ((BoardGeometry.TOP + row * BoardGeometry.CELL) * sy).toInt()
            val y1 = ((BoardGeometry.TOP + (row + 1) * BoardGeometry.CELL) * sy).toInt()
            val c = when {
                (col to row) in lit -> gold
                (col + row) % 2 == 0 -> cream
                else -> dark
            }
            for (y in y0 until y1) for (x in x0 until x1) img[y * w + x] = c
        }
        return img
    }

    private fun analyze(img: IntArray, flipped: Boolean) =
        BoardReader.analyze(w, h, flipped) { x, y -> img[y * w + x] }

    @Test
    fun emptyBoardIsPresentWithoutHighlights() {
        val r = analyze(synthetic(), flipped = false)
        assertTrue(r.present)
        assertTrue(r.highlights.isEmpty())
    }

    @Test
    fun twoHighlightsMapToE2E4() {
        val r = analyze(synthetic(setOf(4 to 6, 4 to 4)), flipped = false)
        assertTrue(r.present)
        assertEquals(setOf("e2", "e4"), r.highlights.toSet())
    }

    @Test
    fun flippedBoardMirrorsSquareNames() {
        val r = analyze(synthetic(setOf(4 to 6, 4 to 4)), flipped = true)
        assertEquals(setOf("d7", "d5"), r.highlights.toSet())
    }

    @Test
    fun missingBoardIsNotPresent() {
        val blank = IntArray(w * h) { other }
        assertFalse(analyze(blank, flipped = false).present)
    }

    // Warna highlight asli hasil ukur screenshot Oppo A92 (isi petak gelap dan terang).
    private fun paintSquare(img: IntArray, col: Int, row: Int, color: Int) {
        val sx = w / BoardGeometry.REF_W
        val sy = h / BoardGeometry.REF_H
        val x0 = ((BoardGeometry.LEFT + col * BoardGeometry.CELL) * sx).toInt()
        val x1 = ((BoardGeometry.LEFT + (col + 1) * BoardGeometry.CELL) * sx).toInt()
        val y0 = ((BoardGeometry.TOP + row * BoardGeometry.CELL) * sy).toInt()
        val y1 = ((BoardGeometry.TOP + (row + 1) * BoardGeometry.CELL) * sy).toInt()
        for (y in y0 until y1) for (x in x0 until x1) img[y * w + x] = color
    }

    @Test
    fun realMeasuredHighlightColorsAreDetected() {
        val darkSquareGold = (149 shl 16) or (98 shl 8) or 9
        val lightSquareGold = (150 shl 16) or (128 shl 8) or 9
        val img = synthetic()
        paintSquare(img, 1, 0, darkSquareGold)  // g1 pada papan terbalik
        paintSquare(img, 0, 2, lightSquareGold) // h3 pada papan terbalik
        val r = analyze(img, flipped = true)
        assertTrue(r.present)
        assertEquals(setOf("g1", "h3"), r.highlights.toSet())
    }

    @Test
    fun nonGoldColorsAreNotHighlights() {
        val img = synthetic()
        paintSquare(img, 2, 2, (0 shl 16) or (160 shl 8) or 0)       // hijau pilihan
        paintSquare(img, 3, 3, (169 shl 16) or (157 shl 8) or 143)   // abu-abu bidak
        paintSquare(img, 5, 5, (240 shl 16) or (220 shl 8) or 170)   // krem
        assertTrue(analyze(img, flipped = false).highlights.isEmpty())
    }
}
