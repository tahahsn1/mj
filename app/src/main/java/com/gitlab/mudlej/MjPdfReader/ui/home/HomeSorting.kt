// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

data class HomeSort(val order: HomeSortOrder, val reversed: Boolean = false) {

    val comparator: Comparator<HomeItem>
        get() {
            val descending = descendingByDefault(order) != reversed
            return Comparator { a, b ->
                val known = isKnown(order, a)
                if (known != isKnown(order, b)) return@Comparator if (known) -1 else 1
                val byValue = if (descending) compareValue(order, b, a) else compareValue(order, a, b)
                if (byValue != 0) return@Comparator byValue
                if (order != HomeSortOrder.NAME) {
                    val byName = NaturalOrder.compare(a.sortKey, b.sortKey)
                    if (byName != 0) return@Comparator byName
                }
                a.uri.toString().compareTo(b.uri.toString())
            }
        }

    val byValue: Comparator<HomeItem>
        get() {
            val descending = descendingByDefault(order) != reversed
            return Comparator { a, b ->
                val known = isKnown(order, a)
                if (known != isKnown(order, b)) return@Comparator if (known) -1 else 1
                if (descending) compareValue(order, b, a) else compareValue(order, a, b)
            }
        }

    fun sort(items: List<HomeItem>): List<HomeItem> = items.sortedWith(comparator)

    companion object {
        val byName: Comparator<HomeItem> = Comparator { a, b ->
            val byName = NaturalOrder.compare(a.sortKey, b.sortKey)
            if (byName != 0) byName else a.uri.toString().compareTo(b.uri.toString())
        }

        fun descendingByDefault(order: HomeSortOrder): Boolean = order != HomeSortOrder.NAME

        private fun isKnown(order: HomeSortOrder, item: HomeItem): Boolean = when (order) {
            HomeSortOrder.NAME -> true
            HomeSortOrder.LAST_OPENED -> item.hasBeenOpened
            HomeSortOrder.DATE_MODIFIED -> item.lastModified > 0
            HomeSortOrder.SIZE -> item.sizeBytes > 0
            HomeSortOrder.PAGE_COUNT -> item.length > 0
            HomeSortOrder.PROGRESS -> item.readingStarted
        }

        private fun compareValue(order: HomeSortOrder, a: HomeItem, b: HomeItem): Int = when (order) {
            HomeSortOrder.NAME -> NaturalOrder.compare(a.sortKey, b.sortKey)
            HomeSortOrder.LAST_OPENED -> a.lastOpened.compareTo(b.lastOpened)
            HomeSortOrder.DATE_MODIFIED -> a.lastModified.compareTo(b.lastModified)
            HomeSortOrder.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
            HomeSortOrder.PAGE_COUNT -> a.length.compareTo(b.length)
            HomeSortOrder.PROGRESS -> a.progressPercent.compareTo(b.progressPercent)
        }
    }
}

class NameOrder {
    @Volatile private var ranks: Map<String, Int> = emptyMap()

    fun sort(items: List<HomeItem>, sort: HomeSort, remember: Boolean = false): List<HomeItem> {
        val named = byName(items, remember)
        return when {
            sort.order != HomeSortOrder.NAME -> named.sortedWith(sort.byValue)
            sort.reversed -> named.asReversed().sortedWith(sort.comparator)
            else -> named
        }
    }

    private fun byName(items: List<HomeItem>, remember: Boolean): List<HomeItem> {
        val known = ranks
        val rest = ArrayList<HomeItem>()
        val hinted = if (known.isEmpty()) items else hinted(items, known, rest)
        val sorted = hinted.sortedWith(HomeSort.byName)
        val unchanged = rest.isEmpty() && sorted.size == known.size && sameOrder(hinted, sorted)
        if (remember && !unchanged) {
            val fresh = HashMap<String, Int>(sorted.size * 2)
            for (item in sorted) fresh.getOrPut(item.stableKey) { fresh.size }
            ranks = fresh
        }
        return sorted
    }

    private fun hinted(items: List<HomeItem>, known: Map<String, Int>, rest: MutableList<HomeItem>): List<HomeItem> {
        val hinted = ArrayList<HomeItem>(items.size)
        if (items.size * SPARSE < known.size) {
            val ranked = ArrayList<Pair<Int, HomeItem>>(items.size)
            for (item in items) {
                val rank = known[item.stableKey]
                if (rank == null) rest.add(item) else ranked.add(rank to item)
            }
            ranked.sortBy { it.first }
            ranked.mapTo(hinted) { it.second }
        } else {
            val slots = arrayOfNulls<HomeItem>(known.size)
            for (item in items) {
                val rank = known[item.stableKey]
                if (rank == null || slots[rank] != null) rest.add(item) else slots[rank] = item
            }
            slots.filterNotNullTo(hinted)
        }
        hinted.addAll(rest)
        return hinted
    }

    private fun sameOrder(first: List<HomeItem>, second: List<HomeItem>): Boolean {
        for (index in first.indices) if (first[index] !== second[index]) return false
        return true
    }

    private companion object {
        const val SPARSE = 8
    }
}

object NaturalOrder : Comparator<String> {

    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        var zeroTie = 0
        while (i < a.length && j < b.length) {
            if (Character.isDigit(a[i]) && Character.isDigit(b[j])) {
                val endA = digitRunEnd(a, i)
                val endB = digitRunEnd(b, j)
                val byNumber = compareNumbers(a, i, endA, b, j, endB)
                if (byNumber != 0) return byNumber
                if (zeroTie == 0) zeroTie = (endA - i).compareTo(endB - j)
                i = endA
                j = endB
            } else {
                val byChar = a[i].compareTo(b[j])
                if (byChar != 0) return byChar
                i++
                j++
            }
        }
        val byRest = (a.length - i).compareTo(b.length - j)
        return if (byRest != 0) byRest else zeroTie
    }

    private fun digitRunEnd(text: String, start: Int): Int {
        var end = start
        while (end < text.length && Character.isDigit(text[end])) end++
        return end
    }

    private fun compareNumbers(a: String, startA: Int, endA: Int, b: String, startB: Int, endB: Int): Int {
        val firstA = firstSignificant(a, startA, endA)
        val firstB = firstSignificant(b, startB, endB)
        val byLength = (endA - firstA).compareTo(endB - firstB)
        if (byLength != 0) return byLength
        var i = firstA
        var j = firstB
        while (i < endA) {
            val byDigit = Character.digit(a[i], 10).compareTo(Character.digit(b[j], 10))
            if (byDigit != 0) return byDigit
            i++
            j++
        }
        return 0
    }

    private fun firstSignificant(text: String, start: Int, end: Int): Int {
        var index = start
        while (index < end - 1 && Character.digit(text[index], 10) == 0) index++
        return index
    }
}
