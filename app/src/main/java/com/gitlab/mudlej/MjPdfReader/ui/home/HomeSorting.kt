// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

data class HomeSort(val order: HomeSortOrder, val reversed: Boolean = false) {

    val comparator: Comparator<HomeItem>
        get() {
            val byValue = valueComparator(order)
            val directed = if (descendingByDefault(order) != reversed) byValue.reversed() else byValue
            return compareBy<HomeItem> { if (isKnown(order, it)) 0 else 1 }
                .then(directed)
                .then(byName)
                .thenBy { it.uri.toString() }
        }

    fun sort(items: List<HomeItem>): List<HomeItem> = items.sortedWith(comparator)

    companion object {
        private val byName: Comparator<HomeItem> = Comparator { a, b -> NaturalOrder.compare(a.sortKey, b.sortKey) }

        fun descendingByDefault(order: HomeSortOrder): Boolean = order != HomeSortOrder.NAME

        private fun isKnown(order: HomeSortOrder, item: HomeItem): Boolean = when (order) {
            HomeSortOrder.NAME -> true
            HomeSortOrder.LAST_OPENED -> item.hasBeenOpened
            HomeSortOrder.DATE_MODIFIED -> item.lastModified > 0
            HomeSortOrder.SIZE -> item.sizeBytes > 0
            HomeSortOrder.PAGE_COUNT -> item.length > 0
            HomeSortOrder.PROGRESS -> item.readingStarted
        }

        private fun valueComparator(order: HomeSortOrder): Comparator<HomeItem> = when (order) {
            HomeSortOrder.NAME -> byName
            HomeSortOrder.LAST_OPENED -> compareBy { it.lastOpened }
            HomeSortOrder.DATE_MODIFIED -> compareBy { it.lastModified }
            HomeSortOrder.SIZE -> compareBy { it.sizeBytes }
            HomeSortOrder.PAGE_COUNT -> compareBy { it.length }
            HomeSortOrder.PROGRESS -> compareBy { it.progressPercent }
        }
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
