package com.lapakku.app.util

/**
 * Natural sort comparator agar "A-2" berada sebelum "A-10".
 */
object NaturalSort : Comparator<String> {
    private val chunkRegex = Regex("(\\d+|\\D+)")

    override fun compare(a: String, b: String): Int {
        val chunksA = chunkRegex.findAll(a.trim()).map { it.value }.toList()
        val chunksB = chunkRegex.findAll(b.trim()).map { it.value }.toList()

        val minLen = minOf(chunksA.size, chunksB.size)
        for (i in 0 until minLen) {
            val partA = chunksA[i]
            val partB = chunksB[i]
            val numA = partA.toBigIntegerOrNull()
            val numB = partB.toBigIntegerOrNull()

            val cmp = if (numA != null && numB != null) {
                numA.compareTo(numB)
            } else {
                partA.compareTo(partB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return chunksA.size.compareTo(chunksB.size)
    }
}
