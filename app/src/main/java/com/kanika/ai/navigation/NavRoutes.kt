package com.kanika.ai.navigation

sealed class NavRoute(val route: String, val label: String) {
    data object Home : NavRoute("home", "AI Chat")
    data object Market : NavRoute("market", "Markets")
    data object Scanner : NavRoute("scanner", "Scanner")
    data object Trading : NavRoute("trading", "Paper & Risk")
    data object Backtest : NavRoute("backtest", "Backtest")
    data object Settings : NavRoute("settings", "Settings")
    data object Financial : NavRoute("financial", "Financial Guard")
}
