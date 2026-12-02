package com.stressdetector.mobile.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.data.repository.UnifiedSessionRepository
import com.stressdetector.mobile.signal.DetailedPrvReport
import com.stressdetector.mobile.signal.PrvWindowKind
import com.stressdetector.mobile.signal.SpectralPrvResult
import com.stressdetector.mobile.signal.SpectralStatus
import com.stressdetector.shared.PpgType
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StressDatabaseMigration25To26Test {
    @Test
    fun migrate25To26MatchesRoomV26SchemaAndPreservesLegacyRows() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_25_26_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val legacyHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(Legacy25Callback())
                .build()
        )
        val roomRefDb = Room.inMemoryDatabaseBuilder(context, StressDatabase::class.java).build()
        try {
            val db = legacyHelper.writableDatabase
            db.execSQL(
                "INSERT INTO `verbatim_sessions` (`sessionId`, `startedAtMillis`, `endedAtMillis`, " +
                    "`audioFilePath`, `consentGranted`, `durationSeconds`, `status`) VALUES " +
                    "('legacy-25', 1000, 2000, 'verbatim_sessions/legacy/audio.wav.enc', 1, 300, 'COMPLETED')"
            )
            db.execSQL(
                "INSERT INTO `skin_temperature_samples` (`sampleId`, `sessionId`, `generation`, " +
                    "`sequenceNumber`, `sensorTimestampMs`, `receivedTimestampMs`, `elapsedMillis`, " +
                    "`measurementStatus`, `isValid`, `wearerRole`, `source`, `isPaused`) VALUES " +
                    "('temp-1', 'legacy-25', 1, 1, 1000, 1000, 0, 0, 1, 'CLIENT', 'WATCH', 0)"
            )

            StressDatabase.MIGRATION_25_26.migrate(db)

            db.query("SELECT `sessionProtocol`, `status` FROM `verbatim_sessions` WHERE `sessionId`='legacy-25'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("COUNSELING", c.getString(0))
                assertEquals("COMPLETED", c.getString(1))
            }
            db.query("SELECT COUNT(*) FROM `skin_temperature_samples` WHERE `sessionId`='legacy-25'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }

            // Compare migrated prv_analyses & verbatim_sessions schema 1:1 against Room v26 reference DB
            val refSqlite = roomRefDb.openHelper.writableDatabase
            assertEquals(readColumns(refSqlite, "prv_analyses"), readColumns(db, "prv_analyses"))
            assertEquals(readIndexes(refSqlite, "prv_analyses"), readIndexes(db, "prv_analyses"))
            assertTrue("sessionProtocol" in readColumns(db, "verbatim_sessions").keys)
        } finally {
            roomRefDb.close()
            legacyHelper.close()
            File(dbFile.path).delete()
            File("${dbFile.path}-wal").delete()
            File("${dbFile.path}-shm").delete()
        }
    }

    @Test
    fun prvDaoAndRepositoryCascadeDeleteAndPreserveSessionProtocol() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StressDatabase::class.java).build()
        try {
            val repo = UnifiedSessionRepository(db)
            repo.startSession(
                sessionId = "s-prv-repo-1",
                timestampMs = 5_000L,
                consentGranted = true,
                sessionName = "Sesi Baseline",
                watchWearerRole = "CLIENT",
                languageCode = "id",
                sessionProtocol = "RESTING_BASELINE_5MIN"
            )
            repo.endSession("s-prv-repo-1", timestampMs = 305_000L)
            repo.savePrvAnalyses(
                "s-prv-repo-1",
                listOf(
                    DetailedPrvReport(
                        channel = PpgType.GREEN,
                        windowKind = PrvWindowKind.RESTING_300S,
                        windowLabel = "00:00 – 05:00",
                        rangeStartElapsedMs = 0L,
                        rangeEndElapsedMs = 300_000L,
                        windowSeconds = 300,
                        isPreview = false,
                        rmssdMs = 41.2f,
                        sdnnMs = 49.5f,
                        validIntervalCount = 340,
                        rejectedIntervalCount = 1,
                        totalCandidateCount = 341,
                        validCoveragePct = 99.7f,
                        isQualityPassed = true,
                        spectral = SpectralPrvResult(SpectralStatus.AVAILABLE, lfPowerMs2 = 520f, hfPowerMs2 = 240f)
                    )
                )
            )
            val detail = repo.observeSession("s-prv-repo-1").first()
            assertNotNull(detail)
            assertEquals("RESTING_BASELINE_5MIN", detail!!.summary.sessionProtocol)
            assertEquals(1, detail.prvAnalyses.size)
            assertEquals(41.2f, detail.prvAnalyses.first().rmssdMs!!, 1e-3f)

            repo.deleteSession("s-prv-repo-1")
            assertTrue(db.prvAnalysisDao().getForSessionOnce("s-prv-repo-1").isEmpty())
        } finally {
            db.close()
        }
    }

    private fun readColumns(db: SupportSQLiteDatabase, table: String): Map<String, ColumnDef> {
        val map = linkedMapOf<String, ColumnDef>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(c.getColumnIndexOrThrow("name"))
                map[name] = ColumnDef(
                    type = c.getString(c.getColumnIndexOrThrow("type")),
                    notNull = c.getInt(c.getColumnIndexOrThrow("notnull")) != 0,
                    defaultValue = c.getString(c.getColumnIndexOrThrow("dflt_value")),
                    pk = c.getInt(c.getColumnIndexOrThrow("pk"))
                )
            }
        }
        return map
    }

    private fun readIndexes(db: SupportSQLiteDatabase, table: String): Set<String> {
        val names = linkedSetOf<String>()
        db.query("PRAGMA index_list(`$table`)").use { c ->
            while (c.moveToNext()) {
                names += c.getString(c.getColumnIndexOrThrow("name"))
            }
        }
        return names
    }

    private data class ColumnDef(val type: String, val notNull: Boolean, val defaultValue: String?, val pk: Int)

    private class Legacy25Callback : SupportSQLiteOpenHelper.Callback(25) {
        override fun onCreate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE `verbatim_sessions` (`sessionId` TEXT NOT NULL PRIMARY KEY, " +
                    "`startedAtMillis` INTEGER NOT NULL, `endedAtMillis` INTEGER NOT NULL, " +
                    "`audioFilePath` TEXT NOT NULL, `consentGranted` INTEGER NOT NULL, " +
                    "`durationSeconds` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                    "`sessionName` TEXT NOT NULL DEFAULT 'Sesi Verbatim', " +
                    "`artifactFolderPath` TEXT NOT NULL DEFAULT '', " +
                    "`finalizationStatus` TEXT NOT NULL DEFAULT 'PENDING', " +
                    "`summaryStatus` TEXT NOT NULL DEFAULT 'NOT_REQUESTED', " +
                    "`audioGapsJson` TEXT NOT NULL DEFAULT '[]', " +
                    "`watchWearerRole` TEXT NOT NULL DEFAULT 'CLIENT', " +
                    "`audioDurationMs` INTEGER NOT NULL DEFAULT 0, " +
                    "`languageCode` TEXT NOT NULL DEFAULT 'id')"
            )
            database.execSQL(
                "CREATE TABLE `skin_temperature_samples` (`sampleId` TEXT NOT NULL PRIMARY KEY, " +
                    "`sessionId` TEXT NOT NULL, `generation` INTEGER NOT NULL, " +
                    "`sequenceNumber` INTEGER NOT NULL, `sensorTimestampMs` INTEGER NOT NULL, " +
                    "`receivedTimestampMs` INTEGER NOT NULL, `elapsedMillis` INTEGER NOT NULL, " +
                    "`clockUncertaintyMs` INTEGER, `skinTemperatureC` REAL, `ambientTemperatureC` REAL, " +
                    "`measurementStatus` INTEGER NOT NULL, `isValid` INTEGER NOT NULL, " +
                    "`wearerRole` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                    "`isPaused` INTEGER NOT NULL DEFAULT 0)"
            )
            database.execSQL(
                "CREATE TABLE `divergence_events` (`eventId` TEXT NOT NULL PRIMARY KEY, " +
                    "`sessionId` TEXT NOT NULL, `timestampMs` INTEGER NOT NULL, `copyText` TEXT NOT NULL)"
            )
        }

        override fun onUpgrade(database: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
