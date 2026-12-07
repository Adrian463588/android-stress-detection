package com.stressdetector.mobile.visual.inference

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File

internal class OpenFace3OnnxAnalyzer private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession
) : AutoCloseable {

    constructor(context: Context) : this(
        env = OrtEnvironment.getEnvironment(),
        bytes = VisualModelManifest.loadVerifiedBytes(context, MODEL_ID)
    )

    internal constructor(modelsDir: File, manifestFile: File) : this(
        env = OrtEnvironment.getEnvironment(),
        bytes = VisualModelManifest.loadVerifiedFileBytes(
            modelsDir,
            VisualModelManifest.loadManifest(manifestFile),
            MODEL_ID
        )
    )

    private constructor(env: OrtEnvironment, bytes: ByteArray) : this(
        env = env,
        session = OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(2)
            env.createSession(bytes, opts)
        }
    )

    override fun close() {
        runCatching { session.close() }
    }

    companion object {
        const val MODEL_ID = "openface3_multitask"
        const val PYFEAT_MODEL_ID = "pyfeat_student_au"
    }
}
