package com.stressdetector.mobile.behavioral

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class BehavioralArchitectureGuardTest {
    private fun findRepoRoot(): File {
        var cur: File? = File(".").absoluteFile
        while (cur != null) {
            if (File(cur, "app/src/main/java").isDirectory && File(cur, "inference/src/main/java").isDirectory) {
                return cur
            }
            cur = cur.parentFile
        }
        error("Unable to locate android repo root")
    }

    @Test
    fun homeOnnxStressEngineNeverImportsBehavioralOrVisual() {
        val root = findRepoRoot()
        val inferenceFiles = File(root, "inference/src/main/java").walkTopDown().filter { it.extension == "kt" }
        for (file in inferenceFiles) {
            val content = file.readText(Charsets.UTF_8)
            assertTrue(
                "Forbidden behavioral import in ${file.name}",
                !content.contains("mobile.behavioral") && !content.contains("mobile.visual")
            )
            assertTrue(
                "Forbidden face_camera coupling in ${file.name}",
                !content.contains("face_camera")
            )
        }
    }

    @Test
    fun behavioralDomainNeverImportsRoomOrOnnxOrMediaPipeConcretes() {
        val root = findRepoRoot()
        val behavioralDir = File(root, "app/src/main/java/com/stressdetector/mobile/behavioral")
        for (file in behavioralDir.walkTopDown().filter { it.extension == "kt" }) {
            val content = file.readText(Charsets.UTF_8)
            assertTrue(
                "Forbidden Room import in ${file.name}",
                !content.contains("androidx.room")
            )
            assertTrue(
                "Forbidden ONNX import in ${file.name}",
                !content.contains("ai.onnxruntime")
            )
            assertTrue(
                "Forbidden MediaPipe concrete import in ${file.name}",
                !content.contains("com.google.mediapipe")
            )
            if (file.name != "BehavioralClaimGuard.kt") {
                val hits = BehavioralClaimGuard.scanForbiddenClaims(content)
                assertTrue("Forbidden claim-guard terms in ${file.name}: $hits", hits.isEmpty())
            }
        }
    }
}
