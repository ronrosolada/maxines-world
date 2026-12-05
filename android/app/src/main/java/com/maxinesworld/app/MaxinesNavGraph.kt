package com.maxinesworld.app

import com.maxinesworld.featurelessonplayer.AssessmentArenaRoute
import com.maxinesworld.featurelessonplayer.AssessmentArenaViewModel

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.GodModeManager
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentAuthScreen
import com.maxinesworld.featureauth.ParentSession
import kotlinx.coroutines.delay
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.featurechildhome.PlayroomHomeScreen
import com.maxinesworld.featurechildhome.PlayroomHomeViewModel
import com.maxinesworld.featurechildhome.PlayroomHomeUiState
import com.maxinesworld.featurechildhome.QuestAction
import com.maxinesworld.featurechildhome.LivingSanctuaryRoute
import com.maxinesworld.featurechildhome.LivingSanctuaryViewModel
import com.maxinesworld.featurelessonplayer.QuickBitsScreen
import com.maxinesworld.featurelessonplayer.QuickBitsViewModel
import com.maxinesworld.featurelessonplayer.VideoLibraryScreen
import com.maxinesworld.featurelessonplayer.VideoLibraryViewModel
import com.maxinesworld.featureparent.ParentDashboardScreen
import com.maxinesworld.featureparent.ParentGateScreen
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import com.maxinesworld.featurerewards.TreatShopScreen
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.engineminigame.MiniGameResult
import com.maxinesworld.gamecatcafe.CatCafeDashScreen
import com.maxinesworld.gamekittenmatch.KittenMatchScreen
import com.maxinesworld.gamepawprintparkour.PawprintParkourScreen
import com.maxinesworld.gamepawprintparkour.ParkourResult
import com.maxinesworld.gametarsiercanopy.TARSIER_CANOPY_GAME_ID
import com.maxinesworld.gametarsiercanopy.TarsierCanopyScreen
import com.maxinesworld.gametarsiercanopy.TarsierResult
import com.maxinesworld.featurerangerjournal.PolaroidCameraScreen
import com.maxinesworld.featurerangerjournal.RangerJournalScreen
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch


/**
 * Live view of the caregiver session. It sleeps until the stored expiry and then flips, so a
 * screen already composed cannot keep rendering past the session (M-AUTH2). The state is keyed
 * on the expiry, so a renewed session re-arms the timer.
 */
@Composable
private fun rememberSessionAuthorized(session: ParentSession): Boolean {
    val expiresAt by session.expiresAtEpochMillis.collectAsStateWithLifecycle()
    var authorized by remember(expiresAt) { mutableStateOf(session.isAuthorized()) }
    LaunchedEffect(expiresAt) {
        val remaining = expiresAt - System.currentTimeMillis()
        if (remaining > 0) delay(remaining)
        authorized = session.isAuthorized()
    }
    return authorized
}

object Routes {
    const val PARENT_AUTH = "parent_auth"
    const val CHILD_HOME = "child_home/{childId}"
    const val TREAT_SHOP = "treat_shop/{childId}"
    const val VIDEO_LIBRARY = "video_library/{childId}?subject={subject}"
    const val ASSESSMENT_ARENA = "assessment_arena/{childId}?subject={subject}&packId={packId}"
    const val QUICK_BITS = "quick_bits/{childId}"
    const val PARENT_DASHBOARD = "parent_dashboard/{childId}"
    const val PARENT_GATE = "parent_gate/{childId}"
    const val WILDLIFE_FIELD_GUIDE = "wildlife_field_guide/{childId}?badgeId={badgeId}"
    const val SANCTUARY = "sanctuary/{childId}"
    const val RANGER_JOURNAL = "ranger_journal/{childId}"
    const val RANGER_CAMERA = "ranger_camera/{childId}?sceneId={sceneId}"

    private fun segment(value: String): String = Uri.encode(value)

    fun childHome(childId: String) = "child_home/${segment(childId)}"
    fun sanctuary(childId: String) = "sanctuary/${segment(childId)}"
    fun treatShop(childId: String) = "treat_shop/${segment(childId)}"
    fun assessmentArena(childId: String, subject: String? = null, packId: String? = null) =
        "assessment_arena/${segment(childId)}?subject=${segment(subject.orEmpty())}&packId=${segment(packId.orEmpty())}"

