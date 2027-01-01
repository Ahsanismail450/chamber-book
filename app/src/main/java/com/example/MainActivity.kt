package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.notifications.HearingReminderReceiver
import com.example.ui.DiaryViewModel
import com.example.ui.screens.AddCaseScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CaseDetailScreen
import com.example.ui.screens.CauseListScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlansScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VisitingCardScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WakeelColors
import com.example.ui.theme.WakeelDiaryTheme

object AppRoutes {
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val ADD_CASE = "add_case"
    const val CASE_DETAIL = "case_detail/{caseId}"
    const val SETTINGS = "settings"
    const val PLANS = "plans"
    const val CAUSE_LIST = "cause_list"
    const val VISITING_CARD = "visiting_card"

    fun caseDetail(caseId: Long) = "case_detail/$caseId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val initialDate = intent?.getStringExtra(HearingReminderReceiver.EXTRA_OPEN_DATE_ISO)
        setContent {
            val vm: DiaryViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val themeMode = ThemeMode.fromKey(settings.themeMode)
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }
            WakeelDiaryTheme(themeMode = themeMode, darkTheme = isDark) {
                WakeelDiaryRoot(initialCalendarDate = initialDate, vm = vm)
            }
        }
    }
}

@Composable
fun WakeelDiaryRoot(
    initialCalendarDate: String? = null,
    vm: DiaryViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val summary by vm.summary.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val refreshProgress by vm.refreshProgress.collectAsStateWithLifecycle()
    val addCaseState by vm.addCaseState.collectAsStateWithLifecycle()
    val causeListState by vm.causeListState.collectAsStateWithLifecycle()

    val isUrdu = settings.language == "ur"
    val wc = WakeelColors

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Gracefully continue whether granted or denied */ }

    LaunchedEffect(Unit) {
        vm.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        vm.requestNotificationPermission.collect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(initialCalendarDate) {
        if (!initialCalendarDate.isNullOrBlank()) {
            navController.navigate(AppRoutes.CALENDAR) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(AppRoutes.HOME, AppRoutes.CALENDAR, AppRoutes.ADD_CASE)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(wc.canvasTop, wc.canvasBottom),
                ),
            )
            .drawBehind {
                drawCircle(
                    color = wc.canvasGlow,
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                )
                drawCircle(
                    color = if (wc.isDark) Color(0x1A2D4F7A) else Color(0x182B486B),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.08f, size.height * 0.82f),
                )
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = wc.navBarContainer,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets.navigationBars,
                ) {
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = wc.navSelectedIcon,
                        selectedTextColor = wc.navSelectedText,
                        indicatorColor = wc.navIndicator,
                        unselectedIconColor = wc.navUnselected,
                        unselectedTextColor = wc.navUnselected,
                    )

                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.HOME,
                        onClick = {
                            if (currentRoute != AppRoutes.HOME) {
                                navController.navigate(AppRoutes.HOME) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == AppRoutes.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = "Home hearings",
                            )
                        },
                        label = {
                            Text(
                                text = if (isUrdu) "ڈائری" else "Home",
                                fontWeight = if (currentRoute == AppRoutes.HOME) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        colors = navItemColors,
                        modifier = Modifier.testTag("nav_home"),
                    )

                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.CALENDAR,
                        onClick = {
                            if (currentRoute != AppRoutes.CALENDAR) {
                                navController.navigate(AppRoutes.CALENDAR) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == AppRoutes.CALENDAR) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth,
                                contentDescription = "Hearing calendar",
                            )
                        },
                        label = {
                            Text(
                                text = if (isUrdu) "کیلنڈر" else "Calendar",
                                fontWeight = if (currentRoute == AppRoutes.CALENDAR) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        colors = navItemColors,
                        modifier = Modifier.testTag("nav_calendar"),
                    )

                    NavigationBarItem(
                        selected = currentRoute == AppRoutes.ADD_CASE,
                        onClick = {
                            if (currentRoute != AppRoutes.ADD_CASE) {
                                navController.navigate(AppRoutes.ADD_CASE) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add new case",
                            )
                        },
                        label = {
                            Text(
                                text = if (isUrdu) "نیا کیس" else "Add case",
                                fontWeight = if (currentRoute == AppRoutes.ADD_CASE) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = wc.navSelectedIcon,
                            selectedTextColor = wc.navSelectedText,
                            indicatorColor = wc.navIndicator,
                            unselectedIconColor = wc.navSelectedText,
                            unselectedTextColor = wc.navSelectedText,
                        ),
                        modifier = Modifier.testTag("nav_add_case"),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = AppRoutes.HOME,
            ) {
                composable(AppRoutes.HOME) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    HomeScreen(
                        summary = summary,
                        filters = filters,
                        searchQuery = searchQuery,
                        settings = settings,
                        refreshProgress = refreshProgress,
                        onSearchChange = vm::updateSearchQuery,
                        onQuickFilterChange = vm::updateQuickFilter,
                        onApplyFilters = vm::updateFilters,
                        onResetFilters = vm::clearFacetFilters,
                        onRefreshAll = vm::refreshAllPendingCases,
                        onRefreshSingle = vm::refreshSingleCase,
                        onCancelRefresh = vm::cancelRefresh,
                        onToggleLanguage = vm::toggleLanguage,
                        onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
                        onOpenVisitingCard = { navController.navigate(AppRoutes.VISITING_CARD) },
                        onOpenCauseList = { navController.navigate(AppRoutes.CAUSE_LIST) },
                        onOpenCase = { id -> navController.navigate(AppRoutes.caseDetail(id)) },
                        onAddCaseClick = {
                            navController.navigate(AppRoutes.ADD_CASE) {
                                launchSingleTop = true
                            }
                        },
                        onLoadSampleCases = vm::loadSampleCases,
                        onClearSampleCases = vm::clearSampleCases,
                        onShareImage = { item, theme, mode -> vm.shareImageCard(context, item, theme, mode) },
                        onShareText = { item, mode -> vm.shareTextSummary(context, item, mode) },
                        onSendTestPush = vm::sendTestNotification,
                    )
                }

                composable(AppRoutes.CALENDAR) {
                    CalendarScreen(
                        summary = summary,
                        settings = settings,
                        initialSelectedDateIso = initialCalendarDate,
                        onOpenCase = { id -> navController.navigate(AppRoutes.caseDetail(id)) },
                    )
                }

                composable(AppRoutes.ADD_CASE) {
                    AddCaseScreen(
                        uiState = addCaseState,
                        settings = settings,
                        onPrepare = vm::prepareAddCaseScreen,
                        onDistrictSelected = vm::selectDistrict,
                        onReloadCaptcha = { vm.loadSearchCaptcha(freshSession = false) },
                        onResetSession = { vm.loadSearchCaptcha(freshSession = true) },
                        onSearchOnline = vm::searchCasesOnline,
                        onSaveSearchResult = vm::saveSelectedSearchResult,
                        onSaveManualCase = vm::addManualCaseEntry,
                        onCaseSaved = { savedId ->
                            navController.navigate(AppRoutes.caseDetail(savedId)) {
                                popUpTo(AppRoutes.HOME)
                            }
                        },
                    )
                }

                composable(
                    route = AppRoutes.CASE_DETAIL,
                    arguments = listOf(navArgument("caseId") { type = NavType.LongType }),
                ) { backStack ->
                    val caseId = backStack.arguments?.getLong("caseId") ?: 0L
                    val item by vm.observeCase(caseId).collectAsState(initial = null)
                    val context = androidx.compose.ui.platform.LocalContext.current

                    CaseDetailScreen(
                        item = item,
                        settings = settings,
                        isRefreshing = refreshProgress.isRunning,
                        onBack = { navController.popBackStack() },
                        onRefresh = { vm.refreshSingleCase(caseId) },
                        onMarkVerified = { effDateIso -> vm.markCaseDateVerified(caseId, effDateIso) },
                        onClearChangeFlag = { vm.clearChangeFlag(caseId) },
                        onSaveLawyerFields = { clientName, clientPhone, mySide, notes, feeNote, tag, archived ->
                            vm.saveLawyerFields(caseId, clientName, clientPhone, mySide, notes, feeNote, tag, archived)
                        },
                        onAddManualDate = { raw, note -> vm.addManualDate(caseId, raw, note) },
                        onDeleteManualDate = { mdId -> vm.deleteManualDate(mdId) },
                        onShareImage = { theme, mode -> item?.let { vm.shareImageCard(context, it, theme, mode) } },
                        onShareText = { mode -> item?.let { vm.shareTextSummary(context, it, mode) } },
                        onDeleteCase = {
                            vm.deleteCase(caseId) {
                                navController.popBackStack(AppRoutes.HOME, inclusive = false)
                            }
                        },
                    )
                }

                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        entitlement = vm.entitlement,
                        notificationsAllowed = vm.areNotificationsAllowed(),
                        onRequestNotificationPermission = vm::requestNotificationPermissionNow,
                        onSendTestNotification = vm::sendTestNotification,
                        onBack = { navController.popBackStack() },
                        onUpdateLanguage = vm::updateLanguage,
                        onUpdateThemeMode = vm::updateThemeMode,
                        onUpdateReminders = vm::updateReminderSettings,
                        onUpdateLawyerProfile = vm::updateLawyerProfile,
                        onOpenVisitingCard = { navController.navigate(AppRoutes.VISITING_CARD) },
                        onExportBackup = vm::exportEncryptedBackup,
                        onImportBackup = vm::importEncryptedBackup,
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                    )
                }

                composable(AppRoutes.VISITING_CARD) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    VisitingCardScreen(
                        settings = settings,
                        trackedCaseCount = summary.stats.totalActive,
                        onBack = { navController.popBackStack() },
                        onSaveProfile = vm::updateLawyerProfile,
                        onPickProfilePhoto = { uri -> vm.saveLawyerProfilePhoto(context, uri) },
                        onRemoveProfilePhoto = vm::clearLawyerProfilePhoto,
                        onShareVisitingCard = { theme -> vm.shareVisitingCard(context, theme) },
                    )
                }

                composable(AppRoutes.PLANS) {
                    PlansScreen(
                        entitlement = vm.entitlement,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(AppRoutes.CAUSE_LIST) {
                    CauseListScreen(
                        uiState = causeListState,
                        settings = settings,
                        onPrepare = { districtId, freshSession -> vm.prepareCauseListLookup(districtId, freshSession) },
                        onFetch = vm::fetchCauseListSerials,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
