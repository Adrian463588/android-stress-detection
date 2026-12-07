package com.stressdetector.mobile.visual.inference

import com.stressdetector.mobile.visual.domain.VisualBlockingZone
import com.stressdetector.mobile.visual.domain.VisualPacifyingGesture
import com.stressdetector.mobile.visual.domain.VisualPoint
import kotlin.math.abs
import kotlin.math.hypot

internal data class FaceAnchorSet(
    val nose: VisualPoint,
    val glabella: VisualPoint? = null,
    val leftEye: VisualPoint? = null,
    val rightEye: VisualPoint? = null,
    val leftBrow: VisualPoint? = null,
    val rightBrow: VisualPoint? = null,
    val mouthCenter: VisualPoint? = null,
    val chin: VisualPoint? = null
)

internal data class PoseAnchorSet(
    val nose: BodyPoint? = null,
    val leftShoulder: BodyPoint? = null,
    val rightShoulder: BodyPoint? = null,
    val leftElbow: BodyPoint? = null,
    val rightElbow: BodyPoint? = null,
    val leftWrist: BodyPoint? = null,
    val rightWrist: BodyPoint? = null,
    val leftHip: BodyPoint? = null,
    val rightHip: BodyPoint? = null,
    val leftKnee: BodyPoint? = null,
    val rightKnee: BodyPoint? = null,
    val leftAnkle: BodyPoint? = null,
    val rightAnkle: BodyPoint? = null,
    val headPitchDeg: Double? = null,
    val bodyYawDeg: Double? = null,
    val faceOcclusionRatio: Double = 0.0,
    val width: Int,
    val height: Int
)

internal data class BlockingClassification(val zone: VisualBlockingZone, val score: Double)

internal data class PacifyingClassification(val gesture: VisualPacifyingGesture, val score: Double)

