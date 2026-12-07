package com.stressdetector.mobile.visual.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.stressdetector.mobile.data.db.VerbatimSessionEntity
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "visual_evidence",
    foreignKeys = [
        ForeignKey(
            entity = VerbatimSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class VisualEvidenceRow(@PrimaryKey val id: String, val sessionId: String, val path: String)

@Entity(
    tableName = "visual_reviews",
    foreignKeys = [
        ForeignKey(
            entity = VisualEvidenceRow::class,
            parentColumns = ["id"],
            childColumns = ["evidenceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VerbatimSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("evidenceId")]
)
data class VisualReviewRow(@PrimaryKey val id: String, val sessionId: String, val evidenceId: String, val path: String, val revision: Long)

@Dao
interface VisualObservationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvidence(row: VisualEvidenceRow): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvidenceBatch(rows: List<VisualEvidenceRow>): List<Long>

    @Insert
    suspend fun insertReview(row: VisualReviewRow)

    @Query("SELECT * FROM visual_evidence WHERE sessionId = :sessionId ORDER BY id")
    fun evidence(sessionId: String): Flow<List<VisualEvidenceRow>>

    @Query("SELECT * FROM visual_reviews WHERE sessionId = :sessionId ORDER BY revision, id")
    fun reviews(sessionId: String): Flow<List<VisualReviewRow>>

    @Query("SELECT * FROM visual_reviews WHERE sessionId = :sessionId AND evidenceId = :evidenceId ORDER BY revision, id")
    suspend fun reviewsForEvidence(sessionId: String, evidenceId: String): List<VisualReviewRow>

    @Query("SELECT * FROM visual_evidence WHERE sessionId = :sessionId AND id = :id")
    suspend fun findEvidence(sessionId: String, id: String): VisualEvidenceRow?

    @Query("SELECT id FROM visual_evidence WHERE sessionId = :sessionId AND id IN (:ids)")
    suspend fun findExistingEvidenceIds(sessionId: String, ids: List<String>): List<String>

    @Query("SELECT COALESCE(MAX(revision), 0) + 1 FROM visual_reviews WHERE evidenceId = :id")
    suspend fun nextRevision(id: String): Long
}