    fun videoLibrary(childId: String, subject: String? = null) =
        "video_library/${segment(childId)}?subject=${segment(subject.orEmpty())}"

    fun quickBits(childId: String) = "quick_bits/${segment(childId)}"
    fun parentDashboard(childId: String) = "parent_dashboard/${segment(childId)}"
    fun parentGate(childId: String) = "parent_gate/${segment(childId)}"
    fun wildlifeFieldGuide(childId: String, badgeId: String? = null): String =
        "wildlife_field_guide/${segment(childId)}?badgeId=${segment(badgeId.orEmpty())}"

    fun rangerJournal(childId: String) = "ranger_journal/${segment(childId)}"

    fun rangerCamera(childId: String, sceneId: String? = null) =
        "ranger_camera/${segment(childId)}?sceneId=${segment(sceneId.orEmpty())}"
}

/** Revokes the caregiver session as soon as the dashboard leaves composition. */
@Composable
internal fun CloseParentSessionOnLeave(parentSession: ParentSession) {
    DisposableEffect(Unit) {
        onDispose { parentSession.revoke() }
    }
}

@Composable
fun MaxinesNavGraph(navController: NavHostController) {
    var startDest by remember { mutableStateOf<String?>(null) }
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(
            navController.context.applicationContext,
            com.maxinesworld.app.di.StartupCheckEntryPoint::class.java
        )
    }

    LaunchedEffect(Unit) {
        // Application.onCreate runs the corruption guard off-main before Room opens.
        DatabaseReadyGate.await()
        val parentDao = entryPoint.parentAccountDao()
        val childDao = entryPoint.childProfileDao()
        val authManager = entryPoint.authManager()

        val requiresSetup = authManager.requiresSetup()
        val parent = parentDao.getParent()
        val children = parent?.let { childDao.getByParent(it.id) } ?: emptyList()
        // A fresh install — or one still carrying the old shared PIN — must choose a
        // caregiver PIN before any child or parent surface opens.
        startDest = when (val boot = bootDestinationFor(requiresSetup, children.firstOrNull()?.id)) {
            is BootDestination.ChildHome -> Routes.childHome(boot.childId)
            BootDestination.Caregiver -> Routes.PARENT_AUTH
        }
    }

    if (startDest == null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    NavHost(
        navController = navController,
        startDestination = startDest!!
    ) {
        composable(Routes.PARENT_AUTH) {
            ParentAuthScreen(
                onChildSelected = { childId ->
                    navController.navigate(Routes.childHome(childId)) {
                        // Clear the whole stack, not PARENT_AUTH: when the caregiver arrived
                        // here while still authorized (expired session -> CHILD_SELECT), no
                        // PARENT_AUTH entry exists, the pop is ignored, and a second CHILD_HOME
                        // is pushed — back then walks child screen -> child screen (M-NAV2).
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Routes.CHILD_HOME,
            arguments = listOf(navArgument("childId") { type = NavType.StringType })
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val homeViewModel: PlayroomHomeViewModel = hiltViewModel(backStackEntry)
            val homeState by homeViewModel.state.collectAsStateWithLifecycle()
            PlayroomHomeScreen(
                state = homeState,
                onSubjectClick = { subjectId ->
                    if (homeViewModel.onSubjectSelected(subjectId)) {
                        navController.navigate(Routes.videoLibrary(childId, subjectId))
                        homeViewModel.onOpenFinished()
                    }
                },
                onQuestAction = { action ->
                    when (action) {
                        QuestAction.OpenVideoQuest -> {
                            val quest = (homeState as? PlayroomHomeUiState.Content)?.quest
                            val target = quest?.nextTargetId?.let { nextTargetId ->
                                quest.targets.firstOrNull { it.mediaId == nextTargetId }
                            }
                            if (target != null) {
                                when (target.type) {
                                    com.maxinesworld.featurechildhome.QuestTargetType.ARENA ->
                                        navController.navigate(
                                            Routes.assessmentArena(childId, target.subjectId, target.arenaPackId),
                                        )
                                    com.maxinesworld.featurechildhome.QuestTargetType.HOME_PRACTICE ->
                                        homeViewModel.onHomePhrasePracticed(target.mediaId)
                                    else -> navController.navigate(Routes.videoLibrary(childId, target.subjectId))
                                }
                            }
                        }
                        QuestAction.RetryMission -> homeViewModel.retry()
                        QuestAction.Continue -> {
                            navController.navigate(Routes.videoLibrary(childId))
                        }
                        QuestAction.ChooseSubject -> { /* focus move handled in screen */ }
                        QuestAction.ViewReward -> {
                            // The completed-quest reward is the 5-minute play break
                            // minted by DailyQuestRewardWriter under a deterministic
                            // id. Open THAT experience (the honest fulfillment of the
                            // "break + sanctuary piece" promise) rather than the token
                            // shop the old handler pointed to.
                            // T3.2: the break belongs to the day the completed
                            // quest set was rendered for, not to whatever day
                            // the clock says when the child taps.
                            val dayKey = (homeState as? com.maxinesworld.featurechildhome.PlayroomHomeUiState.Content)
                                ?.dayKey
                                ?.takeIf { it.isNotBlank() }
                                ?: java.time.LocalDate.now().toString()
                            navController.navigate(
                                MiniGameRoutes.hub(childId, "reward-break:$childId:$dayKey")
                            )
                        }
                        QuestAction.OpenPlayground -> {
                            val godMode = (homeState as? PlayroomHomeUiState.Content)
                                ?.quest?.godModeEnabled == true
                            navController.navigate(
                                MiniGameRoutes.hub(childId, playgroundRewardBreakId(childId, godMode)),
                            )
                        }
                    }
                },
                onQuestTargetClick = { target ->
                    when (target.type) {
                        com.maxinesworld.featurechildhome.QuestTargetType.ARENA ->
                            navController.navigate(
                                Routes.assessmentArena(childId, target.subjectId, target.arenaPackId),
                            )
                        com.maxinesworld.featurechildhome.QuestTargetType.HOME_PRACTICE ->
                            homeViewModel.onHomePhrasePracticed(target.mediaId)
                        else -> navController.navigate(Routes.videoLibrary(childId, target.subjectId))
                    }
                },
                onHomeClick = { /* Home is the current destination — no push */ },
                onCollectionClick = {
                    navController.navigate(Routes.wildlifeFieldGuide(childId))
                },
                onTreatShopClick = {
                    navController.navigate(Routes.treatShop(childId))
                },
                onQuickBitsClick = {
                    navController.navigate(Routes.quickBits(childId))
                },
                onVideosClick = {
                    navController.navigate(Routes.videoLibrary(childId))
                },
                onAssessmentsClick = {
                    navController.navigate(Routes.assessmentArena(childId))
                },
                onOpenCollection = {
                    navController.navigate(Routes.wildlifeFieldGuide(childId))
                },
                onVisitSanctuary = { navController.navigate(Routes.sanctuary(childId)) },
                onOpenJournal = { navController.navigate(Routes.rangerJournal(childId)) },
                onParentsClick = {
                    navController.navigate(Routes.parentGate(childId))
                },
                onRetry = homeViewModel::retry,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.SANCTUARY,
            arguments = listOf(navArgument("childId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val viewModel: LivingSanctuaryViewModel = hiltViewModel(backStackEntry)
            LivingSanctuaryRoute(
                onBack = { navController.popBackStack() },
                onOpenJournal = { navController.navigate(Routes.rangerCamera(childId)) },
                onTreatShopClick = { navController.navigate(Routes.treatShop(childId)) },
                viewModel = viewModel,
            )
        }

        composable(
            route = Routes.RANGER_JOURNAL,
            arguments = listOf(navArgument("childId") { type = NavType.StringType })
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val parentSession = entryPoint.parentSession()
            // A journal PIN authorises exactly one export. It never opens the parent
            // dashboard session, it is consumed by the export (or its cancellation),
            // and it dies when the journal route leaves the back stack.
            var exportGrant by remember { mutableStateOf(false) }
            var pendingExport by remember { mutableStateOf<(() -> Unit)?>(null) }
            var showExportGate by remember { mutableStateOf(false) }
            var gateRequestId by remember { mutableIntStateOf(0) }
            DisposableEffect(Unit) {
                onDispose {
                    exportGrant = false
                    pendingExport = null
                    parentSession.revoke()
                }
            }
            RangerJournalScreen(
                childId = childId,
                onBack = { navController.popBackStack() },
                onTakePhoto = { navController.navigate(Routes.rangerCamera(childId)) },
                isExportAuthorized = { exportGrant },
                onRequestExportAuthorization = { action ->
                    pendingExport = action
                    gateRequestId += 1
                    showExportGate = true
                },
                onExportFinished = {
                    exportGrant = false
                    pendingExport = null
                },
            )
            if (showExportGate) {
                Dialog(
                    onDismissRequest = {
                        showExportGate = false
                        pendingExport = null
                        exportGrant = false
                    },
                    properties = DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        ParentGateScreen(
                            startsParentSession = false,
                            onAuthenticated = {
                                val action = pendingExport
                                showExportGate = false
                                pendingExport = null
                                exportGrant = true
                                action?.invoke()
                            },
                            onBack = {
                                showExportGate = false
                                pendingExport = null
                            },
                            // A fresh gate per request: an old success token must never
                            // authorise a second export.
                            viewModel = hiltViewModel(key = "journal-export-$gateRequestId"),
                        )
                    }
                }
            }
        }

        composable(
            route = Routes.RANGER_CAMERA,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("sceneId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val sceneId = backStackEntry.arguments?.getString("sceneId")?.takeIf(String::isNotBlank)
            PolaroidCameraScreen(
                childId = childId,
                initialSceneId = sceneId,
                onBack = { navController.popBackStack() },
            )
        }

                composable(
            route = Routes.ASSESSMENT_ARENA,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("subject") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("packId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            )
        ) { backStackEntry ->
            val arenaPackId = backStackEntry.arguments?.getString("packId")?.takeIf(String::isNotBlank)
            val arenaViewModel: AssessmentArenaViewModel = hiltViewModel(backStackEntry)
            val homeEntry = remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(Routes.CHILD_HOME) }.getOrNull()
            }
            val homeState = homeEntry?.let { entry ->
                hiltViewModel<PlayroomHomeViewModel>(entry).state.collectAsStateWithLifecycle().value
            }
            val starBalance = (homeState as? PlayroomHomeUiState.Content)?.starBalance
            LaunchedEffect(arenaPackId) {
                arenaPackId?.let(arenaViewModel::startQuiz)
            }
            AssessmentArenaRoute(
                onBack = { navController.popBackStack() },
                viewModel = arenaViewModel,
                mascotRes = com.maxinesworld.featurechildhome.R.drawable.mw_mascot_guide,
                subjectArtRes = { subjectKey ->
                    when (subjectKey.trim().lowercase()) {
                        "mathematics", "math" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_math_number_fun
                        "english" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_english_story_time
                        "science" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_science_discovery
                        "filipino" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_filipino_kwentuhan
                        "araling-panlipunan", "araling_panlipunan", "makabansa", "heritage-harbor" ->
                            com.maxinesworld.featurechildhome.R.drawable.mw_subject_ap_heritage
                        "gmrc" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_gmrc_kindness
                        else -> null
                    }
                },
                starBalance = starBalance,
            )
        }

        composable(
            route = Routes.QUICK_BITS,
            arguments = listOf(navArgument("childId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val viewModel: QuickBitsViewModel = hiltViewModel(backStackEntry)
            val state by viewModel.state.collectAsStateWithLifecycle()
            QuickBitsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onRefresh = { viewModel.loadCatalog(true) },
                onSelectCategory = viewModel::selectCategory,
                onPlayVideo = viewModel::playVideo,
                onStopPlaying = viewModel::stopPlaying,
                onDownloadSingle = viewModel::downloadSingle,
            )
        }

        composable(
            route = Routes.VIDEO_LIBRARY,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("subject") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val subjectArg = backStackEntry.arguments?.getString("subject")
            val homeEntry = remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(Routes.CHILD_HOME) }.getOrNull()
            }
            val homeState = homeEntry?.let { entry ->
                hiltViewModel<PlayroomHomeViewModel>(entry).state.collectAsStateWithLifecycle().value
            }
            val starBalance = (homeState as? PlayroomHomeUiState.Content)?.starBalance
            val subjectArtRes = remember(subjectArg) {
                when (subjectArg?.trim()?.lowercase()) {
                    "mathematics", "math" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_math_number_fun
                    "english" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_english_story_time
                    "science" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_science_discovery
                    "filipino" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_filipino_kwentuhan
                    "araling-panlipunan", "araling_panlipunan", "makabansa", "heritage-harbor" ->
                        com.maxinesworld.featurechildhome.R.drawable.mw_subject_ap_heritage
                    "gmrc" -> com.maxinesworld.featurechildhome.R.drawable.mw_subject_gmrc_kindness
                    else -> null
                }
            }
            VideoLibraryScreen(
                onBack = { navController.popBackStack() },
                onOpenFieldGuide = { badgeId ->
                    navController.navigate(Routes.wildlifeFieldGuide(childId, badgeId))
                },
                subjectArtRes = subjectArtRes,
                mascotRes = com.maxinesworld.featurechildhome.R.drawable.mw_mascot_guide,
                starBalance = starBalance,
            )
        }

        composable(
            route = Routes.TREAT_SHOP,
            arguments = listOf(navArgument("childId") { type = NavType.StringType })
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            TreatShopScreen(
                childId = childId,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.PARENT_GATE,
            arguments = listOf(navArgument("childId") { type = NavType.StringType })
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            ParentGateScreen(
                onAuthenticated = {
                    navController.navigate(Routes.parentDashboard(childId)) {
                        popUpTo(Routes.PARENT_GATE) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.PARENT_DASHBOARD,
            arguments = listOf(navArgument("childId") { type = NavType.StringType })
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val parentSession = entryPoint.parentSession()
            val authorized = rememberSessionAuthorized(parentSession)

            // The dashboard is a parent surface: without a live session it must not render,
            // even if a stale back-stack entry points here.
            LaunchedEffect(authorized) {
                if (!authorized) {
                    navController.navigate(Routes.PARENT_AUTH) {
                        popUpTo(Routes.PARENT_DASHBOARD) { inclusive = true }
                    }
                }
            }
            // Leaving the dashboard ends the caregiver session immediately;
            // the TTL is a backstop, not the primary lock.
            CloseParentSessionOnLeave(parentSession)
            if (authorized) {
                ParentDashboardScreen(
                    childId = childId,
                    onBack = {
                        parentSession.revoke()
                        navController.popBackStack()
                    }
                )
            }
        }

        // ─── Mini-Game Routes ───

        composable(
            route = MiniGameRoutes.REWARD_HUB,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            RewardHubScreen(
                childId = childId,
                rewardBreakId = breakId,
                onPlayCatCafe = { durationMillis ->
                    navController.navigate(MiniGameRoutes.catCafe(childId, breakId, durationMillis))
                },
                onPlayParkour = { durationMillis ->
                    navController.navigate(MiniGameRoutes.parkour(childId, breakId, durationMillis))
                },
                onPlayKittenMatch = { durationMillis ->
                    navController.navigate(MiniGameRoutes.kittenMatch(childId, breakId, durationMillis))
                },
                onPlayTarsier = { durationMillis ->
                    navController.navigate(MiniGameRoutes.tarsierCanopy(childId, breakId, durationMillis))
                },
                onPlaySourceGame = { gameSlug, durationMillis ->
                    navController.navigate(MiniGameRoutes.sourceWebGame(childId, breakId, durationMillis, gameSlug))
                },
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = MiniGameRoutes.SOURCE_LIBRARY,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            MiniGameLibraryScreen(
                childId = childId,
                rewardBreakId = breakId,
                onPlay = { gameSlug, durationMillis ->
                    navController.navigate(MiniGameRoutes.sourceWebGame(childId, breakId, durationMillis, gameSlug))
                },
                onPlayCatCafe = { durationMillis ->
                    navController.navigate(MiniGameRoutes.catCafe(childId, breakId, durationMillis))
                },
                onPlayParkour = { durationMillis ->
                    navController.navigate(MiniGameRoutes.parkour(childId, breakId, durationMillis))
                },
                onPlayKittenMatch = { durationMillis ->
                    navController.navigate(MiniGameRoutes.kittenMatch(childId, breakId, durationMillis))
                },
                onPlayTarsier = { durationMillis ->
                    navController.navigate(MiniGameRoutes.tarsierCanopy(childId, breakId, durationMillis))
                },
                onBack = { navController.popBackStack() },
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = MiniGameRoutes.TARSIER_CANOPY,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
                navArgument("durationMillis") { type = NavType.LongType },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            val routeDuration = backStackEntry.arguments?.getLong("durationMillis") ?: return@composable
            val sessionViewModel: RewardBreakViewModel = hiltViewModel(backStackEntry)
            val scope = rememberCoroutineScope()
            RewardBreakRouteGuard(
                childId = childId,
                rewardBreakId = breakId,
                viewModel = sessionViewModel,
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) { popUpTo(0) { inclusive = true } }
                },
            ) { remainingMillis ->
                TarsierCanopyScreen(
                    childId = childId,
                    rewardBreakId = breakId,
                    durationMillis = minOf(routeDuration, remainingMillis),
                    onExit = { result: TarsierResult ->
                        scope.launch {
                            sessionViewModel.saveResult(
                                MiniGameResult(
                                    rewardBreakId = result.rewardBreakId,
                                    gameId = TARSIER_CANOPY_GAME_ID,
                                    childId = result.childId,
                                    startedAtEpochMillis = result.startedAtEpochMillis,
                                    endedAtEpochMillis = result.endedAtEpochMillis,
                                    roundsCompleted = result.roundsCompleted,
                                    correctOrders = result.firefliesCollected,
                                    pawTokensEarned = result.pawTokensEarned,
                                    collectibleId = result.collectibleId,
                                )
                            )
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.childHome(childId)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }
        }

        composable(
            route = MiniGameRoutes.SOURCE_WEB_GAME,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
                navArgument("durationMillis") { type = NavType.LongType },
                navArgument("gameSlug") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            val routeDuration = backStackEntry.arguments?.getLong("durationMillis") ?: return@composable
            val gameSlug = backStackEntry.arguments?.getString("gameSlug") ?: return@composable
            val sessionViewModel: RewardBreakViewModel = hiltViewModel(backStackEntry)
            val scope = rememberCoroutineScope()
            RewardBreakRouteGuard(
                childId = childId,
                rewardBreakId = breakId,
                viewModel = sessionViewModel,
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            ) { remainingMillis ->
                MiniGameWebScreen(
                    childId = childId,
                    rewardBreakId = breakId,
                    gameSlug = gameSlug,
                    durationMillis = minOf(routeDuration, remainingMillis),
                    onExit = { result ->
                        scope.launch {
                            sessionViewModel.saveResult(result)
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.childHome(childId)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }

        composable(
            route = MiniGameRoutes.CAT_CAFE,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
                navArgument("durationMillis") { type = NavType.LongType },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            val routeDuration = backStackEntry.arguments?.getLong("durationMillis") ?: return@composable
            val sessionViewModel: RewardBreakViewModel = hiltViewModel(backStackEntry)
            val scope = rememberCoroutineScope()
            RewardBreakRouteGuard(
                childId = childId,
                rewardBreakId = breakId,
                viewModel = sessionViewModel,
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) { popUpTo(0) { inclusive = true } }
                },
            ) { remainingMillis ->
                CatCafeDashScreen(
                    childId = childId,
                    rewardBreakId = breakId,
                    durationMillis = minOf(routeDuration, remainingMillis),
                    onExit = { result: MiniGameResult ->
                        scope.launch {
                            sessionViewModel.saveResult(result)
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.childHome(childId)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }
        }

        composable(
            route = MiniGameRoutes.PARKOUR,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
                navArgument("durationMillis") { type = NavType.LongType },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            val routeDuration = backStackEntry.arguments?.getLong("durationMillis") ?: return@composable
            val sessionViewModel: RewardBreakViewModel = hiltViewModel(backStackEntry)
            val scope = rememberCoroutineScope()
            RewardBreakRouteGuard(
                childId = childId,
                rewardBreakId = breakId,
                viewModel = sessionViewModel,
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) { popUpTo(0) { inclusive = true } }
                },
            ) { remainingMillis ->
                PawprintParkourScreen(
                    childId = childId,
                    rewardBreakId = breakId,
                    durationMillis = minOf(routeDuration, remainingMillis),
                    onExit = { result: ParkourResult ->
                        scope.launch {
                            sessionViewModel.saveResult(
                                MiniGameResult(
                                    rewardBreakId = result.rewardBreakId,
                                    gameId = "pawprint-parkour",
                                    childId = result.childId,
                                    startedAtEpochMillis = result.startedAtEpochMillis,
                                    endedAtEpochMillis = result.endedAtEpochMillis,
                                    roundsCompleted = result.roundsCompleted,
                                    correctOrders = result.tokensCollected,
                                    pawTokensEarned = result.pawTokensEarned,
                                    collectibleId = result.collectibleId,
                                )
                            )
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.childHome(childId)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }
        }

        composable(
            route = MiniGameRoutes.KITTEN_MATCH,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("rewardBreakId") { type = NavType.StringType },
                navArgument("durationMillis") { type = NavType.LongType },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val breakId = backStackEntry.arguments?.getString("rewardBreakId") ?: return@composable
            val routeDuration = backStackEntry.arguments?.getLong("durationMillis") ?: return@composable
            val sessionViewModel: RewardBreakViewModel = hiltViewModel(backStackEntry)
            val scope = rememberCoroutineScope()
            RewardBreakRouteGuard(
                childId = childId,
                rewardBreakId = breakId,
                viewModel = sessionViewModel,
                onReturnToVillage = {
                    navController.navigate(Routes.childHome(childId)) { popUpTo(0) { inclusive = true } }
                },
            ) { remainingMillis ->
                KittenMatchScreen(
                    childId = childId,
                    rewardBreakId = breakId,
                    durationMillis = minOf(routeDuration, remainingMillis),
                    onExit = { result: MiniGameResult ->
                        scope.launch {
                            sessionViewModel.saveResult(result)
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.childHome(childId)) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }
        }

        composable(
            route = Routes.WILDLIFE_FIELD_GUIDE,
            arguments = listOf(
                navArgument("childId") { type = NavType.StringType },
                navArgument("badgeId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            )
        ) { backStackEntry ->
            val childId = backStackEntry.arguments?.getString("childId") ?: return@composable
            val badgeId = backStackEntry.arguments?.getString("badgeId")
            val badgeAwarder: BadgeAwarder = entryPoint.badgeAwarder()
            val videoWatchLedgerDao = entryPoint.videoWatchLedgerDao()
            WildlifeFieldGuideScreen(
                childId = childId,
                badgeAwarder = badgeAwarder,
                initialBadgeId = badgeId,
                loadAccreditedSeconds = {
                    videoWatchLedgerDao.getTotalAccreditedSeconds(childId)
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}

/**
 * Map a Playroom island/subject ID to a lesson ID.
 *
 * Returns null for unknown subjects — callers MUST handle null explicitly
 * (show an error state / refuse navigation). There is deliberately NO silent
 * fallback to English: an unknown subject must never open an unrelated lesson.
 *
 * GMRC (Kindness island) now maps to REAL GMRC content converted from the
 * DepEd Matatag SLM source (tools/convert_slm_to_pack.py) — previously it
 * routed to an Araling Panlipunan lesson because no playable GMRC content
 * existed. The heritage island keeps the legacy AP lesson.
 */
internal fun lessonIdForSubject(subject: String): String? = when (subject) {
    "english" -> "english-g3-m01-d01"
    "filipino" -> "filipino-g3-m01-d01"
    "mathematics" -> "mathematics-g3-m01-d01"
    "science" -> "science-g3-m01-d01"
    "araling-panlipunan", "philippine-history", "heritage-harbor" ->
        "araling-panlipunan-g3-m01-d01"
    "makabansa" -> "makabansa-g3-q1-w01-d01"
    "gmrc" -> "gmrc-g3-q1-w01-d01"
    else -> null
}
