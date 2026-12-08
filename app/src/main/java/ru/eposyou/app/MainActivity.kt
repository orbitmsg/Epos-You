package ru.eposyou.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Looks5
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Looks5
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.eposyou.app.notifications.MarksNotifier
import ru.eposyou.app.ui.theme.FallingSnowOverlay
import ru.eposyou.app.ui.theme.HeaderGarlandOverlay
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ru.eposyou.app.ui.AuthState
import ru.eposyou.app.ui.EposViewModel
import ru.eposyou.app.data.local.ThemeMode
import ru.eposyou.app.ui.screens.DiaryScreen
import ru.eposyou.app.ui.screens.GosuslugiWebViewScreen
import ru.eposyou.app.ui.screens.HomeworkScreen
import ru.eposyou.app.ui.screens.LoginScreen
import ru.eposyou.app.ui.screens.MarksScreen
import ru.eposyou.app.ui.screens.SettingsScreen
import ru.eposyou.app.ui.theme.EposYouTheme

class MainActivity : ComponentActivity() {
    private var latestVm: EposViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: EposViewModel = viewModel()
            latestVm = vm
            val state by vm.uiState.collectAsState()

            LaunchedEffect(Unit) {
                handleNotificationIntent(intent, vm)
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark }
                )
                onDispose {}
            }

            EposYouTheme(prefs = state.preferences) {
                EposYouRoot(vm = vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestVm?.let { handleNotificationIntent(intent, it) }
    }

    private fun handleNotificationIntent(intent: Intent?, vm: EposViewModel) {
        if (intent?.getBooleanExtra("test_mark_notification", false) == true) {
            intent.removeExtra("test_mark_notification")
            MarksNotifier.sendTestNotification(
                context = this,
                subjectRaw = "ОП.07 Компьютерные сети",
                markText = "5",
                date = vm.uiState.value.selectedDay.toString()
            )
            return
        }
        val subj = intent?.getStringExtra(MarksNotifier.EXTRA_SUBJECT_NAME) ?: return
        val dateStr = intent.getStringExtra(MarksNotifier.EXTRA_MARK_DATE)
        intent.removeExtra(MarksNotifier.EXTRA_SUBJECT_NAME)
        intent.removeExtra(MarksNotifier.EXTRA_MARK_DATE)
        vm.openLessonFromNotification(subj, dateStr)
    }
}

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DIARY("Дневник", Icons.Rounded.CalendarToday, Icons.Outlined.CalendarToday),
    MARKS("Оценки", Icons.Rounded.Looks5, Icons.Outlined.Looks5),
    HOMEWORK("Домашка", Icons.AutoMirrored.Rounded.Assignment, Icons.AutoMirrored.Outlined.Assignment),
    SETTINGS("Настройки", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
private fun EposYouRoot(vm: EposViewModel) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    when (val auth = state.authState) {
        is AuthState.LoggedOut -> {
            LoginScreen(
                errorMessage = state.errorMessage,
                onLoginClick = vm::startGosuslugiLogin
            )
        }
        is AuthState.GosuslugiWebView -> {
            GosuslugiWebViewScreen(
                onTokenReceived = vm::onEposTokenReceived,
                onBack = vm::cancelLogin
            )
        }
        is AuthState.ExchangingCode -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is AuthState.Authenticated -> {
            val tabs = MainTab.entries
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* User decision handled by OS */ }

            LaunchedEffect(Unit) {
                MarksNotifier.ensureChannel(context)
                MarksNotifier.schedulePeriodicChecks(context)
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            LaunchedEffect(state.pendingNotificationTarget) {
                if (state.pendingNotificationTarget != null && pagerState.currentPage != 0) {
                    pagerState.animateScrollToPage(0)
                }
            }

            LaunchedEffect(state.errorMessage) {
                val msg = state.errorMessage
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    vm.clearError()
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        LiquidNavigationBar(
                            tabs = tabs,
                            pagerState = pagerState,
                            hideNavLabels = state.preferences.hideNavLabels,
                            liquidAnimation = state.preferences.liquidNavAnimation,
                            onSelectTab = { index ->
                                scope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) { page ->
                        when (tabs[page]) {
                            MainTab.DIARY -> DiaryScreen(
                                weekStart = state.selectedWeekStart,
                                selectedDay = state.selectedDay,
                                schedule = state.schedule,
                                progress = state.progress,
                                weekMarks = state.weekMarks,
                                homeworks = state.homeworks,
                                ptpitLessons = state.ptpitLessons,
                                isLoading = state.isLoading,
                                newYear2027 = state.preferences.newYear2027,
                                pendingNotificationTarget = state.pendingNotificationTarget,
                                onClearNotificationTarget = vm::clearNotificationTarget,
                                onSelectDay = vm::selectDay,
                                onShiftWeek = vm::shiftWeek,
                                onRefresh = vm::refreshAll
                            )
                            MainTab.MARKS -> MarksScreen(
                                progress = state.progress,
                                isLoading = state.isLoading,
                                newYear2027 = state.preferences.newYear2027,
                                onRefresh = vm::refreshAll
                            )
                            MainTab.HOMEWORK -> HomeworkScreen(
                                homeworks = state.homeworks,
                                isLoading = state.isLoading,
                                newYear2027 = state.preferences.newYear2027,
                                onRefresh = vm::refreshAll
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                session = auth.session,
                                preferences = state.preferences,
                                onThemeModeChange = vm::updateThemeMode,
                                onDynamicColorChange = vm::updateDynamicColor,
                                onHideNavLabelsChange = vm::updateHideNavLabels,
                                onNewYear2027Change = vm::updateNewYear2027,
                                onUpdatePreferences = vm::updatePreferences,
                                onResetUiPreferences = vm::resetUiPreferences,
                                onFontChoiceChange = vm::updateFontChoice,
                                onImportFont = vm::importCustomFont,
                                onLogout = vm::logout
                            )
                        }
                    }
                }
                if (state.preferences.newYear2027) {
                    HeaderGarlandOverlay(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                    )
                    FallingSnowOverlay()
                }
            }
        }
    }
}

