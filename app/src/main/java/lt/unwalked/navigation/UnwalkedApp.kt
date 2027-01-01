package lt.unwalked.navigation

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import java.time.DayOfWeek
import java.time.ZoneId
import kotlin.reflect.KClass
import lt.unwalked.AppContainer
import lt.unwalked.core.error.launchCatching
import lt.unwalked.core.ui.components.LocalBottomBar
import lt.unwalked.core.ui.components.isLandscape
import lt.unwalked.core.ui.map.HeatMap
import lt.unwalked.core.ui.map.MapMarker
import lt.unwalked.core.ui.map.MapPlace
import lt.unwalked.core.ui.map.MapStop
import lt.unwalked.core.ui.map.mapPicture
import lt.unwalked.core.ui.motion.Motion
import lt.unwalked.core.ui.share.shareCardJpeg
import lt.unwalked.core.ui.theme.BackdropHolder
import lt.unwalked.core.ui.theme.LocalBackdrop
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glass
import lt.unwalked.data.history.Cells
import lt.unwalked.data.history.SampleWalks
import lt.unwalked.data.local.GuessedVisitEntity
import lt.unwalked.domain.recommendation.CandidateCells
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.recommendation.HabitualPoint
import lt.unwalked.domain.recommendation.Recommendation
import lt.unwalked.domain.recommendation.RecommendationEngine
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RoutePlanner
import lt.unwalked.domain.route.RoutePreference
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.stats.Periods
import lt.unwalked.domain.stats.StatsCalculator
import lt.unwalked.domain.stats.WalkFilter
import lt.unwalked.feature.auth.AuthMode
import lt.unwalked.feature.auth.AuthScreen
import lt.unwalked.feature.auth.AuthViewModel
import lt.unwalked.feature.discover.DiscoverActions
import lt.unwalked.feature.discover.DiscoverContent
import lt.unwalked.feature.discover.DiscoverViewModel
import lt.unwalked.feature.discover.PlacePreviewScreen
import lt.unwalked.feature.interests.InterestsScreen
import lt.unwalked.feature.intro.IntroActions
import lt.unwalked.feature.intro.IntroScreen
import lt.unwalked.feature.map.KeepRecordingDialog
import lt.unwalked.feature.map.MapActions
import lt.unwalked.feature.map.MapScreen
import lt.unwalked.feature.map.MapViewModel
import lt.unwalked.feature.privacy.PRIVACY_POLICY_URL
import lt.unwalked.feature.privacy.PrivacyActions
import lt.unwalked.feature.privacy.PrivacyScreen
import lt.unwalked.feature.privacy.PrivacyViewModel
import lt.unwalked.feature.stats.SharePicture
import lt.unwalked.feature.stats.ShareState
import lt.unwalked.feature.stats.ShareViewModel
import lt.unwalked.feature.stats.StatsScreen
import lt.unwalked.feature.stats.StatsShare
import lt.unwalked.feature.stats.StatsViewModel
import lt.unwalked.feature.stats.WalksScreen
import lt.unwalked.feature.stats.WalksViewModel
import lt.unwalked.feature.study.StudyScreen
import lt.unwalked.feature.study.VisitQuestion
import lt.unwalked.feature.walk.RoutePreviewScreen
import lt.unwalked.feature.walk.RouteRequest
import lt.unwalked.feature.walk.RouteViewModel
import lt.unwalked.feature.walk.WalkActions
import lt.unwalked.feature.walk.WalkScreen
import lt.unwalked.feature.walk.WalkViewModel
import lt.unwalked.tracking.CurrentPosition
import lt.unwalked.tracking.LocationService
import lt.unwalked.tracking.Permissions
import lt.unwalked.tracking.StartingPoint

@Composable
fun UnwalkedApp(container: AppContainer) {
    val session by container.auth.session.collectAsStateWithLifecycle()
    val guest by container.guest.collectAsStateWithLifecycle()
    val choosingAccount by container.choosingAccount.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        container.errors.messages.collect { message ->
            val result = snackbars.showSnackbar(message.text, message.actionLabel, duration = if (message.onAction != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) message.onAction?.invoke()
        }
    }
    LaunchedEffect(Unit) {
        container.errors.signOuts.collect { container.auth.signOut() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbars) },
        containerColor = Palette.Background,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Crossfade(session == null && (!guest || choosingAccount), label = "session") { signedOut -> if (signedOut) AuthFlow(container) else key(container.account) { MainFlow(container) } }
        }
    }
}

