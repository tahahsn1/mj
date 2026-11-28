// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.text_mode

import com.gitlab.mudlej.MjPdfReader.pdf.PdfExtractor

object TextModeTextPresence {

    fun hasText(extractor: PdfExtractor): Boolean? {
        val pageCount = runCatching { extractor.getPageCount() }.getOrNull() ?: return null
        return hasText(pageCount, extractor::getPageCharCount)
    }

    fun hasText(pageCount: Int, charCount: (pageNumber: Int) -> Int?): Boolean? {
        if (pageCount <= 0) return null
        var unknown = false
        for (pageIndex in DocumentTextProfileBuilder.samplePageIndexes(pageCount)) {
            val count = charCount(pageIndex + 1)
            if (count == null) {
                unknown = true
            } else if (count > 0) {
                return true
            }
        }
        return if (unknown) null else false
    }
}
