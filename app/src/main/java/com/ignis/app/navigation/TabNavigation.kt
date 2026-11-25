package com.ignis.app.navigation

import androidx.navigation.NavController

/** Tab switching: keep one copy of each tab, restore its state, and return to the home tab on back. */
fun NavController.navigateToTab(route: Any, homeRoute: Any) {
    navigate(route) {
        popUpTo(homeRoute) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}