/** Deterministic geometric rules for defensive blocking postures and self-adaptor pacifying cues. */
@Suppress("ComplexCondition", "CyclomaticComplexMethod", "LongMethod", "MagicNumber", "ReturnCount")
internal object ForensicBehaviorClassifier {
    fun classifyBlocking(pose: PoseAnchorSet, face: FaceAnchorSet?): BlockingClassification? {
        val ls = pose.leftShoulder?.takeIf { it.visible } ?: return null
        val rs = pose.rightShoulder?.takeIf { it.visible } ?: return null
        if (pose.width <= 0 || pose.height <= 0) return null
        val shoulderPx = abs(ls.x - rs.x) * pose.width.toDouble()
        if (!shoulderPx.isFinite() || shoulderPx < pose.width * 0.08) return null

        val midShoulderX = (ls.x + rs.x) / 2f
        val midShoulderY = (ls.y + rs.y) / 2f
        val midShoulder = VisualPoint(midShoulderX, midShoulderY)
        val lw = pose.leftWrist?.takeIf { it.visible }
        val rw = pose.rightWrist?.takeIf { it.visible }
        val le = pose.leftElbow?.takeIf { it.visible }
        val re = pose.rightElbow?.takeIf { it.visible }
        val chinAnchor = face?.chin ?: face?.nose?.let { VisualPoint(it.x, it.y + 0.06f) }
        val neckMid = chinAnchor?.let { VisualPoint((it.x + midShoulderX) / 2f, (it.y + midShoulderY) / 2f) }
        val eyeMid = if (face?.leftEye != null && face.rightEye != null) {
            VisualPoint((face.leftEye.x + face.rightEye.x) / 2f, (face.leftEye.y + face.rightEye.y) / 2f)
        } else {
            null
        }
        val candidates = mutableListOf<BlockingClassification>()

        // 1. Hand / Finger Blocking: interlaced hands, mouth cover, or eye shield.
        val mouthCovered = face?.mouthCenter != null && listOfNotNull(lw, rw).any { w ->
            distPx(w.x, w.y, face.mouthCenter.x, face.mouthCenter.y, pose.width, pose.height) <= 0.34 * shoulderPx
        }
        val eyeShielded = eyeMid != null && listOfNotNull(lw, rw).any { w ->
            distPx(w.x, w.y, eyeMid.x, eyeMid.y, pose.width, pose.height) <= 0.32 * shoulderPx
        }
        val handsInterlacedMidline = lw != null && rw != null &&
            distPx(lw.x, lw.y, rw.x, rw.y, pose.width, pose.height) <= 0.32 * shoulderPx &&
            abs((lw.x + rw.x) / 2f - midShoulderX) * pose.width <= 0.45 * shoulderPx &&
            (lw.y + rw.y) / 2f in (face?.nose?.y ?: (midShoulderY - 0.15f))..(midShoulderY + 0.45f)
        if (mouthCovered || eyeShielded || handsInterlacedMidline) {
            candidates += BlockingClassification(VisualBlockingZone.HAND_FINGER, 0.85)
        }

        // 2. Head & Neck Blocking: deep chin tuck, neck cover, or temple shielding.
        val chinTuck = (pose.headPitchDeg ?: 0.0) <= -18.0
        val neckCovered = neckMid != null && listOfNotNull(lw, rw).any { w ->
            distPx(w.x, w.y, neckMid.x, neckMid.y, pose.width, pose.height) <= 0.42 * shoulderPx
        }
        val sideFaceShield = face != null && listOfNotNull(lw, rw).any { w ->
            val eyeRef = face.leftEye ?: face.nose
            abs(w.x - face.nose.x) * pose.width in (0.18 * shoulderPx)..(0.55 * shoulderPx) &&
                abs(w.y - eyeRef.y) * pose.height <= 0.35 * shoulderPx
        }
        if (chinTuck || neckCovered || sideFaceShield) {
            candidates += BlockingClassification(VisualBlockingZone.HEAD_NECK, if (neckCovered || sideFaceShield) 0.82 else 0.72)
        }

        // 3. Upper-Body & Torso Blocking: crossed arms or sharp torso yaw angle away.
        val sameOrientation = rs.x <= ls.x // standard frontal pose: right shoulder has smaller x in normalized image coords
        val leftCrossed = lw != null && if (sameOrientation) lw.x < midShoulderX else lw.x > midShoulderX
        val rightCrossed = rw != null && if (sameOrientation) rw.x > midShoulderX else rw.x < midShoulderX
        val armsCrossed = lw != null && rw != null && leftCrossed && rightCrossed &&
            lw.y >= midShoulderY - 0.04f && rw.y >= midShoulderY - 0.04f
        val elbowWrap = lw != null && rw != null && le != null && re != null &&
            distPx(lw.x, lw.y, re.x, re.y, pose.width, pose.height) <= 0.55 * shoulderPx &&
            distPx(rw.x, rw.y, le.x, le.y, pose.width, pose.height) <= 0.55 * shoulderPx
        val torsoAngledAway = abs(pose.bodyYawDeg ?: 0.0) >= 28.0
        if (armsCrossed || elbowWrap || torsoAngledAway) {
            candidates += BlockingClassification(VisualBlockingZone.UPPER_BODY_TORSO, if (armsCrossed || elbowWrap) 0.88 else 0.70)
        }

        // 4. Lower-Body Blocking (strictly visibility-gated on knees/ankles).
        val lk = pose.leftKnee?.takeIf { it.visible }
        val rk = pose.rightKnee?.takeIf { it.visible }
        val lh = pose.leftHip?.takeIf { it.visible }
        val rh = pose.rightHip?.takeIf { it.visible }
        val la = pose.leftAnkle?.takeIf { it.visible }
        val ra = pose.rightAnkle?.takeIf { it.visible }
        val hipSign = if (lh != null && rh != null) lh.x - rh.x else ls.x - rs.x
        val kneesCrossed = lk != null && rk != null && ((lk.x - rk.x) * hipSign) < 0f
        val anklesCrossed = la != null && ra != null && ((la.x - ra.x) * hipSign) < 0f
        if (kneesCrossed || anklesCrossed) {
            candidates += BlockingClassification(VisualBlockingZone.LOWER_BODY, 0.78)
        }

        // 5. Object-Occlusion Proxy: both forearms elevated in central torso zone while lower-torso/hips occluded.
        val hipsHidden = (pose.leftHip?.visible != true) && (pose.rightHip?.visible != true)
        val centralElevatedHands = lw != null && rw != null &&
            lw.y in (chinAnchor?.y ?: (midShoulder.y - 0.1f))..(midShoulder.y + 0.35f) &&
            rw.y in (chinAnchor?.y ?: (midShoulder.y - 0.1f))..(midShoulder.y + 0.35f) &&
            abs(lw.x - midShoulderX) * pose.width <= 0.65 * shoulderPx &&
            abs(rw.x - midShoulderX) * pose.width <= 0.65 * shoulderPx
        if (centralElevatedHands && (hipsHidden || pose.faceOcclusionRatio >= 0.35)) {
            candidates += BlockingClassification(VisualBlockingZone.OBJECT_OCCLUSION_PROXY, 0.68)
        }

        return candidates.maxByOrNull { it.score }
    }

