package com.gearsense.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.gearsense.app.ui.main.MainRoute

const val ROUTE_MAIN = "main"

@Composable
fun GearSenseNavHost(
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  NavHost(
    navController = navController,
    startDestination = ROUTE_MAIN,
    modifier = modifier,
  ) {
    composable(route = ROUTE_MAIN) {
      MainRoute()
    }
  }
}
