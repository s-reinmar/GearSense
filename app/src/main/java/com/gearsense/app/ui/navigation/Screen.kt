package com.gearsense.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_SETTINGS = "settings"

enum class Screen(
  val route: String,
  @StringRes val titleRes: Int,
  val icon: ImageVector,
  @StringRes val descriptionRes: Int,
) {
  SYSTEM(
    route = "system",
    titleRes = R.string.section_system_title,
    icon = Icons.Rounded.PhoneAndroid,
    descriptionRes = R.string.section_system_desc,
  ),
  PROCESSOR(
    route = "processor",
    titleRes = R.string.section_processor_title,
    icon = Icons.Rounded.Memory,
    descriptionRes = R.string.section_processor_desc,
  ),
  DISPLAY(
    route = "display",
    titleRes = R.string.section_display_title,
    icon = Icons.Rounded.AspectRatio,
    descriptionRes = R.string.section_display_desc,
  ),
  NETWORK(
    route = "network",
    titleRes = R.string.section_network_title,
    icon = Icons.Rounded.Wifi,
    descriptionRes = R.string.section_network_desc,
  ),
  BATTERY(
    route = "battery",
    titleRes = R.string.section_battery_title,
    icon = Icons.Rounded.BatteryChargingFull,
    descriptionRes = R.string.section_battery_desc,
  ),
  ANDROID(
    route = "android",
    titleRes = R.string.section_android_title,
    icon = Icons.Rounded.Android,
    descriptionRes = R.string.section_android_desc,
  ),
  DEVICES(
    route = "devices",
    titleRes = R.string.section_devices_title,
    icon = Icons.Rounded.DevicesOther,
    descriptionRes = R.string.section_devices_desc,
  ),
  THERMAL(
    route = "thermal",
    titleRes = R.string.section_thermal_title,
    icon = Icons.Rounded.Thermostat,
    descriptionRes = R.string.section_thermal_desc,
  ),
  SENSORS(
    route = "sensors",
    titleRes = R.string.section_sensors_title,
    icon = Icons.Rounded.Sensors,
    descriptionRes = R.string.section_sensors_desc,
  ),
  APPS(
    route = "apps",
    titleRes = R.string.section_apps_title,
    icon = Icons.Rounded.Apps,
    descriptionRes = R.string.section_apps_desc,
  ),
  CODECS(
    route = "codecs",
    titleRes = R.string.section_codecs_title,
    icon = Icons.Rounded.Movie,
    descriptionRes = R.string.section_codecs_desc,
  ),
  DIRECTORIES(
    route = "directories",
    titleRes = R.string.section_directories_title,
    icon = Icons.Rounded.Folder,
    descriptionRes = R.string.section_directories_desc,
  ),
  SYSTEM_FILES(
    route = "system_files",
    titleRes = R.string.section_system_files_title,
    icon = Icons.Rounded.Description,
    descriptionRes = R.string.section_system_files_desc,
  ),
  HARDWARE_TESTS(
    route = "hardware_tests",
    titleRes = R.string.section_hardware_tests_title,
    icon = Icons.Rounded.Science,
    descriptionRes = R.string.section_hardware_tests_desc,
  ),
  STRESS_TEST(
    route = "stress_test",
    titleRes = R.string.section_stress_test_title,
    icon = Icons.Rounded.Speed,
    descriptionRes = R.string.section_stress_test_desc,
  ),
  ABOUT(
    route = "about",
    titleRes = R.string.section_about_title,
    icon = Icons.Rounded.Info,
    descriptionRes = R.string.section_about_desc,
  );

  companion object {
    fun fromRoute(route: String?): Screen? = entries.firstOrNull { it.route == route }
  }
}
