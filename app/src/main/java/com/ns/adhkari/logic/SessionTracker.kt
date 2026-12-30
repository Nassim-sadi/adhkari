package com.ns.adhkari.logic

import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.SessionStatus
import kotlin.math.ceil

object SessionTracker {

    fun buildInitialRemainingMap(items: List<DhikrItem>): Map<String, Int> =
        items.associate { it.id to it.targetCount }

    fun remainingFor(item: DhikrItem, remainingMap: Map<String, Int>): Int =
        (remainingMap[item.id] ?: item.targetCount).coerceIn(0, item.targetCount)

    fun decrementItem(
        item: DhikrItem,
        remainingMap: Map<String, Int>
    ): Map<String, Int> {
        val current = remainingFor(item, remainingMap)
        if (current <= 0) return remainingMap
        return remainingMap.toMutableMap().apply {
            this[item.id] = current - 1
        }
    }

    fun incrementItem(
        item: DhikrItem,
        remainingMap: Map<String, Int>
    ): Map<String, Int> {
        val current = remainingFor(item, remainingMap)
        if (current >= item.targetCount) return remainingMap
        return remainingMap.toMutableMap().apply {
            this[item.id] = current + 1
        }
    }

    fun markItemDone(
        item: DhikrItem,
        remainingMap: Map<String, Int>
    ): Map<String, Int> {
        if (remainingFor(item, remainingMap) == 0) return remainingMap
        return remainingMap.toMutableMap().apply {
            this[item.id] = 0
        }
    }

    fun markAllRemainingDone(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>
    ): Map<String, Int> {
        val mutable = remainingMap.toMutableMap()
        items.forEach { mutable[it.id] = 0 }
        return mutable
    }

    fun completedItemCount(items: List<DhikrItem>, remainingMap: Map<String, Int>): Int =
        items.count { remainingFor(it, remainingMap) == 0 }

    fun isSessionComplete(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        alreadyMarkedComplete: Boolean
    ): Boolean {
        if (items.isEmpty()) return false
        return alreadyMarkedComplete || items.all { remainingFor(it, remainingMap) == 0 }
    }

    /**
     * Returns the index of the first item that is not yet complete (remaining > 0),
     * or null if [items] is empty, [alreadyMarkedComplete] is true, or all items are done.
     */
    fun firstIncompleteIndex(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        alreadyMarkedComplete: Boolean = false
    ): Int? {
        if (items.isEmpty() || alreadyMarkedComplete) return null
        val index = items.indexOfFirst { remainingFor(it, remainingMap) > 0 }
        return if (index >= 0) index else null
    }

    /**
     * Returns the index of the next incomplete item after [afterIndex], wrapping around
     * to earlier incomplete items if all subsequent items are already done.
     * Returns null if no other incomplete item remains.
     */
    fun nextIncompleteIndex(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        afterIndex: Int
    ): Int? {
        if (items.isEmpty()) return null
        for (i in (afterIndex + 1) until items.size) {
            if (remainingFor(items[i], remainingMap) > 0) return i
        }
        val upper = afterIndex.coerceAtMost(items.size)
        for (i in 0 until upper) {
            if (remainingFor(items[i], remainingMap) > 0) return i
        }
        return null
    }

    fun sessionStatus(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        alreadyMarkedComplete: Boolean
    ): SessionStatus {
        if (isSessionComplete(items, remainingMap, alreadyMarkedComplete)) {
            return SessionStatus.DONE
        }
        val anyStarted = items.any { remainingFor(it, remainingMap) < it.targetCount }
        return if (anyStarted) SessionStatus.IN_PROGRESS else SessionStatus.PENDING
    }

    fun progressFraction(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        alreadyMarkedComplete: Boolean
    ): Float {
        if (items.isEmpty()) return 0f
        if (alreadyMarkedComplete) return 1f
        val done = completedItemCount(items, remainingMap)
        return (done.toFloat() / items.size.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Estimates reading time in minutes based on remaining repetitions and Arabic text length.
     */
    fun estimatedMinutesRemaining(
        items: List<DhikrItem>,
        remainingMap: Map<String, Int>,
        alreadyMarkedComplete: Boolean
    ): Int {
        if (alreadyMarkedComplete || items.isEmpty()) return 0
        var totalSeconds = 0.0
        for (item in items) {
            val rem = remainingFor(item, remainingMap)
            if (rem > 0) {
                val words = countWords(item.arabicPlain).coerceAtLeast(3)
                val secPerRep = (words / 2.6).coerceAtLeast(1.6)
                totalSeconds += rem * secPerRep
            }
        }
        if (totalSeconds <= 0.0) return 0
        return ceil(totalSeconds / 60.0).toInt().coerceAtLeast(1)
    }

    private fun countWords(text: String): Int {
        var count = 0
        var inWord = false
        for (i in 0 until text.length) {
            val isSpace = text[i].isWhitespace()
            if (!isSpace && !inWord) {
                count++
                inWord = true
            } else if (isSpace) {
                inWord = false
            }
        }
        return count
    }
}
