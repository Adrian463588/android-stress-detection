package com.stressdetector.mobile.link

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.stressdetector.mobile.offload.AnalysisRevisionV1
import java.security.SecureRandom

data class PairedDesktopRecord(
    val peerId: String,
    val baseUrl: String,
    val displayName: String,
    val hostCertSha256: String,
    val peerToken: String,
    val pairedAtMs: Long,
    val revoked: Boolean = false
)

data class TransferConsentRecord(
    val consentId: String,
    val sessionId: String,
    val peerId: String,
    val purpose: String,
    val grantedAtMs: Long
)

interface DesktopLinkStorageBackend {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

class InMemoryLinkStorageBackend : DesktopLinkStorageBackend {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) {
        map[key] = value
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}

class EncryptedPrefsLinkBackend(context: Context) : DesktopLinkStorageBackend {
    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "sd_desktop_link_store_v1",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

class DesktopLinkStore(
    private val backend: DesktopLinkStorageBackend
) {
    private val gson = Gson()

    fun loadPairedDesktop(): PairedDesktopRecord? {
        val raw = backend.getString(KEY_PAIRED_DESKTOP) ?: return null
        return gson.fromJson(raw, PairedDesktopRecord::class.java)
    }

    fun savePairedDesktop(record: PairedDesktopRecord) {
        backend.putString(KEY_PAIRED_DESKTOP, gson.toJson(record))
    }

    fun markRevoked() {
        val existing = loadPairedDesktop() ?: return
        savePairedDesktop(existing.copy(revoked = true))
    }

    fun clearPairing() {
        backend.remove(KEY_PAIRED_DESKTOP)
    }

    fun recordTransferConsent(record: TransferConsentRecord) {
        val list = listTransferConsents().toMutableList()
        list.removeAll { it.sessionId == record.sessionId && it.peerId == record.peerId }
        list.add(record)
        backend.putString(KEY_CONSENTS, gson.toJson(list))
    }

    fun findConsent(sessionId: String, peerId: String): TransferConsentRecord? =
        listTransferConsents().firstOrNull { it.sessionId == sessionId && it.peerId == peerId }

    fun listTransferConsents(): List<TransferConsentRecord> {
        val raw = backend.getString(KEY_CONSENTS) ?: return emptyList()
        val type = object : TypeToken<List<TransferConsentRecord>>() {}.type
        return gson.fromJson(raw, type) ?: emptyList()
    }

    fun saveDesktopRevision(revision: AnalysisRevisionV1) {
        val list = listRevisions(revision.sessionId).toMutableList()
        list.removeAll { it.revisionId == revision.revisionId }
        list.add(revision)
        backend.putString("$KEY_REV_PREFIX${revision.sessionId}", gson.toJson(list))
    }

    fun listRevisions(sessionId: String): List<AnalysisRevisionV1> {
        val raw = backend.getString("$KEY_REV_PREFIX$sessionId") ?: return emptyList()
        val type = object : TypeToken<List<AnalysisRevisionV1>>() {}.type
        return gson.fromJson(raw, type) ?: emptyList()
    }

    fun deleteRevisions(sessionId: String) {
        backend.remove("$KEY_REV_PREFIX$sessionId")
    }

    fun getOrCreateDeviceIdentitySha256(): String {
        val existing = backend.getString(KEY_DEVICE_IDENTITY_SHA256)
        if (existing != null && existing.length == 64) {
            return existing
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val generated = bytes.joinToString("") { "%02x".format(it) }
        backend.putString(KEY_DEVICE_IDENTITY_SHA256, generated)
        return generated
    }

    companion object {
        private const val KEY_PAIRED_DESKTOP = "paired_desktop_v1"
        private const val KEY_CONSENTS = "transfer_consents_v1"
        private const val KEY_REV_PREFIX = "desktop_revisions_"
        private const val KEY_DEVICE_IDENTITY_SHA256 = "device_identity_sha256_v1"
    }
}
