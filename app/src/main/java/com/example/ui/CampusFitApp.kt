package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ConfirmClearAllDialog
import com.example.ui.components.EditGoalDialog
import com.example.ui.components.LogActivitySheet
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.WeekScreen
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusFitApp(
    viewModel: CampusFitViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingEvent by viewModel.pendingEvent.collectAsStateWithLifecycle()
    var currentTabName by rememberSaveable { mutableStateOf(CampusTab.TODAY.name) }
    val currentTab = if (currentTabName == CampusTab.WEEK.name) CampusTab.WEEK else CampusTab.TODAY

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh local calendar date whenever the app resumes
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Refresh automatically at local midnight
    LaunchedEffect(uiState.todayKey) {
        while (true) {
            delay(viewModel.millisUntilNextMidnight())
            viewModel.refreshDate()
        }
    }

    // Back from Week tab returns to Today tab
    BackHandler(enabled = currentTab == CampusTab.WEEK) {
        currentTabName = CampusTab.TODAY.name
    }

    // One-shot feedback snackbars (save / delete with Undo / clear all)
    LaunchedEffect(pendingEvent) {
        when (val event = pendingEvent) {
            is CampusUiEvent.ActivityDeleted -> {
                viewModel.consumeEvent()
                val label = context.getString(event.entry.type.labelRes)
                val message = context.getString(
                    R.string.entry_deleted_format,
                    label,
                    event.entry.minutes,
                )
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = context.getString(R.string.undo),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoDeleteActivity()
                }
            }
            is CampusUiEvent.ActivitySaved -> {
                viewModel.consumeEvent()
                val label = context.getString(event.entry.type.labelRes)
                val message = context.getString(
                    R.string.entry_saved_format,
                    label,
                    event.entry.minutes,
                )
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Short,
                )
            }
            CampusUiEvent.AllDataCleared -> {
                viewModel.consumeEvent()
                snackbarHostState.showSnackbar(
                    message = context.getString(R.string.cleared_snackbar),
                    duration = SnackbarDuration.Short,
                )
            }
            null -> Unit
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.openClearAllDialog() },
                            modifier = Modifier.testTag("clear_all_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.clear_all_cd),
                            )
                        }
                    },
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    ColumnWrapperForBottomBar(
                        currentTab = currentTab,
                        onSelectTab = { currentTabName = it.name },
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        CampusTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTabName = tab.name },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            CampusTab.TODAY -> if (selected) Icons.Filled.Today else Icons.Outlined.Today
                                            CampusTab.WEEK -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
                                        },
                                        contentDescription = null,
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(
                                            if (tab == CampusTab.TODAY) R.string.nav_today else R.string.nav_week,
                                        ),
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                when (currentTab) {
                    CampusTab.TODAY -> TodayScreen(
                        uiState = uiState,
                        onLogActivityClick = { viewModel.openLogSheet() },
                        onEditGoalClick = { viewModel.openEditGoalDialog() },
                        onAddWaterClick = { viewModel.addWater() },
                        onUndoWaterClick = { viewModel.undoLastWater() },
                        onDeleteActivity = { viewModel.deleteActivity(it) },
                        modifier = Modifier.weight(1f),
                    )
                    CampusTab.WEEK -> WeekScreen(
                        uiState = uiState,
                        onSelectDay = { viewModel.selectDay(it) },
                        onDeleteActivity = { viewModel.deleteActivity(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (uiState.isLogSheetOpen) {
        LogActivitySheet(
            isSaving = uiState.isSavingActivity,
            onDismiss = { viewModel.closeLogSheet() },
            onSave = { type, minutes -> viewModel.saveActivity(type, minutes) },
        )
    }

    if (uiState.isEditGoalDialogOpen) {
        EditGoalDialog(
            currentGoalMinutes = uiState.dailyGoalMinutes,
            onDismiss = { viewModel.closeEditGoalDialog() },
            onSave = { rawGoal -> viewModel.saveDailyGoal(rawGoal) },
        )
    }

    if (uiState.isClearAllDialogOpen) {
        ConfirmClearAllDialog(
            onDismiss = { viewModel.closeClearAllDialog() },
            onConfirm = { viewModel.clearAllData() },
        )
    }
}

@Composable
private fun ColumnWrapperForBottomBar(
    currentTab: CampusTab,
    onSelectTab: (CampusTab) -> Unit,
) {
    androidx.compose.foundation.layout.Column {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline,
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            CampusTab.entries.forEach { tab ->
                val selected = tab == currentTab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = when (tab) {
                                CampusTab.TODAY -> if (selected) Icons.Filled.Today else Icons.Outlined.Today
                                CampusTab.WEEK -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
                            },
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(
                                if (tab == CampusTab.TODAY) R.string.nav_today else R.string.nav_week,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                )
            }
        }
    }
}
