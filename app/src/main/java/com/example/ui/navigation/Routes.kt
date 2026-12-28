package com.example.ui.navigation

object Routes {
    const val HOME = "home"
    const val CAMERA = "camera"
    const val CONFIRM = "confirm/{encounterId}"
    const val REPORT = "report/{encounterId}"
    const val VISITS = "visits"
    const val CLAIMS = "claims"
    const val HMOS = "hmos"
    const val TARIFFS = "tariffs"
    const val SEARCH = "search"
    const val SETTINGS = "settings"

    fun confirm(encounterId: Long) = "confirm/$encounterId"
    fun report(encounterId: Long) = "report/$encounterId"
}