@Composable
private fun AuthFlow(container: AppContainer) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = SignIn, enterTransition = Motion.enter, exitTransition = Motion.exit, popEnterTransition = Motion.popEnter, popExitTransition = Motion.popExit) {
        composable<SignIn> {
            val uri = LocalUriHandler.current
            val context = LocalContext.current
            val guest by container.guest.collectAsStateWithLifecycle()
            BackHandler(guest) { container.continueAsGuest() }
            val vm = rememberViewModel { AuthViewModel(AuthMode.SignIn, container.auth, container.errors) }
            val state by vm.state.collectAsStateWithLifecycle()
            AuthScreen(state, vm::onEmail, vm::onPassword, vm::onConfirmation, vm::submit, onSwitchMode = { nav.navigate(Register) }, onGuest = container::continueAsGuest, onPrivacyPolicy = { runCatching { uri.openUri(PRIVACY_POLICY_URL) } }, onTheme = container::useDark, onGoogle = container.googleSignIn?.let { google -> { vm.signInWithGoogle { google.choose(context) } } })
        }
        composable<Register> {
            val uri = LocalUriHandler.current
            val context = LocalContext.current
            val vm = rememberViewModel { AuthViewModel(AuthMode.Register, container.auth, container.errors) }
            val state by vm.state.collectAsStateWithLifecycle()
            AuthScreen(state, vm::onEmail, vm::onPassword, vm::onConfirmation, vm::submit, onSwitchMode = { nav.back() }, onPrivacyPolicy = { runCatching { uri.openUri(PRIVACY_POLICY_URL) } }, onTheme = container::useDark, onGoogle = container.googleSignIn?.let { google -> { vm.signInWithGoogle { google.choose(context) } } })
        }
    }
}

private data class Tab(val route: Any, val type: KClass<*>, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(MapHome, MapHome::class, "Map", SoftIcons.Map),
    Tab(Stats, Stats::class, "Stats", SoftIcons.Stats),
    Tab(Walk, Walk::class, "Walk", SoftIcons.Walk),
)

