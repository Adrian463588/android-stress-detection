package com.stressdetector.mobile.ui

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    object Home : Screen("home", "Beranda", Icons.Outlined.Home)
    object History : Screen("history", "Riwayat", Icons.Outlined.History)
    object HistoryDetail : Screen("history/{sessionId}", "Laporan sesi", Icons.Outlined.History) {
        fun createRoute(sessionId: String): String = "history/${Uri.encode(sessionId)}"
    }
    object Verbatim : Screen("verbatim", "Verbatim+", Icons.Outlined.Mic)
    object Chat : Screen("chat", "AI+", Icons.Outlined.Chat)
    object AssessmentCatalog : Screen("assessments", "Asesmen", Icons.Outlined.Description)
    object AssessmentDetail : Screen("assessments/{instrumentId}", "Detail asesmen", Icons.Outlined.Description) {
        fun createRoute(instrumentId: String): String = "assessments/${Uri.encode(instrumentId)}"
    }
    object AssessmentResult : Screen("assessments/{instrumentId}/result/{resultId}", "Hasil asesmen", Icons.Outlined.Description) {
        fun createRoute(instrumentId: String, resultId: String): String =
            "assessments/${Uri.encode(instrumentId)}/result/${Uri.encode(resultId)}"
    }
    object Profile : Screen("profile", "Profil", Icons.Outlined.Person)
    object CounselorPersona : Screen("counselor-persona", "Gaya AI+", Icons.Outlined.Person)
    object DocumentLibrary : Screen("documents", "Pustaka", Icons.Outlined.Description)
    object DocumentDetail : Screen("documents/{documentId}", "Detail pustaka", Icons.Outlined.Description) {
        fun createRoute(documentId: String): String = "documents/${Uri.encode(documentId)}"
    }
}

val APP_DESTINATIONS = listOf(
    Screen.Home,
    Screen.History,
    Screen.Verbatim,
    Screen.Chat,
    Screen.Profile
)

/** Keeps the primary shell selection stable while a nested screen is open. */
fun parentDestinationFor(route: String?): Screen? = when {
    route == null -> null
    route == Screen.History.route || route.startsWith("history/") -> Screen.History
    route == Screen.Verbatim.route -> Screen.Verbatim
    route == Screen.Chat.route || route == Screen.AssessmentCatalog.route || route.startsWith("assessments/") -> Screen.Chat
    route == Screen.Profile.route || route == Screen.CounselorPersona.route -> Screen.Profile
    route == Screen.DocumentLibrary.route || route.startsWith("documents/") -> Screen.Chat
    else -> Screen.Home
}
