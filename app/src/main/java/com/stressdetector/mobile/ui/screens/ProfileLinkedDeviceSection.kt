package com.stressdetector.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stressdetector.mobile.link.DesktopLinkClient
import com.stressdetector.mobile.link.DesktopLinkStore
import com.stressdetector.mobile.link.EncryptedPrefsLinkBackend
import com.stressdetector.mobile.link.PairedDesktopRecord
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LINK_MIN_TOUCH_DP = 48

@Composable
@Suppress("FunctionNaming", "LongMethod")
internal fun ProfileLinkedDeviceSection() {
    val context = LocalContext.current
    val store = remember(context) { DesktopLinkStore(EncryptedPrefsLinkBackend(context)) }
    val client = remember(store) { DesktopLinkClient(store) }
    val scope = rememberCoroutineScope()

    var pairedRecord by remember { mutableStateOf<PairedDesktopRecord?>(store.loadPairedDesktop()) }
    var qrPayloadInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var baseUrlOverride by remember { mutableStateOf("") }
    var transferConsentChecked by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val current = pairedRecord
        val statusHeadline = when {
            current == null -> "Status tautan: Belum tertaut"
            current.revoked -> "Status tautan: Tidak lagi tertaut (dicabut dari desktop)"
            else -> "Status tautan: Tertaut ke ${current.displayName} (${current.baseUrl})"
        }
        Text(
            text = statusHeadline,
            style = MaterialTheme.typography.titleSmall,
            color = if (current?.revoked == true) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )

        OutlinedTextField(
            value = qrPayloadInput,
            onValueChange = { qrPayloadInput = it },
            label = { Text("Payload QR / ADB JSON dari Desktop") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4
        )
        OutlinedTextField(
            value = baseUrlOverride,
            onValueChange = { baseUrlOverride = it },
            label = { Text("URL HTTPS Desktop (opsional untuk ADB)") },
            placeholder = { Text("Otomatis dari QR (atau https://127.0.0.1:48731)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = pinInput,
            onValueChange = { pinInput = it },
            label = { Text("PIN 6 digit") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = transferConsentChecked,
                onCheckedChange = { transferConsentChecked = it }
            )
            Text(
                text = "Saya menyetujui pengiriman terenkripsi ke desktop klinis.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Button(
            onClick = {
                scope.launch {
                    busy = true
                    statusText = null
                    try {
                        val parsed = client.parseQrPayload(qrPayloadInput)
                        val endpointHost = if (baseUrlOverride.isNotBlank()) {
                            baseUrlOverride.trim()
                        } else {
                            "https://${parsed.endpoint}"
                        }
                        val localFp = store.getOrCreateDeviceIdentitySha256()
                        val record = withContext(Dispatchers.IO) {
                            client.pairWithDesktop(
                                baseUrl = endpointHost,
                                hostCertSha256 = parsed.hostCertSha256,
                                pairingId = parsed.pairingId,
                                pinCode = pinInput.trim(),
                                peerId = "android-companion-${UUID.randomUUID().toString().take(8)}",
                                displayName = "StressDetector Android",
                                peerCertFingerprintSha256 = localFp
                            )
                        }
                        pairedRecord = record
                        statusText = "Berhasil tertaut ke ${record.baseUrl}"
                    } catch (err: Exception) {
                        statusText = "Gagal menautkan: ${err.message}"
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && qrPayloadInput.isNotBlank() && pinInput.isNotBlank() && transferConsentChecked,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LINK_MIN_TOUCH_DP.dp)
        ) {
            Text(if (busy) "Menghubungkan TLS 1.3…" else "Tautkan Perangkat Desktop")
        }

        if (current != null) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val hello = withContext(Dispatchers.IO) { client.checkHello(current) }
                            statusText = "Tersambung: $hello"
                        } catch (err: Exception) {
                            pairedRecord = store.loadPairedDesktop()
                            statusText = err.message ?: "Gagal memeriksa koneksi"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LINK_MIN_TOUCH_DP.dp)
            ) {
                Text("Periksa Koneksi Desktop")
            }

            OutlinedButton(
                onClick = {
                    store.clearPairing()
                    pairedRecord = null
                    statusText = "Tautan perangkat lokal dihapus."
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LINK_MIN_TOUCH_DP.dp)
            ) {
                Text("Putuskan Tautan Perangkat")
            }
        }

        statusText?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}