@Composable
private fun MainFlow(container: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val calculator = remember { StatsCalculator(childrenPerArea = 343, gazetteer = { container.gazetteer }, nearby = Cells::nearby) }
    val start = remember { if (container.preferences.interestsAsked) MapHome else Intro }
    val discover = rememberDiscover(container)

    val showTabs = destination != null && !destination.hasRoute(Interests::class) && !destination.hasRoute(Intro::class)
    val landscape = isLandscape()
    val isSelected = { tab: Tab ->
        destination?.hasRoute(tab.type) == true ||
            (tab.type == MapHome::class && destination?.hasRoute(Privacy::class) == true) ||
            (tab.type == Stats::class && (destination?.hasRoute(WalksPreview::class) == true || (destination?.hasRoute(PlacePreview::class) == true && entry?.toRoute<PlacePreview>()?.fromStats == true))) ||
            (tab.type == Walk::class && destination?.hasRoute(RoutePreview::class) == true)
    }
    val backdrop = remember { BackdropHolder() }
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Scaffold(
            containerColor = Palette.Background,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (!showTabs || landscape) return@Scaffold
                NavigationBar(
                    containerColor = Color.Transparent,
                    windowInsets = WindowInsets(0),
                    modifier = Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).height(72.dp).glass(MaterialTheme.shapes.extraLarge),
                ) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = isSelected(tab),
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent, selectedIconColor = Palette.Accent, selectedTextColor = Palette.Accent, unselectedIconColor = Palette.Muted, unselectedTextColor = Palette.Muted),
                        )
                    }
                }
            },
        ) { padding ->
            CompositionLocalProvider(LocalBottomBar provides padding.calculateBottomPadding()) {
                Row(Modifier.consumeWindowInsets(padding)) {
                    if (showTabs && landscape) {
                        NavigationRail(containerColor = Palette.Panel, modifier = Modifier.fillMaxHeight().displayCutoutPadding()) {
                            Spacer(Modifier.weight(1f))
                            tabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = isSelected(tab),
                                    onClick = { nav.switchTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = null) },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(indicatorColor = Palette.AccentDeep),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    NavHost(
                        nav,
                        startDestination = start,
                        modifier = Modifier.weight(1f),
                        enterTransition = Motion.enter,
                        exitTransition = Motion.exit,
                        popEnterTransition = Motion.popEnter,
                        popExitTransition = Motion.popExit,
                    ) {
                        composable<MapHome> { MapRoute(container, nav, calculator, discover) }
                        composable<Intro> { IntroRoute(container, nav) }
                        composable<Interests> {
                            val interests by container.preferences.interests.collectAsStateWithLifecycle()
                            InterestsScreen(
                                interests,
                                onSave = {
                                    container.preferences.setInterests(it)
                                    nav.back()
                                },
                                onSkip = {
                                    container.preferences.skipInterests()
                                    nav.back()
                                },
                                onTheme = container::useDark,
                            )
                        }
                        composable<Stats> {
                            val vm = rememberViewModel { StatsViewModel(container.history, calculator, container.preferences, container.places, container.h3) }
                            val state by vm.state.collectAsStateWithLifecycle()
                            val context = LocalContext.current
                            val density = LocalDensity.current.density
                            val palette = LocalPalette.current
                            val dark = palette.isDark
                            val shareVm = rememberViewModel { ShareViewModel(container.shares, container.errors) }
                            val shareState by shareVm.state.collectAsStateWithLifecycle()
                            val session by container.auth.session.collectAsStateWithLifecycle()
                            LaunchedEffect(shareState) {
                                val published = shareState as? ShareState.Published ?: return@LaunchedEffect
                                shareVm.close()
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${published.name} ${published.url}")
                                runCatching { context.startActivity(Intent.createChooser(send, "Share your stats")) }
                            }
                            StatsScreen(
                                state,
                                vm::select,
                                onOpenMap = { nav.switchTab(MapHome) },
                                onOpenCity = { city ->
                                    container.mapFocus.value = LatLon(city.lat, city.lon)
                                    nav.switchTab(MapHome)
                                },
                                onOpenPlace = { place -> nav.navigate(PlacePreview(place.id, place.name, place.category, visits(place.visits), place.lat, place.lon, fromStats = true)) },
                                onOpenWalks = { title, filter -> nav.navigate(WalksPreview(title, state.range?.title.orEmpty(), filter.from, filter.to, filter.weekday?.value ?: 0, filter.hours?.first ?: -1)) },
                                areaPicture = { frame, size -> mapPicture(context, frame, size.width, size.height, density, dark) },
                                share = StatsShare(
                                    shareState,
                                    signedIn = session != null,
                                    onOpen = {
                                        val cards = state.shares
                                        shareVm.open(cards.size) { page -> cards[page].let { card -> shareCardJpeg(context, card, palette)?.let { SharePicture(card.achievement, it) } } }
                                    },
                                    onPage = shareVm::show,
                                    onPublish = shareVm::publish,
                                    onClose = shareVm::close,
                                    onSignIn = {
                                        shareVm.close()
                                        container.choosingAccount.value = true
                                    },
                                ),
                            )
                        }
                        composable<WalksPreview> { backStack ->
                            val args = backStack.toRoute<WalksPreview>()
                            val filter = WalkFilter(args.from, args.to, args.weekday.takeIf { it > 0 }?.let(DayOfWeek::of), WalkFilter.dayParts.firstOrNull { it.first == args.firstHour })
                            val vm = rememberViewModel { WalksViewModel(container.history, calculator, filter) }
                            val state by vm.state.collectAsStateWithLifecycle()
                            WalksScreen(args.title, args.period, state, onBack = { nav.back() }, onChoose = vm::choose) { modifier, covered ->
                                HeatMap(
                                    container.h3,
                                    emptyList(),
                                    modifier,
                                    streaks = state.streaks,
                                    fitToStreaks = true,
                                    coveredBottom = covered,
                                    coveredTop = if (landscape) SIDE_OVERLAY_TOP else OVERLAY_TOP,
                                    walkedStreets = { shown -> if (state.alone == null) container.chosenStreets.lines(shown) else emptyList() },
                                )
                            }
                        }
                        composable<Walk> {
                            val vm = rememberViewModel { WalkViewModel(container.preferences.usualWalkKm) }
                            val state by vm.state.collectAsStateWithLifecycle()
                            WalkScreen(
                                state,
                                WalkActions(
                                    onLength = vm::onLength,
                                    onShape = vm::onShape,
                                    onPreference = vm::onPreference,
                                    onBuild = { vm.request().let { nav.navigate(RoutePreview(it.kilometres, it.shape.name, it.preference.name)) } },
                                ),
                            )
                        }
                        composable<RoutePreview> { backStack ->
                            val args = backStack.toRoute<RoutePreview>()
                            val destination = if (args.toLat.isNaN()) null else LatLon(args.toLat, args.toLon)
                            val request = RouteRequest(args.kilometres, RouteShape.valueOf(args.shape), RoutePreference.valueOf(args.preference), destination)
                            val appContext = LocalContext.current.applicationContext
                            val vm = rememberViewModel {
                                RouteViewModel(request, container.history, { CurrentPosition(appContext, container.history::lastKnownPosition).get() ?: StartingPoint(appContext).country()?.let { HabitualPoint(it.lat, it.lon) } }, container.routes, container.places, RoutePlanner(), container.h3, container.errors, { container.preferences.interests.value })
                            }
                            val state by vm.state.collectAsStateWithLifecycle()
                            val cells by container.history.cells.collectAsStateWithLifecycle(emptyList())
                            val streaks by container.shownStreaks.collectAsStateWithLifecycle()
                            RoutePreviewScreen(
                                state,
                                onBack = { nav.back() },
                                onChange = { nav.back() },
                                onStart = { route ->
                                    container.activeWalk.value = route
                                    nav.switchTab(MapHome)
                                },
                                onRetry = vm::build,
                                onAccept = vm::accept,
                                map = { modifier, route, selected, onSelect ->
                                    HeatMap(
                                        container.h3,
                                        cells.map { lt.unwalked.core.ui.map.HeatCell(it.h3, it.passes) },
                                        modifier,
                                        streaks = streaks,
                                        route = route?.path.orEmpty(),
                                        position = route?.path?.firstOrNull()?.let { MapMarker(it.lat, it.lon) },
                                        fitToRoute = true,
                                        dimTrail = true,
                                        coveredBottom = if (landscape) 0f else ROUTE_SHEET_SHARE,
                                        coveredTop = if (landscape) 0.dp else OVERLAY_TOP,
                                        walkedStreets = container.walkedStreets::lines,
                                        showLoading = false,
                                        places = route?.places?.map { MapPlace(it.id, it.lat, it.lon, CategoryGroup.of(it.category)) }.orEmpty(),
                                        selectedPlace = selected,
                                        focusSelected = true,
                                        onPlaceClick = onSelect,
                                    )
                                },
                                photo = { place -> container.photos.thumbnail(place.id, place.lat, place.lon, place.name) },
                            )
                        }
                        composable<PlacePreview> { backStack ->
                            val args = backStack.toRoute<PlacePreview>()
                            val cells by container.history.cells.collectAsStateWithLifecycle(emptyList())
                            val streaks by container.shownStreaks.collectAsStateWithLifecycle()
                            PlacePreviewScreen(
                                id = args.id,
                                name = args.name,
                                category = args.category,
                                reason = args.reason,
                                photo = { container.photos.thumbnail(args.id, args.lat, args.lon, args.name) },
                                onBack = { nav.back() },
                                origin = if (args.fromStats) "Stats" else "Places",
                                onRoute = {
                                    if (!args.fromStats) discover.routed()
                                    nav.navigate(RoutePreview(0.0, RouteShape.OneWay.name, RoutePreference.Places.name, args.lat, args.lon))
                                },
                            ) { modifier ->
                                HeatMap(
                                    container.h3,
                                    cells.map { lt.unwalked.core.ui.map.HeatCell(it.h3, it.passes) },
                                    modifier,
                                    streaks = streaks,
                                    marker = MapMarker(args.lat, args.lon, args.name),
                                    coveredTop = OVERLAY_TOP,
                                    walkedStreets = container.walkedStreets::lines,
                                    showLoading = false,
                                )
                            }
                        }
                        composable<HelpStudy> {
                            val visits by container.feedback.guessedVisits.collectAsStateWithLifecycle(emptyList())
                            StudyScreen(
                                visits,
                                onBack = { nav.back() },
                                onAnswer = { id, wasThere, rating -> container.background.launchCatching(container.errors) { container.feedback.answer(id, wasThere, rating) } },
                            )
                        }
                        composable<Privacy> {
                            val uri = LocalUriHandler.current
                            val context = LocalContext.current
                            val interests by container.preferences.interests.collectAsStateWithLifecycle()
                            val theme by container.theme.theme.collectAsStateWithLifecycle()
                            val vm = rememberViewModel {
                                PrivacyViewModel(container.preferences, container.history, container.auth, container.database.feedbackOutbox(), container.database.hiddenPlaces(), container.errors, { LocationService.stop(context) }, SampleWalks(container.routes), container::forgetDerived, { container.dataVersion.value++ }, { container.activeWalk.value = null }, StartingPoint(context.applicationContext)::guess, { LocationService.discard(context) }, { SystemState.restart(context, "All location history was deleted.") }, theme = { container.theme.theme.value }, removeLink = container.shares::delete)
                            }
                            val state by vm.state.collectAsStateWithLifecycle()
                            val guessed by container.feedback.guessedVisits.collectAsStateWithLifecycle(emptyList())
                            val locationAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                                if (Permissions.hasLocation(context)) {
                                    container.preferences.setRecording(true)
                                    LocationService.start(context)
                                } else {
                                    container.errors.info("Location is off for Unwalked, so walks cannot be recorded.")
                                }
                            }
                            val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                                uri?.let { target -> context.contentResolver.openOutputStream(target)?.let(vm::export) }
                            }
                            val timeline = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                uri?.let { source -> context.contentResolver.openInputStream(source)?.let(vm::importGoogleTimeline) }
                            }
                            PrivacyScreen(
                                state,
                                online = SystemState.online(context),
                                actions = PrivacyActions(
                                    onBack = { nav.back() },
                                    onStudyConsent = vm::setStudyConsent,
                                    onRecording = { on ->
                                        when {
                                            !on -> vm.stopRecordingWalks()

                                            Permissions.hasLocation(context) -> {
                                                container.preferences.setRecording(true)
                                                LocationService.start(context)
                                            }

                                            else -> locationAccess.launch(Permissions.foreground)
                                        }
                                    },
                                    onRetention = vm::setRetention,
                                    onExport = { exporter.launch("unwalked-export.json") },
                                    onImportTimeline = { timeline.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                                    onOpenLocationSettings = { runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } },
                                    onDelete = vm::deleteAll,
                                    onCancelTask = vm::cancelTask,
                                    onSample = vm::loadSample,
                                    onSignIn = { container.choosingAccount.value = true },
                                    onSignOut = vm::signOut,
                                    onDeleteAccount = vm::deleteAccount,
                                    onDeleteLink = vm::deleteLink,
                                    onPrivacyPolicy = { runCatching { uri.openUri(PRIVACY_POLICY_URL) } },
                                    onInterests = { nav.navigate(Interests) },
                                    onStudy = { nav.navigate(HelpStudy) },
                                    unanswered = guessed.count { it.answer == null },
                                    theme = theme,
                                    onTheme = container.theme::setTheme,
                                    interests = interests.joinToString { it.label },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroRoute(container: AppContainer, nav: NavHostController) {
    val context = LocalContext.current
    var answered by rememberSaveable { mutableStateOf(false) }
    var hasLocation by remember { mutableStateOf(Permissions.hasLocation(context)) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasLocation = Permissions.hasLocation(context)
        answered = true
    }
    val open = {
        nav.navigate(MapHome) {
            popUpTo<Intro> { inclusive = true }
            launchSingleTop = true
        }
    }
    IntroScreen(
        hasLocation,
        IntroActions(
            onAllowLocation = { permissions.launch(Permissions.foreground) },
            onDone = { interests, kilometres ->
                container.preferences.setInterests(interests)
                container.preferences.setUsualWalkKm(kilometres)
                open()
            },
            onSkip = {
                container.preferences.skipInterests()
                open()
            },
            onTheme = container::useDark,
        ),
        answered,
    )
}

@Composable
private fun MapRoute(container: AppContainer, nav: NavHostController, calculator: StatsCalculator, discover: DiscoverViewModel) {
    val context = LocalContext.current
    val vm = rememberViewModel {
        MapViewModel(container.history, container.preferences, container.activeWalk, { SystemState.batterySaver(context) }, calculator, container.routes, container.errors)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val suggestions by discover.state.collectAsStateWithLifecycle()
    val asking by container.askVisit.collectAsStateWithLifecycle()
    val recording by container.preferences.recording.collectAsStateWithLifecycle()
    val startAt by produceState<LatLon?>(null, state.loading, state.hasHistory, recording) {
        if (!state.loading && !state.hasHistory) value = StartingPoint(context.applicationContext).guess()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val here by produceState<MapMarker?>(null, recording, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!Permissions.hasLocation(context)) value = null
            CurrentPosition(context.applicationContext, container.history::lastKnownPosition).updates().collect { value = MapMarker(it.lat, it.lon) }
        }
    }
    LaunchedEffect(here) { here?.let { vm.onPosition(LatLon(it.lat, it.lon)) } }
    asking?.let { id -> AskVisit(container, id) }
    val suggested = (suggestions.content as? DiscoverContent.Ready)?.items.orEmpty()
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Permissions.hasLocation(context)) {
            vm.startRecording()
            LocationService.start(context)
        } else {
            container.errors.info("Location is off for Unwalked, so walks cannot be recorded.")
        }
    }
    LaunchedEffect(recording) {
        if (recording && Permissions.hasLocation(context)) LocationService.start(context)
    }
    val alwaysAsked by container.preferences.alwaysAsked.collectAsStateWithLifecycle()
    val always = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (recording && !alwaysAsked && Permissions.hasLocation(context) && !Permissions.hasAlways(context)) {
        KeepRecordingDialog(
            onContinue = {
                container.preferences.setAlwaysAsked(true)
                always.launch(Permissions.ALWAYS)
            },
            onLater = { container.preferences.setAlwaysAsked(true) },
        )
    }
    val focus by container.mapFocus.collectAsStateWithLifecycle()
    LaunchedEffect(state.streaks) {
        container.shownStreaks.value = state.streaks
    }
    LaunchedEffect(state.period) {
        container.shownSince.value = Periods.range(state.period, System.currentTimeMillis(), ZoneId.systemDefault(), null).start
    }
    MapScreen(
        state,
        MapActions(
            onProfile = { nav.navigate(Privacy) },
            onPeriod = vm::selectPeriod,
            onFindNew = vm::findSomethingNew,
            onStartRecording = { permissions.launch(Permissions.foreground) },
            onFixRecording = { batterySaver -> if (batterySaver) SystemState.openBatterySaver(context) else SystemState.openLocationSettings(context) },
            onLater = vm::snoozeReminder,
            onEndWalk = vm::endWalk,
            onSkipStop = vm::skipStop,
        ),
        suggestions,
        DiscoverActions(
            onQuery = discover::onQuery,
            onTab = discover::onTab,
            onGroup = discover::onGroup,
            onOrder = discover::onOrder,
            onNotNow = discover::notNow,
            onOpen = { item -> nav.openPlace(discover, item) },
            photo = { item -> container.photos.thumbnail(item.place.id, item.place.lat, item.place.lon, item.place.name) },
            photoCredit = true,
            onUndo = discover::undoHide,
            onUndoTimeout = discover::dismissUndo,
            onRetry = discover::retry,
            onWiden = discover::widen,
        ),
    ) { modifier ->
        HeatMap(
            container.h3,
            state.cells,
            modifier,
            streaks = state.streaks,
            route = state.leg?.path.orEmpty(),
            later = state.leg?.later.orEmpty(),
            stops = state.walk?.takeIf { state.leg != null }?.let { walk -> walk.stops.mapIndexed { i, stop -> MapStop(stop.lat, stop.lon, i + 1) }.drop(walk.reached) }.orEmpty(),
            walking = state.walk != null,
            fitKey = state.leg?.number,
            position = here ?: state.walk?.path?.firstOrNull()?.let { MapMarker(it.lat, it.lon) },
            fitToRoute = state.walk != null,
            coveredBottom = if (isLandscape()) 0f else HOME_SHEET_SHARE,
            coveredTop = if (isLandscape()) 0.dp else HOME_OVERLAY_TOP,
            walkedStreets = container.walkedStreets::lines,
            places = if (state.walk == null) suggested.map { MapPlace(it.place.id, it.place.lat, it.place.lon, it.categoryGroup) } else emptyList(),
            revealPlaces = true,
            fitToPlaces = suggestions.query.isNotBlank(),
            startAt = startAt,
            cities = state.cities,
            focus = focus,
            onFocused = { container.mapFocus.value = null },
            onPlaceClick = { id -> suggested.firstOrNull { it.place.id == id }?.let { nav.openPlace(discover, it) } },
        )
    }
}

@Composable
private fun rememberDiscover(container: AppContainer): DiscoverViewModel {
    val appContext = LocalContext.current.applicationContext
    return rememberViewModel(key = "discover${container.account.suffix}") {
        DiscoverViewModel(
            container.history,
            container.places,
            container.database.hiddenPlaces(),
            container.feedback,
            CandidateCells(container.h3, Cells.NEAR_QUERY_RESOLUTION),
            RecommendationEngine(),
            container.errors,
            since = { container.shownSince.value },
            novelty = container.history,
            checkVisits = { container.feedback.checkVisits(container.history.stays()) },
            position = CurrentPosition(appContext, container.history::lastKnownPosition)::get,
            roughPosition = CurrentPosition(appContext, container.history::lastKnownPosition)::quick,
            interests = container.preferences.interests,
            sinceChanges = container.shownSince,
            dataChanges = container.dataVersion,
        )
    }
}

private fun visits(count: Int) = if (count == 1) "1 visit" else "$count visits"

private fun NavHostController.openPlace(discover: DiscoverViewModel, item: Recommendation) {
    discover.go(item)
    navigate(PlacePreview(item.place.id, item.place.name, item.place.category, item.reason, item.place.lat, item.place.lon))
}

internal fun NavHostController.back() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) popBackStack()
}

internal fun NavHostController.switchTab(route: Any) {
    navigate(route) {
        popUpTo<MapHome>()
        launchSingleTop = true
    }
}

private const val ROUTE_SHEET_SHARE = 0.42f
private const val HOME_SHEET_SHARE = 0.4f
private val OVERLAY_TOP = 112.dp
private val SIDE_OVERLAY_TOP = 80.dp
private val HOME_OVERLAY_TOP = 112.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AskVisit(container: AppContainer, placeId: Long) {
    val visit by produceState<GuessedVisitEntity?>(null, placeId) { value = container.feedback.guessedVisit(placeId) }
    val done = { container.askVisit.value = null }
    val shown = visit ?: return
    if (shown.answer != null) {
        LaunchedEffect(placeId) { done() }
        return
    }
    ModalBottomSheet(onDismissRequest = done, containerColor = Palette.Panel) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("askVisit"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(shown.name, style = MaterialTheme.typography.titleLarge)
            VisitQuestion { wasThere, rating ->
                container.background.launchCatching(container.errors) { container.feedback.answer(placeId, wasThere, rating) }
                done()
            }
            Text("All answers: Profile, then Help my study", style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
        }
    }
}
