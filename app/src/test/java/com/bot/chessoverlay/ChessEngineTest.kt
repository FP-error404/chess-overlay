package com.bot.chessoverlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    private fun placement(fen: String) = fen.split(" ")[0]
    private fun side(fen: String) = fen.split(" ")[1]

    @Test
    fun openingMoveUpdatesBoardAndSide() {
        val fen = ChessEngine.applyMove(GameState.START_FEN, "e2e4")
        assertNotNull(fen)
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR", placement(fen!!))
        assertEquals("b", side(fen))
    }

    @Test
    fun illegalMoveIsRejected() {
        assertNull(ChessEngine.applyMove(GameState.START_FEN, "e2e5"))
        assertNull(ChessEngine.applyMove(GameState.START_FEN, "e7e5")) // bukan giliran hitam
    }

    @Test
    fun castlingKingSide() {
        val fen = ChessEngine.applyMove("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1g1")
        assertNotNull(fen)
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1", placement(fen!!))
    }

    @Test
    fun enPassant() {
        val fen = ChessEngine.applyMove("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", "e5d6")
        assertNotNull(fen)
        assertEquals("4k3/8/3P4/8/8/8/8/4K3", placement(fen!!))
    }

    @Test
    fun promotionDefaultsToQueen() {
        val explicit = ChessEngine.applyMove("8/P6k/8/8/8/8/8/K7 w - - 0 1", "a7a8q")
        val implicit = ChessEngine.applyMove("8/P6k/8/8/8/8/8/K7 w - - 0 1", "a7a8")
        assertNotNull(explicit)
        assertEquals("Q7/7k/8/8/8/8/8/K7", placement(explicit!!))
        assertEquals(explicit, implicit)
    }

    @Test
    fun detectsCheckmateAndStalemate() {
        val mate = ChessEngine.statusText("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
        assertTrue(mate, mate.contains("Skakmat"))
        val stale = ChessEngine.statusText("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(stale, stale.contains("Remis"))
        assertEquals("", ChessEngine.statusText(GameState.START_FEN))
    }

    @Test
    fun depth3FindsBackRankMate() {
        assertEquals("a1a8", ChessEngine.bestMoveRaw("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", depth = 3))
    }

    @Test
    fun bestMoveFromStartIsLegal() {
        val move = ChessEngine.bestMoveRaw(GameState.START_FEN, depth = 3)
        assertTrue(move.isNotEmpty())
        assertNotNull(ChessEngine.applyMove(GameState.START_FEN, move))
    }

    @Test
    fun cancelledSearchStopsAndReturnsEmpty() {
        assertEquals("", ChessEngine.bestMoveRaw(GameState.START_FEN, depth = 3) { true })
    }

    @Test
    fun cancelCheckIsConsultedDuringSearch() {
        var calls = 0
        val move = ChessEngine.bestMoveRaw(GameState.START_FEN, depth = 3) { calls++; false }
        assertTrue(move.isNotEmpty())
        assertTrue("cancel check dipanggil $calls kali", calls > 20)
    }
}
