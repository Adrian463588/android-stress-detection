package com.stressdetector.mobile.lifecycle

import com.google.gson.JsonParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpbaCompatVectorTest {
    private fun loadCompatVectors(): File {
        val candidates = listOf(
            File("../shared/sd-proto-vectors/spba_compat_v2.json"),
            File("../../shared/sd-proto-vectors/spba_compat_v2.json"),
            File("shared/sd-proto-vectors/spba_compat_v2.json")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun `G1 shared spba_compat_v2 vectors match Kotlin PortableArchiveFormat and PortableBackupCipher`() {
        val root = JsonParser.parseString(loadCompatVectors().readText()).asJsonObject
        val cipherVec = root.getAsJsonObject("cipher")
        val archiveVec = root.getAsJsonObject("archive")

        // Verify PortableArchiveFormat v2 constants and table order match canonical desktop/shared vector.
        assertEquals(archiveVec.get("manifestName").asString, PortableArchiveFormat.MANIFEST)
        assertEquals(archiveVec.get("formatVersionV2").asInt, PortableArchiveFormat.FORMAT_VERSION)
        assertEquals(
            archiveVec.get("legacyDatabaseVersion").asInt,
            PortableArchiveFormat.LEGACY_DATABASE_VERSION
        )
        val expectedTables = archiveVec.getAsJsonArray("v2Tables").map { it.asString }
        assertEquals(expectedTables, PortableArchiveFormat.TABLES)

        // Verify NDJSON row decoding parity with canonical line from shared fixture.
        val columns = List(5) { idx ->
            ArchiveColumn(
                name = "col$idx",
                type = "TEXT",
                notNull = false,
                defaultValue = null,
                primaryKey = 0
            )
        }
        val rowLine = archiveVec.get("ndjsonRowLine").asString
        val expected = archiveVec.getAsJsonObject("expectedCells")
        val decoded = PortableArchiveFormat.decodeRow(rowLine, columns)
        assertNull(decoded[0])
        assertEquals(expected.get("col1Int").asLong, decoded[1])
        assertEquals(expected.get("col2Real").asDouble, decoded[2] as Double, 1e-12)
        assertEquals(expected.get("col3Text").asString, decoded[3])
        assertArrayEquals(
            Base64.getDecoder().decode(expected.get("col4BlobBase64").asString),
            decoded[4] as ByteArray
        )

        // Verify SPBA cipher header layout (magic, version, iterations) and hostile tamper rejection.
        val payload = rowLine.toByteArray(Charsets.UTF_8)
        val passphrase = "ClinicalSafePassphrase2026!".toCharArray()
        val sealed = ByteArrayOutputStream()
        PortableBackupCipher.encrypt(ByteArrayInputStream(payload), sealed, passphrase)
        val sealedBytes = sealed.toByteArray()
        assertTrue(sealedBytes.size > cipherVec.get("headerBytes").asInt)
        assertEquals(cipherVec.get("magicAscii").asString, String(sealedBytes, 0, 4, Charsets.US_ASCII))
        assertEquals(cipherVec.get("version").asInt, sealedBytes[4].toInt())

        // Decrypt succeeds cleanly, while flipping the ciphertext tail fails closed.
        val restored = ByteArrayOutputStream()
        PortableBackupCipher.decrypt(
            ByteArrayInputStream(sealedBytes),
            restored,
            "ClinicalSafePassphrase2026!".toCharArray()
        )
        assertArrayEquals(payload, restored.toByteArray())

        val tampered = sealedBytes.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0xFF).toByte()
        var failedOnTamper = false
        try {
            PortableBackupCipher.decrypt(
                ByteArrayInputStream(tampered),
                ByteArrayOutputStream(),
                "ClinicalSafePassphrase2026!".toCharArray()
            )
        } catch (_: Exception) {
            failedOnTamper = true
        }
        assertTrue("tampered SPBA payload must fail closed", failedOnTamper)
    }
}
