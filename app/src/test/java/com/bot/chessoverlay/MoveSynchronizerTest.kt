package com.bot.chessoverlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveSynchronizerTest {

    private val start = GameState.START_FEN

    @Test
    fun needsTwoConsistentObservations() {
        val s = MoveSynchronizer()
        assertNull(s.observe(start, listOf("e2", "e4")))
        val r = s.observe(start, listOf("e4", "e2"))
        assertNotNull(r)
        assertEquals("e2e4", r!!.detectedMove)
        assertFalse(r.outOfSync)
        assertEquals(ChessEngine.applyMove(start, "e2e4"), r.fen)
    }

    @Test
    fun sameHighlightsAreNotAcceptedTwice() {
        val s = MoveSynchronizer()
        s.observe(start, listOf("e2", "e4"))
        assertNotNull(s.observe(start, listOf("e2", "e4")))
        assertNull(s.observe(start, listOf("e2", "e4")))
    }

    @Test
    fun illegalPairIsFlaggedOutOfSyncAndKeepsFen() {
        val s = MoveSynchronizer()
        s.observe(start, listOf("e2", "e5"))
        val r = s.observe(start, listOf("e2", "e5"))
        assertNotNull(r)
        assertTrue(r!!.outOfSync)
        assertEquals(start, r.fen)
    }

    @Test
    fun wrongHighlightCountIsIgnored() {
        val s = MoveSynchronizer()
        assertNull(s.observe(start, listOf("e2")))
        assertNull(s.observe(start, listOf("e2", "e4", "d2")))
    }

    @Test
    fun castlingIsRecognisedFromKingAndRookSquares() {
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val s = MoveSynchronizer()
        s.observe(fen, listOf("e1", "h1"))
        val r = s.observe(fen, listOf("e1", "h1"))
        assertNotNull(r)
        assertEquals("e1g1", r!!.detectedMove)
        assertFalse(r.outOfSync)
    }

    @Test
    fun promotionAssumedQueen() {
        val fen = "8/P6k/8/8/8/8/8/K7 w - - 0 1"
        val s = MoveSynchronizer()
        s.observe(fen, listOf("a7", "a8"))
        val r = s.observe(fen, listOf("a7", "a8"))
        assertNotNull(r)
        assertTrue(r!!.assumedQueenPromotion)
        assertEquals("a7a8q", r.detectedMove)
    }

    @Test
    fun boardResetNeedsEightEmptyObservations() {
        val s = MoveSynchronizer()
        repeat(7) { s.observe(start, emptyList()) }
        assertFalse(s.isBoardResetDetected())
        s.observe(start, emptyList())
        assertTrue(s.isBoardResetDetected())
    }

    // Papan game diputar 180 derajat (pemain hitam), app masih orientasi normal:
    // Ng1-h3 putih terbaca sebagai b8/a6.
    @Test
    fun firstMoveOnRotatedBoardIsDetectedAsMirrored() {
        val s = MoveSynchronizer()
        assertNull(s.observe(start, listOf("a6", "b8"), allowMirror = true))
        val r = s.observe(start, listOf("a6", "b8"), allowMirror = true)
        assertNotNull(r)
        assertTrue(r!!.mirrored)
        assertFalse(r.outOfSync)
        assertEquals("g1h3", r.detectedMove)
        assertEquals(ChessEngine.applyMove(start, "g1h3"), r.fen)

        // Setelah flipped dibalik, highlight yang sama terbaca g1/h3: bukan langkah baru.
        val after = r.fen
        assertNull(s.observe(after, listOf("g1", "h3")))
        assertNull(s.observe(after, listOf("g1", "h3")))
    }

    @Test
    fun withoutAllowMirrorRotatedBoardStaysOutOfSync() {
        val s = MoveSynchronizer()
        s.observe(start, listOf("a6", "b8"))
        val r = s.observe(start, listOf("a6", "b8"))
        assertNotNull(r)
        assertTrue(r!!.outOfSync)
        assertFalse(r.mirrored)
    }

    @Test
    fun correctOrientationIsNeverMirrored() {
        val s = MoveSynchronizer()
        s.observe(start, listOf("g1", "h3"), allowMirror = true)
        val r = s.observe(start, listOf("g1", "h3"), allowMirror = true)
        assertNotNull(r)
        assertFalse(r!!.mirrored)
        assertEquals("g1h3", r.detectedMove)
    }
}
