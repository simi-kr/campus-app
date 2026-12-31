package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.ActivityType
import com.example.data.MinutesValidationError

fun ActivityType.icon(): ImageVector = when (this) {
    ActivityType.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
    ActivityType.CYCLING -> Icons.AutoMirrored.Filled.DirectionsBike
    ActivityType.BADMINTON -> Icons.Filled.SportsTennis
    ActivityType.GYM -> Icons.Filled.FitnessCenter
    ActivityType.OTHER -> Icons.Filled.MoreHoriz
}

@Composable
fun MinutesValidationError.toActivityErrorMessage(): String = when (this) {
    MinutesValidationError.REQUIRED -> stringResource(R.string.error_minutes_required)
    MinutesValidationError.NOT_WHOLE -> stringResource(R.string.error_minutes_whole)
    MinutesValidationError.OUT_OF_RANGE -> stringResource(R.string.error_minutes_range)
}
