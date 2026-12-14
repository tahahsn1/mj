// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.data

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.barteksc.pdfviewer.model.CropMargins
import com.gitlab.mudlej.MjPdfReader.data.entity.PdfRecord
import com.gitlab.mudlej.MjPdfReader.data.entity.ReadingStatus
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OversizedCropMarginsTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "oversized-crop-margins-test.db"
    private var database: AppDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    private fun open(): AppDatabase {
        database?.close()
        return AppDatabase.build(context, databaseName).also { database = it }
    }

    private fun record(hash: String, cropMargins: String?, version: Int) = PdfRecord(
        hash = hash,
        pageNumber = 12,
        uri = Uri.parse("content://books/$hash"),
        length = 80_000,
        fileName = "$hash.pdf",
        password = null,
        lastOpened = LocalDateTime.of(2026, 12, 13, 21, 19),
        reading = ReadingStatus.READING,
        favorite = true,
        cropMargins = cropMargins,
        cropMarginsVersion = version,
    )

    @Test
    fun aRecordWithCropMarginsTooLargeToReadIsReadableAgainAfterTheDatabaseReopens() = runBlocking {
        val small = "7;0.100000,0.100000,0.900000,0.900000;0.100000,0.100000,0.900000,0.900000;"
        open().pdfRecordDao().insertAll(
            listOf(
                record("huge", "7".repeat(3 * 1024 * 1024), 7),
                record("small", small, 7),
            ),
        )

        val dao = open().pdfRecordDao()

        val all = dao.observeAll().first().associateBy { it.hash }
        assertEquals(setOf("huge", "small"), all.keys)
        assertNull(all.getValue("huge").cropMargins)
        assertEquals(0, all.getValue("huge").cropMarginsVersion)
        assertEquals(12, all.getValue("huge").pageNumber)
        assertEquals(true, all.getValue("huge").favorite)
        assertEquals(small, all.getValue("small").cropMargins)
        assertEquals(7, all.getValue("small").cropMarginsVersion)
        assertNull(dao.findCropMargins("huge", 7))
        assertEquals("huge", dao.findByHash("huge")?.hash)
    }

    @Test
    fun cropMarginsTooLargeToReadBackAreNotSaved() = runBlocking {
        val opened = open()
        val repository = PdfRepository(opened)
        opened.pdfRecordDao().insert(record("book", null, 0))

        repository.setCropMargins("book", "7".repeat(CropMargins.MAX_STORAGE_LENGTH + 1), 7)
        assertNull(opened.pdfRecordDao().findByHash("book")?.cropMargins)

        repository.setCropMargins("book", "7".repeat(CropMargins.MAX_STORAGE_LENGTH), 7)
        assertEquals(CropMargins.MAX_STORAGE_LENGTH, opened.pdfRecordDao().findCropMargins("book", 7)?.length)
    }
}