    fun classifyPacifying(pose: PoseAnchorSet, face: FaceAnchorSet?, wristSpeedNorm: Double): PacifyingClassification? {
        val ls = pose.leftShoulder?.takeIf { it.visible } ?: return null
        val rs = pose.rightShoulder?.takeIf { it.visible } ?: return null
        if (pose.width <= 0 || pose.height <= 0) return null
        val shoulderPx = abs(ls.x - rs.x) * pose.width.toDouble()
        if (!shoulderPx.isFinite() || shoulderPx < pose.width * 0.08) return null
        val activeWrists = listOfNotNull(
            pose.leftWrist?.takeIf { it.visible },
            pose.rightWrist?.takeIf { it.visible }
        )
        if (activeWrists.isEmpty()) return null

        val noseAnchor = face?.nose ?: pose.nose?.takeIf { it.visible }?.let { VisualPoint(it.x, it.y) }
            ?: return null
        val glabellaAnchor = face?.glabella ?: VisualPoint(noseAnchor.x, (noseAnchor.y - 0.045f).coerceAtLeast(0f))
        val chinAnchor = face?.chin ?: VisualPoint(noseAnchor.x, (noseAnchor.y + 0.055f).coerceAtMost(1f))
        val neckAnchor = VisualPoint((chinAnchor.x + (ls.x + rs.x) / 2f) / 2f, (chinAnchor.y + (ls.y + rs.y) / 2f) / 2f)
        val eyeAnchors = listOfNotNull(face?.leftEye, face?.rightEye)
        val motionBoost = if (wristSpeedNorm >= 0.04) 0.08 else 0.0
        val candidates = mutableListOf<PacifyingClassification>()

        activeWrists.forEach { wrist ->
            eyeAnchors.forEach { eye ->
                val d = distPx(wrist.x, wrist.y, eye.x, eye.y, pose.width, pose.height)
                if (d <= 0.28 * shoulderPx && wrist.y <= noseAnchor.y + 0.01f) {
                    val s = (1.0 - d / (0.35 * shoulderPx) + motionBoost).coerceIn(0.55, 0.96)
                    candidates += PacifyingClassification(VisualPacifyingGesture.EYE_RUBBING, s)
                }
            }
            val noseDist = distPx(wrist.x, wrist.y, noseAnchor.x, noseAnchor.y, pose.width, pose.height)
            if (noseDist <= 0.24 * shoulderPx) {
                val s = (1.0 - noseDist / (0.32 * shoulderPx) + motionBoost).coerceIn(0.55, 0.94)
                candidates += PacifyingClassification(VisualPacifyingGesture.NOSE_TOUCHING, s)
            }
            val neckDist = distPx(wrist.x, wrist.y, neckAnchor.x, neckAnchor.y, pose.width, pose.height)
            if (neckDist <= 0.38 * shoulderPx && wrist.y >= chinAnchor.y - 0.02f) {
                val s = (1.0 - neckDist / (0.48 * shoulderPx) + motionBoost).coerceIn(0.55, 0.92)
                candidates += PacifyingClassification(VisualPacifyingGesture.NECK_MANIPULATION, s)
            }
            val browDist = distPx(wrist.x, wrist.y, glabellaAnchor.x, glabellaAnchor.y, pose.width, pose.height)
            if (browDist <= 0.45 * shoulderPx && wrist.y <= glabellaAnchor.y + 0.015f) {
                val s = (1.0 - browDist / (0.55 * shoulderPx) + motionBoost).coerceIn(0.52, 0.90)
                candidates += PacifyingClassification(VisualPacifyingGesture.HEAD_RUBBING, s)
            }
            val faceDist = distPx(wrist.x, wrist.y, noseAnchor.x, noseAnchor.y, pose.width, pose.height)
            if (faceDist <= 0.40 * shoulderPx && wrist.y in glabellaAnchor.y..(chinAnchor.y + 0.02f)) {
                val s = (1.0 - faceDist / (0.52 * shoulderPx)).coerceIn(0.50, 0.86)
                candidates += PacifyingClassification(VisualPacifyingGesture.FACE_TOUCHING, s)
            }
        }
        return candidates.maxByOrNull { it.score }
    }

    fun computeAnchorVelocityPerSec(
        prev: FaceAnchorSet?,
        curr: FaceAnchorSet,
        dtMs: Long,
        interOcularDist: Float
    ): Double? {
        if (prev == null || dtMs <= 0L || !interOcularDist.isFinite() || interOcularDist < 0.02f) return null
        val pairs = listOfNotNull(
            prev.nose to curr.nose,
            pairOrNull(prev.glabella, curr.glabella),
            pairOrNull(prev.leftBrow, curr.leftBrow),
            pairOrNull(prev.rightBrow, curr.rightBrow),
            pairOrNull(prev.mouthCenter, curr.mouthCenter),
            pairOrNull(prev.chin, curr.chin)
        )
        val dtSec = dtMs / 1_000.0
        val maxDisp = pairs.maxOfOrNull { (a, b) ->
            hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()) / interOcularDist.toDouble()
        } ?: return null
        val velocity = maxDisp / dtSec
        return velocity.takeIf { it.isFinite() }
    }

    private fun pairOrNull(a: VisualPoint?, b: VisualPoint?): Pair<VisualPoint, VisualPoint>? =
        if (a != null && b != null) a to b else null

    private fun distPx(ax: Float, ay: Float, bx: Float, by: Float, width: Int, height: Int): Double =
        hypot((ax - bx) * width.toDouble(), (ay - by) * height.toDouble())
}
