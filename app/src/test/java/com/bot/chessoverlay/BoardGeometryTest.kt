package com.bot.chessoverlay

import org.junit.Assert.assertEquals
import org.junit.Test

class BoardGeometryTest {

    @Test
    fun squareNamesNormalAndFlipped() {
        assertEquals("a8", BoardGeometry.sqName(0, 0, false))
        assertEquals("h1", BoardGeometry.sqName(7, 7, false))
        assertEquals("h1", BoardGeometry.sqName(0, 0, true))
        assertEquals("a8", BoardGeometry.sqName(7, 7, true))
    }

    @Test
    fun colRowAndNameAreConsistent() {
        for (flipped in listOf(false, true)) {
            for (sq in 0 until 64) {
                val expected = "${'a' + sq % 8}${sq / 8 + 1}"
                val name = BoardGeometry.sqName(
                    BoardGeometry.colOf(sq, flipped),
                    BoardGeometry.rowOf(sq, flipped),
                    flipped
                )
                assertEquals("sq=$sq flipped=$flipped", expected, name)
            }
        }
    }

    // Hasil ukur screenshot Oppo A92: papan 31..~1050 (x) dan ~661..~1680 (y).
    @Test
    fun geometryMatchesMeasuredOppoA92Board() {
        val right = BoardGeometry.LEFT + 8 * BoardGeometry.CELL
        val bottom = BoardGeometry.TOP + 8 * BoardGeometry.CELL
        assertEquals(1050f, right, 1.5f)
        assertEquals(1680f, bottom, 1.5f)
    }
}
