package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DayKey
import com.example.data.DaySummary

@Composable
fun WeeklyBarChart(
    days: List<DaySummary>,
    selectedDayKey: DayKey,
    dailyGoalMinutes: Int,
    onSelectDay: (DayKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxMinutes = maxOf(
        dailyGoalMinutes,
        days.maxOfOrNull { it.activeMinutes } ?: 0,
        1,
    )
    val chartBarMaxHeight = 136.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_bar_chart"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = stringResource(R.string.week_chart_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.week_chart_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
            ) {
                val minBarWidth = 48.dp
                val needsScroll = maxWidth < minBarWidth * days.size.coerceAtLeast(1)
                val rowModifier = if (needsScroll) {
                    Modifier.horizontalScroll(rememberScrollState())
                } else {
                    Modifier.fillMaxWidth()
                }
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEach { daySummary ->
                        val isSelected = daySummary.date == selectedDayKey
                        val barFraction = if (daySummary.activeMinutes <= 0) {
                            0f
                        } else {
                            (daySummary.activeMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                        }
                        val barHeight = chartBarMaxHeight * barFraction
                        val weekdayLabel = daySummary.date.formatWeekdayShort()
                        val dateNumber = daySummary.date.day.toString()
                        val cd = stringResource(
                            R.string.week_day_cd,
                            daySummary.date.formatLongDate(),
                            daySummary.activeMinutes,
                            stringResource(
                                if (isSelected) R.string.selected_label else R.string.not_selected_label,
                            ),
                        )

                        val itemWidthModifier = if (needsScroll) {
                            Modifier.width(minBarWidth)
                        } else {
                            Modifier.weight(1f).widthIn(min = minBarWidth)
                        }

                        Surface(
                            modifier = itemWidthModifier
                                .semantics(mergeDescendants = true) {
                                    contentDescription = cd
                                    selected = isSelected
                                }
                                .clickable(role = Role.Button) { onSelectDay(daySummary.date) }
                                .testTag("week_day_bar_${daySummary.date.toIsoString()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                text = daySummary.activeMinutes.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected || daySummary.activeMinutes > 0) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    },
                                ),
                                color = if (daySummary.activeMinutes > 0 || isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(
                                modifier = Modifier
                                    .height(chartBarMaxHeight)
                                    .width(24.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                // Flat background track
                                Box(
                                    modifier = Modifier
                                        .height(chartBarMaxHeight)
                                        .width(20.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.outlineVariant),
                                )
                                // Filled bar or crisp zero baseline
                                if (daySummary.activeMinutes > 0) {
                                    Box(
                                        modifier = Modifier
                                            .height(barHeight)
                                            .width(20.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                },
                                            ),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .height(4.dp)
                                            .width(20.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.outline),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = weekdayLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected || daySummary.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                            Text(
                                text = dateNumber,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
}
