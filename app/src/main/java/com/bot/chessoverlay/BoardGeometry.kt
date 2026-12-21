package com.bot.chessoverlay

object BoardGeometry {
    // Geometri papan game di layar 1080 x 2400, portrait (diukur dari screenshot
    // Chess Club di Oppo A92, 2026-12-20): batas petak di x = 31, 159, 286, 413,
    // 541, 668, 795, 923 dan sisi kanan ~1050; sisi atas ~661, sisi bawah ~1680.
    // CELL = (1050.4 - 31) / 8 = 127.4. Hanya portrait yang didukung.
    const val REF_W = 1080f
    const val REF_H = 2400f
    const val LEFT = 31f
    const val TOP = 661f
    const val CELL = 127.4f

    fun colOf(sq: Int, flipped: Boolean): Int = if (flipped) 7 - (sq % 8) else sq % 8
    fun rowOf(sq: Int, flipped: Boolean): Int = if (flipped) sq / 8 else 7 - (sq / 8)

    fun sqName(col: Int, row: Int, flipped: Boolean): String {
        val f = if (flipped) 7 - col else col
        val r = if (flipped) row else 7 - row
        return "${'a' + f}${r + 1}"
    }
}
