package com.stressdetector.mobile.visual.data

import androidx.room.withTransaction
import com.google.gson.Gson
import com.stressdetector.mobile.data.db.StressDatabase
import com.stressdetector.mobile.security.EncryptedStorageService
import com.stressdetector.mobile.visual.domain.VisualDecision
import com.stressdetector.mobile.visual.domain.VisualEventKind
import com.stressdetector.mobile.visual.domain.VisualEvidence
import com.stressdetector.mobile.visual.domain.VisualRecord
import com.stressdetector.mobile.visual.domain.VisualReview
import com.stressdetector.mobile.visual.domain.VisualReviewRevision
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal data class VisualEvidenceWrite(
    val sessionId: String,
    val id: String,
    val evidence: VisualEvidence
)

class VisualObservationRepository(
    private val database: StressDatabase,
    private val storage: EncryptedStorageService,
    private val userId: String
) {
    private val dao = database.visualObservationDao()
    private val gson = Gson()

    internal suspend fun save(sessionId: String, id: String, evidence: VisualEvidence) {
        saveBatch(listOf(VisualEvidenceWrite(sessionId, id, evidence)))
    }

    internal suspend fun saveBatch(writes: List<VisualEvidenceWrite>) {
        if (writes.isEmpty()) return
        withContext(Dispatchers.IO + NonCancellable) {
            writes.groupBy { it.sessionId }.forEach { (sessionId, sessionWrites) ->
                sessionWrites.chunked(MAX_BATCH_SIZE).forEach { chunk ->
                    val chunkIds = chunk.map { it.id }
                    database.withTransaction {
                        val existing = dao.findExistingEvidenceIds(sessionId, chunkIds).toSet()
                        val pending = chunk.filter { it.id !in existing }.distinctBy { it.id }
                        if (pending.isEmpty()) return@withTransaction
                        val writtenPaths = mutableListOf<String>()
                        try {
                            val rows = pending.map { item ->
                                val itemPath = path(item.sessionId, item.id)
                                storage.writeEncryptedFile(userId, itemPath, gson.toJson(item.evidence).byteInputStream())
                                writtenPaths += itemPath
                                VisualEvidenceRow(item.id, item.sessionId, itemPath)
                            }
                            dao.insertEvidenceBatch(rows)
                        } catch (error: Exception) {
                            writtenPaths.forEach { writtenPath ->
                                runCatching { storage.deleteEncryptedFile(userId, writtenPath) }
                                    .onFailure(error::addSuppressed)
                            }
                            throw error
                        }
                    }
                }
            }
        }
    }

    fun observe(sessionId: String) = combine(dao.evidence(sessionId), dao.reviews(sessionId)) { evidence, reviews ->
        val byEvidence = reviews.groupBy { it.evidenceId }.mapValues { (_, rows) ->
            rows.sortedBy { it.revision }.map { row ->
                val rev = read(row.path, VisualReview::class.java)
                row to rev
            }
        }
        evidence.map { row ->
            val historyPairs = byEvidence[row.id].orEmpty()
            val latest = historyPairs.lastOrNull()?.second
            val history = historyPairs.map { (revRow, rev) ->
                VisualReviewRevision(
                    revision = revRow.revision,
                    decision = rev.decision,
                    note = rev.note,
                    updatedAtUtcMs = rev.updatedAtUtcMs
                )
            }
            VisualRecord(
                id = row.id,
                evidence = read(row.path, VisualEvidence::class.java),
                review = latest,
                reviewHistory = history
            )
        }.sortedBy { it.evidence.elapsedMs }
    }.flowOn(Dispatchers.IO)

    suspend fun review(sessionId: String, evidenceId: String, decision: VisualDecision, note: String) {
        require(note.length <= 2_000)
        val id = UUID.randomUUID().toString()
        val path = path(sessionId, id)
        withContext(Dispatchers.IO + NonCancellable) {
            database.withTransaction {
                val evidence = requireNotNull(dao.findEvidence(sessionId, evidenceId))
                require(read(evidence.path, VisualEvidence::class.java).kind == VisualEventKind.CANDIDATE_CLOSED)
                val revision = dao.nextRevision(evidenceId)
                publish(path, VisualReview(decision, note.trim(), System.currentTimeMillis())) {
                    dao.insertReview(VisualReviewRow(id, sessionId, evidenceId, path, revision))
                }
            }
        }
    }

    suspend fun undoLastReview(sessionId: String, evidenceId: String): Boolean {
        return withContext(Dispatchers.IO + NonCancellable) {
            database.withTransaction {
                val rows = dao.reviewsForEvidence(sessionId, evidenceId)
                if (rows.isEmpty()) return@withTransaction false
                val target = if (rows.size >= 2) {
                    read(rows[rows.size - 2].path, VisualReview::class.java)
                } else {
                    VisualReview(VisualDecision.PENDING, "", System.currentTimeMillis())
                }
                val id = UUID.randomUUID().toString()
                val path = path(sessionId, id)
                val revision = dao.nextRevision(evidenceId)
                publish(path, VisualReview(target.decision, target.note, System.currentTimeMillis())) {
                    dao.insertReview(VisualReviewRow(id, sessionId, evidenceId, path, revision))
                }
                true
            }
        }
    }

    private fun path(sessionId: String, id: String): String {
        require(sessionId.matches(safeId) && id.matches(safeId))
        return "verbatim/$sessionId/visual/$id.json.enc"
    }

    private suspend fun publish(path: String, value: Any, insert: suspend () -> Unit) {
        storage.writeEncryptedFile(userId, path, gson.toJson(value).byteInputStream())
        try {
            insert()
        } catch (error: Exception) {
            runCatching { storage.deleteEncryptedFile(userId, path) }.onFailure(error::addSuppressed)
            throw error
        }
    }

    private fun <T> read(path: String, type: Class<T>): T =
        storage.readEncryptedFile(userId, path).bufferedReader().use { gson.fromJson(it, type) }

    private companion object {
        const val MAX_BATCH_SIZE = 32
        val safeId = Regex("[A-Za-z0-9_-]{1,128}")
    }
}