@Composable
private fun LiquidNavigationBar(
    tabs: List<MainTab>,
    pagerState: PagerState,
    hideNavLabels: Boolean,
    liquidAnimation: Boolean,
    onSelectTab: (Int) -> Unit
) {
    val barHeight = if (hideNavLabels) 64.dp else 80.dp
    val pillWidth = 64.dp
    val pillHeight = 32.dp
    val pillTop = if (hideNavLabels) (barHeight - pillHeight) / 2 else 12.dp
    val tabCount = tabs.size.coerceAtLeast(1)
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val currentProgress by remember(pagerState, tabCount) {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (tabCount - 1).toFloat())
        }
    }

    Surface(
        color = NavigationBarDefaults.containerColor,
        tonalElevation = NavigationBarDefaults.Elevation,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                    .height(barHeight)
                    .drawBehind {
                        val tabWidthPx = size.width / tabCount
                        val pillWidthPx = pillWidth.toPx()
                        val pillHeightPx = pillHeight.toPx()
                        val pillTopPx = pillTop.toPx()

                        val progress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, (tabCount - 1).toFloat())
                        val baseIndex = kotlin.math.floor(progress).toInt()
                            .coerceIn(0, (tabCount - 2).coerceAtLeast(0))
                        val fraction = (progress - baseIndex).coerceIn(0f, 1f)

                        val leadEase = FastOutSlowInEasing.transform((fraction * 1.45f).coerceAtMost(1f))
                        val trailEase = FastOutSlowInEasing.transform(((fraction - 0.25f) / 0.75f).coerceIn(0f, 1f))

                        val leftTab = if (liquidAnimation) baseIndex + trailEase else progress
                        val rightTab = if (liquidAnimation) baseIndex + leadEase else progress
                        val startX = tabWidthPx * leftTab + (tabWidthPx - pillWidthPx) / 2f
                        val endX = tabWidthPx * rightTab + (tabWidthPx - pillWidthPx) / 2f + pillWidthPx
                        val currentWidthPx = (endX - startX).coerceAtLeast(pillWidthPx)

                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset(startX, pillTopPx),
                            size = Size(currentWidthPx, pillHeightPx),
                            cornerRadius = CornerRadius(pillHeightPx / 2f, pillHeightPx / 2f)
                        )
                    }
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { index, tab ->
                        val weight = (1f - kotlin.math.abs(currentProgress - index)).coerceIn(0f, 1f)
                        val iconTint = lerp(
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                            weight
                        )
                        val labelTint = lerp(
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            MaterialTheme.colorScheme.onSurface,
                            weight
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectTab(index) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = if (hideNavLabels) Arrangement.Center else Arrangement.Top
                        ) {
                            if (!hideNavLabels) {
                                Spacer(Modifier.height(12.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(pillHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (weight > 0.5f) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = iconTint
                                )
                            }
                            if (!hideNavLabels) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (weight > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                                    color = labelTint,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
