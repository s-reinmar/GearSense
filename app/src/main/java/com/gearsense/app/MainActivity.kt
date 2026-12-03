package com.gearsense.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.gearsense.app.data.DeviceReportGenerator
import com.gearsense.app.ui.navigation.ROUTE_DASHBOARD
import com.gearsense.app.ui.navigation.Screen
import com.gearsense.app.ui.screens.AboutScreen
import com.gearsense.app.ui.screens.AndroidScreen
import com.gearsense.app.ui.screens.AppsScreen
import com.gearsense.app.ui.screens.BatteryScreen
import com.gearsense.app.ui.screens.CodecsScreen
import com.gearsense.app.ui.screens.CpuScreen
import com.gearsense.app.ui.screens.DashboardScreen
import com.gearsense.app.ui.screens.DevicesScreen
import com.gearsense.app.ui.screens.DisplayScreen
import com.gearsense.app.ui.screens.HardwareTestScreen
import com.gearsense.app.ui.screens.NetworkScreen
import com.gearsense.app.ui.screens.SensorsScreen
import com.gearsense.app.ui.screens.StorageScreen
import com.gearsense.app.ui.screens.SystemPropsScreen
import com.gearsense.app.ui.screens.SystemScreen
import com.gearsense.app.ui.screens.ThermalScreen
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      GearSenseTheme {
        GearSenseApp()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GearSenseApp() {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route
  val currentScreen = Screen.fromRoute(currentRoute)

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val reportGenerator = remember(context) { DeviceReportGenerator(context.applicationContext) }
  var isExportingReport by remember { mutableStateOf(false) }

  val handleValueCopied: (String) -> Unit = { copiedValue ->
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(
        message = context.getString(R.string.copied_to_clipboard, copiedValue),
      )
    }
  }

  val handleExportReport: () -> Unit = {
    if (!isExportingReport) {
      isExportingReport = true
      scope.launch {
        try {
          val markdownReport = reportGenerator.generateMarkdownReport()
          val subject = context.getString(R.string.export_report_subject, Build.MODEL)
          val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, markdownReport)
          }
          val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.export_report_chooser),
          )
          runCatching { context.startActivity(chooser) }
        } finally {
          isExportingReport = false
        }
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = currentScreen?.let { stringResource(it.titleRes) }
              ?: stringResource(R.string.app_name),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          if (currentScreen != null) {
            IconButton(
              onClick = { navController.navigateUp() },
              modifier = Modifier.testTag("top_bar_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_navigate_back),
              )
            }
          }
        },
        actions = {
          if (currentScreen == null) {
            TextButton(
              onClick = handleExportReport,
              enabled = !isExportingReport,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("export_report_button"),
            ) {
              if (isExportingReport) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text(text = stringResource(R.string.action_export_report))
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
          titleContentColor = MaterialTheme.colorScheme.onBackground,
          navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
      )
    },
  ) { innerPadding ->
    NavHost(
      navController = navController,
      startDestination = ROUTE_DASHBOARD,
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      composable(route = ROUTE_DASHBOARD) {
        DashboardScreen(
          onCategoryClick = { screen ->
            navController.navigate(screen.route) {
              launchSingleTop = true
            }
          },
        )
      }

      Screen.entries.forEach { screen ->
        composable(route = screen.route) {
          when (screen) {
            Screen.SYSTEM -> SystemScreen(onValueCopied = handleValueCopied)
            Screen.PROCESSOR -> CpuScreen(onValueCopied = handleValueCopied)
            Screen.DISPLAY -> DisplayScreen(onValueCopied = handleValueCopied)
            Screen.NETWORK -> NetworkScreen(onValueCopied = handleValueCopied)
            Screen.BATTERY -> BatteryScreen(onValueCopied = handleValueCopied)
            Screen.ANDROID -> AndroidScreen(onValueCopied = handleValueCopied)
            Screen.DEVICES -> DevicesScreen(onValueCopied = handleValueCopied)
            Screen.THERMAL -> ThermalScreen(onValueCopied = handleValueCopied)
            Screen.SENSORS -> SensorsScreen(onValueCopied = handleValueCopied)
            Screen.APPS -> AppsScreen(onValueCopied = handleValueCopied)
            Screen.CODECS -> CodecsScreen(onValueCopied = handleValueCopied)
            Screen.DIRECTORIES -> StorageScreen(onValueCopied = handleValueCopied)
            Screen.SYSTEM_FILES -> SystemPropsScreen(onValueCopied = handleValueCopied)
            Screen.HARDWARE_TESTS -> HardwareTestScreen()
            Screen.ABOUT -> AboutScreen(onValueCopied = handleValueCopied)
          }
        }
      }
    }
  }
}
