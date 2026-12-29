package io.github.thekaveman12.moodist.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Windowed-sinc filters for converting a lower sample rate to a higher one.
 * All the rates in use have a small exact ratio, so every filter phase is computed up front.
 */
class ResamplerTable private constructor(from: Int, to: Int) {
    private val divisor = gcd(from, to)

    /** The input position moves by [step] / [phases] frames for each output frame. */
    val step = from / divisor
    val phases = to / divisor
    val coefficients = FloatArray(phases * TAPS)

    init {
        for (phase in 0 until phases) {
            var sum = 0.0
            val taps = DoubleArray(TAPS) { tap ->
                val x = tap - (TAPS / 2 - 1) - phase.toDouble() / phases
                val sinc = if (x == 0.0) CUTOFF else sin(PI * x * CUTOFF) / (PI * x)
                val t = (x + TAPS / 2) / TAPS
                val window = 0.42 - 0.5 * cos(2 * PI * t) + 0.08 * cos(4 * PI * t)
                (sinc * window).also { sum += it }
            }
            for (tap in 0 until TAPS) coefficients[phase * TAPS + tap] = (taps[tap] / sum).toFloat()
        }
    }

    companion object {
        const val TAPS = 16
        private const val CUTOFF = 0.94
        private val tables = HashMap<Pair<Int, Int>, ResamplerTable>()

        @Synchronized
        fun get(from: Int, to: Int): ResamplerTable {
            require(from <= to) { "Can't convert $from Hz down to $to Hz" }
            return tables.getOrPut(from to to) { ResamplerTable(from, to) }
        }

        private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
