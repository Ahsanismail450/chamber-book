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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ads.AdBannerCard
import com.example.ads.RewardedPerkCard
import com.example.notifications.HearingReminderReceiver
import com.example.ui.CloudViewModel
import com.example.ui.DiaryViewModel
import com.example.ui.screens.AddCaseScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CaseDetailScreen
import com.example.ui.screens.CauseListScreen
import com.example.ui.screens.ChamberSeatsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlansUpgradeScreen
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
    const val CHAMBER = "chamber"
    const val ADMIN = "admin"
    const val CAUSE_LIST = "cause_list"
    const val VISITING_CARD = "visiting_card"

    fun caseDetail(caseId: Long) = "case_detail/$caseId"
}

private data class GlassNavItem(
    val route: String,
    val labelEn: String,
    val labelUr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val isPrimaryCenter: Boolean = false,
)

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
                val cloudVm: CloudViewModel = viewModel()
                val currentUser by cloudVm.currentUser.collectAsStateWithLifecycle()
                val authLoading by cloudVm.authLoading.collectAsStateWithLifecycle()
                val authStatusText by cloudVm.authStatusText.collectAsStateWithLifecycle()
                val authError by cloudVm.authError.collectAsStateWithLifecycle()
                val context = LocalContext.current

                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        isLoading = authLoading,
                        statusText = authStatusText,
                        errorMessage = authError,
                        onGoogleSignIn = { cloudVm.signInWithGoogle(context) },
                        onAttemptAutoSignIn = { cloudVm.tryAutoSignIn(context) },
                    )
                } else {
                    key(user.uid) {
                        WakeelDiaryRoot(
                            initialCalendarDate = initialDate,
                            vm = vm,
                            cloudVm = cloudVm,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WakeelDiaryRoot(
    initialCalendarDate: String? = null,
    vm: DiaryViewModel = viewModel(),
    cloudVm: CloudViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val summary by vm.summary.collectAsStateWithLifecycle()
    val currentUser by cloudVm.currentUser.collectAsStateWithLifecycle()
    val isAdmin by cloudVm.isAdmin.collectAsStateWithLifecycle()
    val liveEntitlement by cloudVm.entitlement.collectAsStateWithLifecycle()
    val showAds by cloudVm.showAds.collectAsStateWithLifecycle()
    val syncSummary by cloudVm.syncSummary.collectAsStateWithLifecycle()
    val myPaymentRequests by cloudVm.myPaymentRequests.collectAsStateWithLifecycle()
    val adminPaymentRequests by cloudVm.adminPaymentRequests.collectAsStateWithLifecycle()
    val adminUsers by cloudVm.adminUsers.collectAsStateWithLifecycle()
    val adminSubscriptions by cloudVm.adminSubscriptions.collectAsStateWithLifecycle()
    val myChamber by cloudVm.myChamber.collectAsStateWithLifecycle()
    val chamberMembers by cloudVm.chamberMembers.collectAsStateWithLifecycle()
    val chamberInvites by cloudVm.chamberInvites.collectAsStateWithLifecycle()
    val chamberBusy by cloudVm.chamberBusy.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val refreshProgress by vm.refreshProgress.collectAsStateWithLifecycle()
    val addCaseState by vm.addCaseState.collectAsStateWithLifecycle()
    val causeListState by vm.causeListState.collectAsStateWithLifecycle()

    val isUrdu = settings.language == "ur"
    val wc = WakeelColors

    val existingCaseNos = remember(summary.allCases) {
        summary.allCases.map { it.caseEntity.caseNo.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* SettingsScreen refreshes OS permission state automatically on ON_RESUME */ }

    LaunchedEffect(Unit) {
        vm.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        cloudVm.toastMessage.collect { msg ->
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

    val navigateTopLevel: (String) -> Unit = { route ->
        val current = navController.currentBackStackEntry?.destination?.route
        if (current != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(initialCalendarDate) {
        if (!initialCalendarDate.isNullOrBlank()) {
            navigateTopLevel(AppRoutes.CALENDAR)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topLevelRoutes = remember {
        setOf(AppRoutes.HOME, AppRoutes.CALENDAR, AppRoutes.ADD_CASE, AppRoutes.VISITING_CARD, AppRoutes.SETTINGS)
    }
    val showBottomBar = currentRoute in topLevelRoutes

    val navItems = remember {
        listOf(
            GlassNavItem(AppRoutes.HOME, "Home", "ڈائری", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            GlassNavItem(AppRoutes.CALENDAR, "Calendar", "کیلنڈر", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_calendar"),
            GlassNavItem(AppRoutes.ADD_CASE, "Add", "شامل", Icons.Filled.Add, Icons.Filled.Add, "nav_add_case", isPrimaryCenter = true),
            GlassNavItem(AppRoutes.VISITING_CARD, "Profile", "پروفائل", Icons.Filled.Badge, Icons.Outlined.Badge, "nav_profile"),
            GlassNavItem(AppRoutes.SETTINGS, "Settings", "سیٹنگز", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
        )
    }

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
                GlassmorphicBottomNavBar(
                    items = navItems,
                    currentRoute = currentRoute,
                    isUrdu = isUrdu,
                    onSelectRoute = navigateTopLevel,
                )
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
                    val context = LocalContext.current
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
                        onOpenSettings = { navigateTopLevel(AppRoutes.SETTINGS) },
                        onOpenVisitingCard = { navigateTopLevel(AppRoutes.VISITING_CARD) },
                        onOpenCauseList = { navController.navigate(AppRoutes.CAUSE_LIST) },
                        onOpenCase = { id -> navController.navigate(AppRoutes.caseDetail(id)) },
                        onAddCaseClick = { navigateTopLevel(AppRoutes.ADD_CASE) },
                        onLoadSampleCases = vm::loadSampleCases,
                        onClearSampleCases = vm::clearSampleCases,
                        onShareImage = { item, theme, mode -> vm.shareImageCard(context, item, theme, mode) },
                        onShareText = { item, mode -> vm.shareTextSummary(context, item, mode) },
                        onSendTestPush = vm::sendTestNotification,
                        signedInDisplayName = currentUser?.displayName.orEmpty(),
                        planBadgeLabel = when {
                            liveEntitlement.planCode.isChamber -> "CHAMBER"
                            liveEntitlement.isPaidActive -> "PRO"
                            else -> "FREE"
                        },
                        onOpenChamber = { navController.navigate(AppRoutes.CHAMBER) },
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                        adSlot = if (showAds) {
                            {
                                AdBannerCard(
                                    showAds = showAds,
                                    adMobManager = cloudVm.adMobManager,
                                    placementKey = "home_footer",
                                    ownerUid = currentUser?.uid.orEmpty(),
                                    isUrdu = isUrdu,
                                    onRemoveAds = { navController.navigate(AppRoutes.PLANS) },
                                )
                            }
                        } else null,
                    )
                }

                composable(AppRoutes.CALENDAR) {
                    CalendarScreen(
                        summary = summary,
                        settings = settings,
                        initialSelectedDateIso = initialCalendarDate,
                        onOpenCase = { id -> navController.navigate(AppRoutes.caseDetail(id)) },
                        adSlot = if (showAds) {
                            {
                                AdBannerCard(
                                    showAds = showAds,
                                    adMobManager = cloudVm.adMobManager,
                                    placementKey = "calendar_footer",
                                    ownerUid = currentUser?.uid.orEmpty(),
                                    isUrdu = isUrdu,
                                    onRemoveAds = { navController.navigate(AppRoutes.PLANS) },
                                )
                            }
                        } else null,
                    )
                }

                composable(AppRoutes.ADD_CASE) {
                    AddCaseScreen(
                        uiState = addCaseState,
                        settings = settings,
                        existingCaseNos = existingCaseNos,
                        entitlement = liveEntitlement,
                        activeCaseCount = summary.stats.totalActive,
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                        onPrepare = vm::prepareAddCaseScreen,
                        onDistrictSelected = vm::selectDistrict,
                        onReloadCaptcha = { vm.loadSearchCaptcha(freshSession = false) },
                        onResetSession = { vm.loadSearchCaptcha(freshSession = true) },
                        onReloadJudges = vm::loadAddCaseJudges,
                        onSearchOnline = vm::searchCasesOnline,
                        onSaveSearchResult = vm::saveSelectedSearchResult,
                        onFetchCauseList = vm::fetchCauseListForImport,
                        onClearFetchedCauseList = vm::clearFetchedCauseList,
                        onImportCauseListCases = vm::saveSelectedCauseListCases,
                        onSaveManualCase = vm::addManualCaseEntry,
                        onCaseSaved = { savedId ->
                            navController.navigate(AppRoutes.caseDetail(savedId)) {
                                popUpTo(AppRoutes.HOME)
                            }
                        },
                        onBulkCasesSaved = { savedCount, lastId ->
                            if (savedCount == 1 && lastId != null) {
                                navController.navigate(AppRoutes.caseDetail(lastId)) {
                                    popUpTo(AppRoutes.HOME)
                                }
                            } else {
                                navigateTopLevel(AppRoutes.HOME)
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
                    val context = LocalContext.current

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

                composable(AppRoutes.VISITING_CARD) {
                    val context = LocalContext.current
                    VisitingCardScreen(
                        settings = settings,
                        entitlement = liveEntitlement,
                        trackedCaseCount = summary.stats.totalActive,
                        onBack = { navigateTopLevel(AppRoutes.HOME) },
                        onSaveProfile = { name, barNo, chamber, phone, city, email, website, bio ->
                            vm.updateLawyerProfile(name, barNo, chamber, phone, city, email, website, bio)
                            cloudVm.syncProfileToCloud(
                                settings.copy(
                                    lawyerName = name,
                                    barLicenseNo = barNo,
                                    chamberName = chamber,
                                    lawyerPhone = phone,
                                    lawyerCity = city,
                                    lawyerEmail = email,
                                    lawyerWebsite = website,
                                    lawyerBio = bio,
                                ),
                            )
                        },
                        onPickProfilePhoto = { uri -> vm.saveLawyerProfilePhoto(context, uri) },
                        onRemoveProfilePhoto = vm::clearLawyerProfilePhoto,
                        onShareVisitingCard = { theme -> vm.shareVisitingCard(context, theme) },
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                        showBackButton = false,
                    )
                }

                composable(AppRoutes.SETTINGS) {
                    val context = LocalContext.current
                    SettingsScreen(
                        settings = settings,
                        entitlement = liveEntitlement,
                        notificationsAllowed = vm.areNotificationsAllowed(),
                        onRequestNotificationPermission = vm::requestNotificationPermissionNow,
                        onSendTestNotification = vm::sendTestNotification,
                        onBack = { navigateTopLevel(AppRoutes.HOME) },
                        onUpdateLanguage = vm::updateLanguage,
                        onUpdateThemeMode = vm::updateThemeMode,
                        onUpdateReminders = vm::updateReminderSettings,
                        onExportBackup = vm::exportEncryptedBackup,
                        onImportBackup = vm::importEncryptedBackup,
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                        onOpenChamber = { navController.navigate(AppRoutes.CHAMBER) },
                        chamberSummary = when {
                            myChamber != null && myChamber?.ownerUid == currentUser?.uid -> {
                                val ch = myChamber!!
                                "${ch.name} · ${ch.memberUids.size}/${ch.seatLimit} seats used"
                            }
                            myChamber != null -> "${myChamber!!.name} · Active seat"
                            liveEntitlement.canUseSharedChamber -> "Create your chamber (${liveEntitlement.seatLimit} seats ready)"
                            else -> "Join with an invite code or upgrade"
                        },
                        chamberBadge = when {
                            myChamber != null && myChamber?.ownerUid == currentUser?.uid -> {
                                val ch = myChamber!!
                                "OWNER · ${ch.memberUids.size}/${ch.seatLimit}"
                            }
                            myChamber != null -> "MEMBER"
                            liveEntitlement.canUseSharedChamber -> "SETUP"
                            else -> "TEAM"
                        },
                        chamberBadgeActive = myChamber != null,
                        userEmail = currentUser?.email.orEmpty(),
                        isAdmin = isAdmin,
                        syncSummary = syncSummary,
                        onSyncNow = { cloudVm.syncNow() },
                        onOpenAdmin = { navController.navigate(AppRoutes.ADMIN) },
                        onSignOut = { cloudVm.signOut(context) },
                        showBackButton = false,
                        adBannerSlot = if (showAds) {
                            {
                                AdBannerCard(
                                    showAds = showAds,
                                    adMobManager = cloudVm.adMobManager,
                                    placementKey = "settings_footer",
                                    ownerUid = currentUser?.uid.orEmpty(),
                                    isUrdu = isUrdu,
                                    onRemoveAds = { navController.navigate(AppRoutes.PLANS) },
                                )
                            }
                        } else null,
                        rewardedPerkSlot = if (showAds) {
                            {
                                RewardedPerkCard(
                                    showAds = showAds,
                                    adMobManager = cloudVm.adMobManager,
                                    isUrdu = isUrdu,
                                    onRewardEarned = {
                                        cloudVm.emitNotice("Thanks! Starting your bonus court & cloud refresh.")
                                        vm.refreshAllPendingCases()
                                        cloudVm.syncNow(silent = true)
                                    },
                                    onMessage = { msg -> cloudVm.emitNotice(msg) },
                                )
                            }
                        } else null,
                    )
                }

                composable(AppRoutes.PLANS) {
                    PlansUpgradeScreen(
                        entitlement = liveEntitlement,
                        userEmail = currentUser?.email.orEmpty(),
                        lawyerName = settings.lawyerName.ifBlank { currentUser?.displayName.orEmpty() },
                        myRequests = myPaymentRequests,
                        onSubmitPaymentRequest = cloudVm::submitPaymentRequest,
                        onOpenChamber = { navController.navigate(AppRoutes.CHAMBER) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(AppRoutes.CHAMBER) {
                    val displayFallback = settings.lawyerName.ifBlank { currentUser?.displayName.orEmpty() }
                    ChamberSeatsScreen(
                        entitlement = liveEntitlement,
                        currentUid = currentUser?.uid.orEmpty(),
                        defaultChamberName = settings.chamberName.ifBlank {
                            if (displayFallback.isNotBlank()) "$displayFallback Chamber" else ""
                        },
                        defaultCity = settings.lawyerCity,
                        chamber = myChamber,
                        members = chamberMembers,
                        invites = chamberInvites,
                        isBusy = chamberBusy,
                        onCreateChamber = { name, city ->
                            cloudVm.createChamber(name, city, displayFallback)
                        },
                        onUpdateChamber = { name, city ->
                            cloudVm.updateChamberDetails(name, city)
                        },
                        onCreateInvite = { role, email ->
                            cloudVm.createChamberInvite(role, email)
                        },
                        onRevokeInvite = { code ->
                            cloudVm.revokeChamberInvite(code)
                        },
                        onJoinWithCode = { code ->
                            cloudVm.joinChamberWithCode(code, displayFallback)
                        },
                        onUpdateMemberRole = { memberUid, newRole ->
                            cloudVm.updateChamberMemberRole(memberUid, newRole)
                        },
                        onRemoveMember = { member ->
                            cloudVm.removeChamberMember(member)
                        },
                        onLeaveChamber = {
                            cloudVm.leaveChamber()
                        },
                        onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                        onNotify = { msg -> cloudVm.emitNotice(msg) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(AppRoutes.ADMIN) {
                    AdminDashboardScreen(
                        isAdmin = isAdmin,
                        paymentRequests = adminPaymentRequests,
                        users = adminUsers,
                        subscriptions = adminSubscriptions,
                        onApproveRequest = cloudVm::approvePaymentRequest,
                        onRejectRequest = cloudVm::rejectPaymentRequest,
                        onAssignPlan = cloudVm::assignPlanManually,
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

@Composable
private fun GlassmorphicBottomNavBar(
    items: List<GlassNavItem>,
    currentRoute: String?,
    isUrdu: Boolean,
    onSelectRoute: (String) -> Unit,
) {
    val wc = WakeelColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(68.dp)
                .shadow(
                    elevation = if (wc.isDark) 12.dp else 10.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = Color.Black.copy(alpha = if (wc.isDark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (wc.isDark) 0.55f else 0.16f),
                ),
            shape = RoundedCornerShape(28.dp),
            color = wc.navBarContainer,
            border = BorderStroke(1.dp, wc.navBarBorder),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(wc.navBarHighlight, Color.Transparent),
                        ),
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { item ->
                        val selected = currentRoute == item.route
                        val indicatorColor by animateColorAsState(
                            targetValue = when {
                                selected -> wc.navIndicator
                                item.isPrimaryCenter -> wc.accentSoft
                                else -> Color.Transparent
                            },
                            label = "glass_nav_ind_${item.route}",
                        )
                        val iconTint by animateColorAsState(
                            targetValue = when {
                                selected -> wc.navSelectedIcon
                                item.isPrimaryCenter -> wc.accentSoftText
                                else -> wc.navUnselected
                            },
                            label = "glass_nav_icon_${item.route}",
                        )
                        val textColor by animateColorAsState(
                            targetValue = when {
                                selected -> wc.navSelectedText
                                item.isPrimaryCenter -> wc.accentSoftText
                                else -> wc.navUnselected
                            },
                            label = "glass_nav_txt_${item.route}",
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true),
                                    onClick = { onSelectRoute(item.route) },
                                )
                                .testTag(item.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = if (item.isPrimaryCenter) 48.dp else 44.dp, height = 30.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(indicatorColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.labelEn,
                                    tint = iconTint,
                                    modifier = Modifier.size(if (item.isPrimaryCenter) 22.dp else 20.dp),
                                )
                            }
                            Text(
                                text = if (isUrdu) item.labelUr else item.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected || item.isPrimaryCenter) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
