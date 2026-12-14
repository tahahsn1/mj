// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.data

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.github.barteksc.pdfviewer.model.CropMargins

internal object OversizedCropMargins {
    fun fits(cropMargins: String?): Boolean {
        return cropMargins == null || cropMargins.length <= CropMargins.MAX_STORAGE_LENGTH
    }

    fun clear(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE PdfRecord SET cropMargins = NULL, cropMarginsVersion = 0 " +
                "WHERE length(cropMargins) > ${CropMargins.MAX_STORAGE_LENGTH}"
        )
    }

    val clearWhenTheDatabaseOpens = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            clear(db)
        }
    }
}
