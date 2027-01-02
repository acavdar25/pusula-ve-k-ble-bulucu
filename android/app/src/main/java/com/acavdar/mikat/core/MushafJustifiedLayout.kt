package com.acavdar.mikat.core

/**
 * Pure-Kotlin, zero-drift two-sided justified RTL Mushaf line layout engine.
 *
 * Android 15+ (API 35/36) has an OS-level coordinate bug in StaticLayout when
 * JUSTIFICATION_MODE_INTER_WORD is active (getPrimaryHorizontal, getSelectionPath,
 * and getOffsetForPosition return drifted coordinates).
 *
 * By packing measured word tokens into RTL lines ourselves and distributing
 * inter-word space explicitly:
 * 1. Every full line spans cleanly edge-to-edge (right == maxWidthPx, left == 0f),
 *    matching a real printed Türkiye / Medine Mushaf.
 * 2. Every word's exact (left, top, right, bottom) rectangle is known mathematically,
 *    making the translucent gliding word cursor and ayah tap hit-testing 100% exact
 *    on every Android version and device.
 */
data class MushafMeasureToken(
    val text: String,
    val ayahGlobalNumber: Int,
    val word1Based: Int?,
    val isAllah: Boolean,
    val isRosette: Boolean,
    val attachToPrevious: Boolean,
    val widthPx: Float,
    val heightPx: Float,
    val baselinePx: Float,
    val keepWithPrevious: Boolean = false
)

data class MushafPlacedToken(
    val tokenIndex: Int,
    val text: String,
    val ayahGlobalNumber: Int,
    val word1Based: Int?,
    val isAllah: Boolean,
    val isRosette: Boolean,
    val leftPx: Float,
    val rightPx: Float,
    val topPx: Float,
    val bottomPx: Float,
    val lineIndex: Int
)

data class MushafPlacedLine(
    val lineIndex: Int,
    val topPx: Float,
    val bottomPx: Float,
    val baselineYPx: Float,
    val isJustified: Boolean,
    val tokens: List<MushafPlacedToken>
)

data class MushafJustifiedParagraph(
    val lines: List<MushafPlacedLine>,
    val totalHeightPx: Float,
    val maxWidthPx: Float
)

object MushafJustifiedLayout {

