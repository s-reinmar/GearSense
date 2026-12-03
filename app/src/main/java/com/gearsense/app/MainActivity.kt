package com.gearsense.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gearsense.app.ui.navigation.GearSenseNavHost
import com.gearsense.app.ui.theme.GearSenseTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      GearSenseTheme {
        GearSenseNavHost()
      }
    }
  }
}
