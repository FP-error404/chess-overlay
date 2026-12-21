package com.bot.chessoverlay

object GameState {
    const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    var fen: String = START_FEN
    var suggestion: String = ""
    var myIsWhite: Boolean = true
    // Ditulis dari thread utama (MainActivity), dibaca dari thread capture.
    @Volatile
    var flipped: Boolean = false
    val history = ArrayList<String>()

    var statusMsg: String = ""
    var capturing: Boolean = false
    var boardVisible: Boolean = false

    var trackingEnabled: Boolean = false
    var lastDetectedMove: String = ""
    var syncError: Boolean = false

    // Hanya untuk panel diagnosis: highlight yang terbaca pada pengamatan terakhir.
    var lastHighlights: List<String> = emptyList()

    // Dipanggil di thread utama setiap kali ada perubahan.
    var onChange: (() -> Unit)? = null
}
