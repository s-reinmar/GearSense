package com.gearsense.app.ui.main

import androidx.annotation.StringRes
import com.example.R

data class MainUiState(
  @StringRes val statusMessageRes: Int = R.string.status_ready,
)
