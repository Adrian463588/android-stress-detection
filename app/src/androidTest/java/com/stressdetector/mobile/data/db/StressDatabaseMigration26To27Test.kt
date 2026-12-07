package com.stressdetector.mobile.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stressdetector.mobile.visual.data.VisualEvidenceRow
import com.stressdetector.mobile.visual.data.VisualReviewRow
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StressDatabaseMigration26To27Test {
    @Test
    fun upgradesAFileInPlaceAndCascadesVisualRows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-visual-${UUID.randomUUID()}.db"
        try {
            val initial = Room.databaseBuilder(context, StressDatabase::class.java, name).build()
            try {
                initial.verbatimDao().insertSession(
                    VerbatimSessionEntity("legacy-fixture", 100, 300, "", true, 1, "COMPLETED")
                )
                val sqlite = initial.openHelper.writableDatabase
                sqlite.execSQL("DROP TABLE visual_reviews")
                sqlite.execSQL("DROP TABLE visual_evidence")
                sqlite.version = 26
            } finally {
                initial.close()
            }
            val migrated = Room.databaseBuilder(context, StressDatabase::class.java, name)
                .addMigrations(StressDatabase.MIGRATION_26_27)
                .build()
            try {
                assertEquals("legacy-fixture", migrated.verbatimDao().getAllSessionsOnce().single().sessionId)
                val dao = migrated.visualObservationDao()
                dao.insertEvidence(VisualEvidenceRow("evidence-fixture", "legacy-fixture", "test-only"))
                dao.insertReview(VisualReviewRow("review-fixture", "legacy-fixture", "evidence-fixture", "test-only", 1))
                assertEquals(1, dao.evidence("legacy-fixture").first().size)
                migrated.openHelper.writableDatabase.execSQL("DELETE FROM verbatim_sessions WHERE sessionId='legacy-fixture'")
                assertTrue(dao.evidence("legacy-fixture").first().isEmpty())
                assertTrue(dao.reviews("legacy-fixture").first().isEmpty())
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }
}
