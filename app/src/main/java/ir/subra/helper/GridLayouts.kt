package ir.subra.helper

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

data class CellPos(val row: Int, val colPos: Float, val index: Int)

data class GridLayoutSpec(
    val mode: Int,
    val rows: Int,
    val cols: Int,
    val cells: List<CellPos>
)

data class CardSignature(
    val dHash: Long,
    val avgR: Int,
    val avgG: Int,
    val avgB: Int
)

object GridLayouts {
    val PAIR_COLORS = intArrayOf(
        Color.parseColor("#FF5252"),
        Color.parseColor("#FFAB40"),
        Color.parseColor("#FFD740"),
        Color.parseColor("#69F0AE"),
        Color.parseColor("#40C4FF"),
        Color.parseColor("#E040FB"),
        Color.parseColor("#FF4081"),
        Color.parseColor("#64FFDA"),
        Color.parseColor("#B2FF59"),
        Color.parseColor("#536DFE"),
        Color.parseColor("#FF6E40"),
        Color.parseColor("#FFFF00"),
        Color.parseColor("#18FFFF"),
        Color.parseColor("#EA80FC"),
        Color.parseColor("#CCFF90")
    )

    fun getLayout(mode: Int): GridLayoutSpec {
        return when (mode) {
            18 -> {
                val list = mutableListOf<CellPos>()
                var idx = 1
                for (r in 0 until 4) {
                    for (c in 0 until 4) {
                        list.add(CellPos(r, c.toFloat(), idx++))
                    }
                }
                list.add(CellPos(4, 1.0f, idx++))
                list.add(CellPos(4, 2.0f, idx))
                GridLayoutSpec(18, 5, 4, list)
            }
            24 -> {
                val list = mutableListOf<CellPos>()
                var idx = 1
                for (r in 0 until 4) {
                    for (c in 0 until 5) {
                        list.add(CellPos(r, c.toFloat(), idx++))
                    }
                }
                for (c in 0 until 4) {
                    list.add(CellPos(4, c + 0.5f, idx++))
                }
                GridLayoutSpec(24, 5, 5, list)
            }
            else -> {
                val list = mutableListOf<CellPos>()
                var idx = 1
                for (r in 0 until 6) {
                    for (c in 0 until 5) {
                        list.add(CellPos(r, c.toFloat(), idx++))
                    }
                }
                GridLayoutSpec(30, 6, 5, list)
            }
        }
    }

    fun computeSignature(bitmap: Bitmap): CardSignature {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val pixels = IntArray(9 * 8)
        scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        if (scaled != bitmap) scaled.recycle()

        var hash = 0L
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L

        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val p1 = pixels[y * 9 + x]
                val p2 = pixels[y * 9 + (x + 1)]

                val r1 = Color.red(p1)
                val g1 = Color.green(p1)
                val b1 = Color.blue(p1)
                sumR += r1
                sumG += g1
                sumB += b1

                val l1 = (r1 * 299 + g1 * 587 + b1 * 114) / 1000
                val l2 = (Color.red(p2) * 299 + Color.green(p2) * 587 + Color.blue(p2) * 114) / 1000

                if (l1 > l2) {
                    hash = hash or (1L shl (y * 8 + x))
                }
            }
        }

        return CardSignature(
            dHash = hash,
            avgR = (sumR / 64).toInt(),
            avgG = (sumG / 64).toInt(),
            avgB = (sumB / 64).toInt()
        )
    }

    fun hammingDistance(a: Long, b: Long): Int {
        return java.lang.Long.bitCount(a xor b)
    }

    fun colorDistance(a: CardSignature, b: CardSignature): Int {
        return abs(a.avgR - b.avgR) + abs(a.avgG - b.avgG) + abs(a.avgB - b.avgB)
    }

    fun isCardOpened(curr: CardSignature, back: CardSignature): Boolean {
        val hDist = hammingDistance(curr.dHash, back.dHash)
        val cDist = colorDistance(curr, back)
        return hDist >= 7 || cDist >= 45
    }

    fun isSamePair(a: CardSignature, b: CardSignature): Boolean {
        val hDist = hammingDistance(a.dHash, b.dHash)
        val cDist = colorDistance(a, b)
        return (hDist <= 11 && cDist <= 70) || (hDist <= 8 && cDist <= 105)
    }
}
