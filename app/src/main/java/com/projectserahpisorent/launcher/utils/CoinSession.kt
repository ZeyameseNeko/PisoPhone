package com.projectserahpisorent.launcher.utils

/**
 * Groups every coin from one "Insert Coin" popup into a single sale.
 * The popup shows a running total, so we keep the highest value seen and
 * commit it only after the popup is gone.
 */
class CoinSession {
    data class Sale(val peso: Int, val seconds: Long)

    var peso = 0
        private set
    var seconds = 0L
        private set
    private var misses = 0

    /** Call while the popup is visible. */
    fun onPopup(insertedPeso: Int, durationSeconds: Long) {
        misses = 0
        if (insertedPeso > peso) peso = insertedPeso
        if (durationSeconds > seconds) seconds = durationSeconds
    }

    /** Call when the popup is not visible. Two misses in a row close the session. */
    fun onPopupGone(): Sale? = if (peso > 0 && ++misses >= 2) finish() else null

    /** Closes the session now (portal is exiting). Returns null if no coin was inserted. */
    fun finish(): Sale? {
        val sale = if (peso > 0) Sale(peso, seconds) else null
        peso = 0
        seconds = 0
        misses = 0
        return sale
    }
}