    /**
     * Packs RTL Arabic tokens into balanced two-sided justified Mushaf lines.
     *
     * @param tokens Measured tokens in logical reading order (right-to-left).
     * @param maxWidthPx Available horizontal width in pixels.
     * @param baseSpacePx Natural space width between words in pixels.
     * @param minLineHeightPx Minimum line height in pixels (e.g. fontSizePx * 1.75f).
     * @param justifyFinalLineWhenFull If true (e.g. surah continues onto next page), the last
     *   line is also edge-to-edge justified when it fills at least 55% of the width; otherwise
     *   the final line is flush-right unless it fills >= 88% of the width.
     */
    fun packJustifiedRtlLines(
        tokens: List<MushafMeasureToken>,
        maxWidthPx: Float,
        baseSpacePx: Float,
        minLineHeightPx: Float,
        justifyFinalLineWhenFull: Boolean
    ): MushafJustifiedParagraph {
        if (tokens.isEmpty() || maxWidthPx <= 1f) {
            return MushafJustifiedParagraph(emptyList(), 0f, maxWidthPx.coerceAtLeast(0f))
        }

        val tightSpacePx = (baseSpacePx * 0.58f).coerceAtLeast(1.5f)
        // Mild compression floor (~78% of natural space): prevents words from ever touching
        // while allowing a nearly-fitting word to stay on the line instead of leaving a river gap.
        val minSpacePx = (baseSpacePx * 0.78f).coerceAtLeast(2.5f)

        // 1) Group tokens into atomic clusters so:
        //    - waqf marks & ayah rosettes (﴿١﴾) never orphan alone at the start of a new line (tight gap),
        //    - bound nida/short-word pairs (e.g. يَا خَالِقُ, يَٓا اَيُّهَا) never split across lines
        //      while still receiving normal uniform inter-word spacing.
        val clusters = ArrayList<MutableList<Int>>()
        tokens.forEachIndexed { idx, tok ->
            if ((tok.attachToPrevious || tok.keepWithPrevious) && clusters.isNotEmpty()) {
                clusters.last().add(idx)
            } else {
                clusters.add(mutableListOf(idx))
            }
        }

        val clusterCount = clusters.size
        // Pure width = token widths + tight gaps only; internal word gaps (keepWithPrevious)
        // are counted in clusterInternalWordGaps so they stretch/shrink uniformly with inter-cluster gaps.
        val clusterPureWidths = FloatArray(clusterCount)
        val clusterInternalWordGaps = IntArray(clusterCount)
        for (cIdx in 0 until clusterCount) {
            val cluster = clusters[cIdx]
            var w = 0f
            var internalGaps = 0
            for (i in cluster.indices) {
                val t = tokens[cluster[i]]
                w += t.widthPx
                if (i > 0) {
                    if (t.attachToPrevious) {
                        w += tightSpacePx
                    } else {
                        internalGaps++
                    }
                }
            }
            clusterPureWidths[cIdx] = w
            clusterInternalWordGaps[cIdx] = internalGaps
        }

        // Prefix sums for O(1) range width & internal word gap lookup during Knuth-Plass DP.
        val prefixPureW = FloatArray(clusterCount + 1)
        val prefixInternalGaps = IntArray(clusterCount + 1)
        for (i in 0 until clusterCount) {
            prefixPureW[i + 1] = prefixPureW[i] + clusterPureWidths[i]
            prefixInternalGaps[i + 1] = prefixInternalGaps[i] + clusterInternalWordGaps[i]
        }

        // 2) Knuth-Plass optimal balanced line breaking (O(N * K), < 0.2 ms per Mushaf page):
        // Minimizes the sum of cubic gap-deviation badness across the whole paragraph so
        // adjacent lines stay evenly spaced instead of alternating wide rivers and cramped lines.
        val dp = DoubleArray(clusterCount + 1) { Double.POSITIVE_INFINITY }
        val nextBreak = IntArray(clusterCount) { it + 1 }
        dp[clusterCount] = 0.0

        val stretchTolerance = (baseSpacePx * 0.65f).coerceAtLeast(1f)
        val shrinkTolerance = (baseSpacePx - minSpacePx).coerceAtLeast(1f)

        for (i in clusterCount - 1 downTo 0) {
            for (j in i until clusterCount) {
                val interClusterGaps = j - i
                val internalGaps = prefixInternalGaps[j + 1] - prefixInternalGaps[i]
                val totalWordGaps = interClusterGaps + internalGaps
                val sumPureW = prefixPureW[j + 1] - prefixPureW[i]
                val minLineW = sumPureW + totalWordGaps * minSpacePx
                if (interClusterGaps > 0 && minLineW > maxWidthPx + 0.5f) {
                    break
                }

                val isLastLine = (j == clusterCount - 1)
                val lineBadness: Double = when {
                    totalWordGaps == 0 -> {
                        if (isLastLine) {
                            // Discourage a tiny orphan single word at the end of a paragraph
                            if (sumPureW < maxWidthPx * 0.30f) 3.0 else 0.4
                        } else {
                            // Avoid single-word non-final lines unless a single cluster exceeds line width
                            10_000.0
                        }
                    }
                    isLastLine -> {
                        val naturalW = sumPureW + totalWordGaps * baseSpacePx
                        val fillRatio = naturalW / maxWidthPx
                        if (justifyFinalLineWhenFull && fillRatio >= 0.55f) {
                            val actualGap = (maxWidthPx - sumPureW) / totalWordGaps
                            val r = if (actualGap >= baseSpacePx) {
                                ((actualGap - baseSpacePx) / stretchTolerance).toDouble()
                            } else {
                                ((baseSpacePx - actualGap) / shrinkTolerance).toDouble()
                            }
                            0.85 * (r * r * r + 0.35 * r * r) + 1.0
                        } else if (fillRatio < 0.25f) {
                            2.2
                        } else {
                            0.3
                        }
                    }
                    else -> {
                        val actualGap = (maxWidthPx - sumPureW) / totalWordGaps
                        val r = if (actualGap >= baseSpacePx) {
                            ((actualGap - baseSpacePx) / stretchTolerance).toDouble()
                        } else {
                            ((baseSpacePx - actualGap) / shrinkTolerance).toDouble()
                        }
                        // Cubic TeX-style badness heavily penalizes extreme rivers & forces balance
                        (r * r * r) + 0.35 * (r * r) + 1.2
                    }
                }

                val totalCost = lineBadness + dp[j + 1]
                if (totalCost < dp[i]) {
                    dp[i] = totalCost
                    nextBreak[i] = j + 1
                }
            }
        }

        val rawLines = ArrayList<List<List<Int>>>()
        var lineStart = 0
        while (lineStart < clusterCount) {
            val lineEnd = nextBreak[lineStart].coerceIn(lineStart + 1, clusterCount)
            val lineClusters = ArrayList<List<Int>>(lineEnd - lineStart)
            for (k in lineStart until lineEnd) {
                lineClusters.add(clusters[k])
            }
            rawLines.add(lineClusters)
            lineStart = lineEnd
        }

        // 3) Lay out each line right-to-left with exact justification coordinates.
        val placedLines = ArrayList<MushafPlacedLine>(rawLines.size)
        var cursorY = 0f

        for (lineIdx in rawLines.indices) {
            val lineClusters = rawLines[lineIdx]
            val lineTokenIndices = lineClusters.flatten()
            val isLastLine = lineIdx == rawLines.lastIndex

            var sumTokenWidths = 0f
            var tightGapCount = 0
            var maxBaseline = 0f
            var maxDescent = 0f

            for (pos in lineTokenIndices.indices) {
                val t = tokens[lineTokenIndices[pos]]
                sumTokenWidths += t.widthPx
                if (pos > 0 && t.attachToPrevious) tightGapCount++
                if (t.baselinePx > maxBaseline) maxBaseline = t.baselinePx
                val descent = (t.heightPx - t.baselinePx).coerceAtLeast(0f)
                if (descent > maxDescent) maxDescent = descent
            }

            val stretchGapCount = (lineTokenIndices.size - 1) - tightGapCount
            val naturalWidth = sumTokenWidths + tightGapCount * tightSpacePx + stretchGapCount * baseSpacePx
            val minLineWidth = sumTokenWidths + tightGapCount * tightSpacePx + stretchGapCount * minSpacePx
            val fillRatio = naturalWidth / maxWidthPx

            // At very large zoom (36-40sp), if a line holds only 2 short clusters (<50% width),
            // avoid tearing them apart across the entire screen; keep all normal lines edge-to-edge justified.
            val extremeTwoWordCanyon = (stretchGapCount == 1 && fillRatio < 0.50f)
            val shouldJustify = stretchGapCount > 0 && !extremeTwoWordCanyon && (
                !isLastLine ||
                    (justifyFinalLineWhenFull && fillRatio >= 0.55f) ||
                    fillRatio >= 0.88f
                )

            val stretchGapPx = if (shouldJustify) {
                val availableForStretch = maxWidthPx - sumTokenWidths - (tightGapCount * tightSpacePx)
                (availableForStretch / stretchGapCount).coerceAtLeast(minSpacePx * 0.95f)
            } else if (extremeTwoWordCanyon) {
                baseSpacePx * 1.25f
            } else {
                baseSpacePx
            }

            val naturalLineHeight = maxBaseline + maxDescent
            val minBreathing = (naturalLineHeight * 1.12f)
            val lineHeight = maxOf(minBreathing, minLineHeightPx)
            val extraLeading = (lineHeight - naturalLineHeight) * 0.5f
            val baselineY = cursorY + extraLeading + maxBaseline

            val placedTokens = ArrayList<MushafPlacedToken>(lineTokenIndices.size)
            var cursorRight = maxWidthPx
            val fitsWithinWidth = minLineWidth <= maxWidthPx + 0.5f

            for (pos in lineTokenIndices.indices) {
                val idx = lineTokenIndices[pos]
                val t = tokens[idx]
                val right = cursorRight
                val canSnapLeft = shouldJustify && pos == lineTokenIndices.lastIndex && fitsWithinWidth
                val left = if (canSnapLeft) {
                    // Snap the final token on a justified line cleanly to 0f to eliminate float rounding drift
                    0f
                } else if (fitsWithinWidth) {
                    (right - t.widthPx).coerceAtLeast(0f)
                } else {
                    // Oversized single cluster at extreme zoom: preserve natural non-overlapping spacing
                    right - t.widthPx
                }
                val finalRight = if (canSnapLeft) {
                    t.widthPx.coerceAtMost(maxWidthPx)
                } else {
                    right
                }
                val tokTop = baselineY - t.baselinePx
                val tokBottom = tokTop + t.heightPx

                placedTokens.add(
                    MushafPlacedToken(
                        tokenIndex = idx,
                        text = t.text,
                        ayahGlobalNumber = t.ayahGlobalNumber,
                        word1Based = t.word1Based,
                        isAllah = t.isAllah,
                        isRosette = t.isRosette,
                        leftPx = left,
                        rightPx = finalRight,
                        topPx = tokTop,
                        bottomPx = tokBottom,
                        lineIndex = lineIdx
                    )
                )

                if (pos < lineTokenIndices.lastIndex) {
                    val nextTok = tokens[lineTokenIndices[pos + 1]]
                    val gap = if (nextTok.attachToPrevious) tightSpacePx else stretchGapPx
                    cursorRight = left - gap
                }
            }

            placedLines.add(
                MushafPlacedLine(
                    lineIndex = lineIdx,
                    topPx = cursorY,
                    bottomPx = cursorY + lineHeight,
                    baselineYPx = baselineY,
                    isJustified = shouldJustify,
                    tokens = placedTokens
                )
            )
            cursorY += lineHeight
        }

        return MushafJustifiedParagraph(
            lines = placedLines,
            totalHeightPx = cursorY,
            maxWidthPx = maxWidthPx
        )
    }

