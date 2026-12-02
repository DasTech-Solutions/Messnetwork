package com.example.security

import java.security.MessageDigest

/**
 * Generates a deterministic 21x21 visual identity matrix (with standard 7x7 finder corners)
 * representing a user's Mesh ID + key fingerprint payload for offline contact sharing.
 */
object QrMatrixGenerator {
    fun generateMatrix(payload: String, size: Int = 21): Array<BooleanArray> {
        val grid = Array(size) { BooleanArray(size) }

        fun placeFinder(startRow: Int, startCol: Int) {
            for (r in 0..6) {
                for (c in 0..6) {
                    val isBorder = r == 0 || r == 6 || c == 0 || c == 6
                    val isCenter = r in 2..4 && c in 2..4
                    grid[startRow + r][startCol + c] = isBorder || isCenter
                }
            }
        }

        placeFinder(0, 0)
        placeFinder(0, size - 7)
        placeFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            grid[6][i] = i % 2 == 0
            grid[i][6] = i % 2 == 0
        }

        // Deterministic payload-derived bits using chained SHA-256 blocks
        val sha = MessageDigest.getInstance("SHA-256")
        var block = sha.digest(payload.toByteArray(Charsets.UTF_8))
        var bitIndex = 0

        fun nextBit(): Boolean {
            val byteIdx = (bitIndex / 8) % block.size
            if (bitIndex > 0 && bitIndex % (block.size * 8) == 0) {
                block = sha.digest(block)
            }
            val bit = ((block[byteIdx].toInt() shr (bitIndex % 8)) and 1) == 1
            bitIndex++
            return bit
        }

        for (r in 0 until size) {
            for (c in 0 until size) {
                val inTopLeft = r <= 7 && c <= 7
                val inTopRight = r <= 7 && c >= size - 8
                val inBottomLeft = r >= size - 8 && c <= 7
                val onTiming = r == 6 || c == 6
                if (!inTopLeft && !inTopRight && !inBottomLeft && !onTiming) {
                    grid[r][c] = nextBit()
                }
            }
        }

        return grid
    }
}
