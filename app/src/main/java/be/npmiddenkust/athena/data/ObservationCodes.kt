package be.npmiddenkust.athena.data

import java.util.Locale

internal object ObservationCodes {
    fun next(usedCodes: List<String>): String {
        val used = usedCodes.map { it.trim().uppercase(Locale.ROOT) }.toSet()
        var index = 0
        while (true) {
            val candidate = forIndex(index++)
            if (candidate !in used) return candidate
        }
    }

    private fun forIndex(index: Int): String {
        var value = index + 1
        val result = StringBuilder()
        while (value > 0) {
            value--
            result.insert(0, ('A'.code + value % 26).toChar())
            value /= 26
        }
        return result.toString()
    }
}