    /**
     * Exact tap hit-testing: returns the ayahGlobalNumber of the tapped word (or nearest word on the tapped line).
     */
    fun findTappedAyahGlobal(paragraph: MushafJustifiedParagraph, tapX: Float, tapY: Float): Int? {
        if (paragraph.lines.isEmpty()) return null
        val line = paragraph.lines.firstOrNull { tapY >= it.topPx && tapY <= it.bottomPx }
            ?: paragraph.lines.minByOrNull { l ->
                val mid = (l.topPx + l.bottomPx) * 0.5f
                kotlin.math.abs(tapY - mid)
            }
            ?: return null
        if (line.tokens.isEmpty()) return null

        val direct = line.tokens.firstOrNull { tapX >= it.leftPx && tapX <= it.rightPx }
        if (direct != null) return direct.ayahGlobalNumber

        // If tap landed in a justified space gap between words on the same line, pick closest word
        return line.tokens.minByOrNull { tok ->
            when {
                tapX < tok.leftPx -> tok.leftPx - tapX
                tapX > tok.rightPx -> tapX - tok.rightPx
                else -> 0f
            }
        }?.ayahGlobalNumber
    }

    /**
     * Finds all placed word tokens matching the active reciting ayah and 1-based QDC word index.
     * Supports 1-to-2 Turkish Mushaf splits (e.g. يَٓا + اَيُّهَا) and 2-to-1 merges (e.g. كُلَّمَا).
     */
    fun findActiveWordTokens(
        paragraph: MushafJustifiedParagraph,
        playingAyahGlobal: Int?,
        activeWord1Based: Int?
    ): List<MushafPlacedToken> {
        if (playingAyahGlobal == null || activeWord1Based == null) return emptyList()
        val matches = ArrayList<MushafPlacedToken>(2)
        for (line in paragraph.lines) {
            for (tok in line.tokens) {
                if (tok.ayahGlobalNumber == playingAyahGlobal &&
                    QuranRepository.matchesActiveWordSlot(tok.word1Based, activeWord1Based)
                ) {
                    matches.add(tok)
                }
            }
        }
        return matches
    }

    /**
     * Finds the first placed word token for the active reciting ayah and 1-based word index.
     */
    fun findActiveWordToken(
        paragraph: MushafJustifiedParagraph,
        playingAyahGlobal: Int?,
        activeWord1Based: Int?
    ): MushafPlacedToken? = findActiveWordTokens(paragraph, playingAyahGlobal, activeWord1Based).firstOrNull()
}
