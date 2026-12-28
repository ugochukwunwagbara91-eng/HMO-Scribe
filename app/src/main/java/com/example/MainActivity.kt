package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.TariffItemEntity
import com.example.ui.navigation.Routes
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.ClaimsLedgerScreen
import com.example.ui.screens.ConfirmReadingScreen
import com.example.ui.screens.HmoListScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ReportPreviewScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TariffUploadScreen
import com.example.ui.screens.VisitLogScreen
import com.example.ui.theme.HmoScribeTheme
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            HmoScribeTheme(darkTheme = settings.darkMode) {
                HmoScribeRoot(vm)
            }
        }
    }
}

@Composable
private fun HmoScribeRoot(vm: MainViewModel) {
    val isUnlocked by vm.isUnlocked.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    if (!isUnlocked) {
        PinLockScreen(
            isPinAlreadySet = settings.isPinSet,
            onPinSetupComplete = { vm.setupPin(it) },
            onVerifyPin = { vm.verifyPin(it) }
        )
        return
    }

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearMessage()
        }
    }

    val hmos by vm.hmos.collectAsStateWithLifecycle()
    val tariffs by vm.tariffs.collectAsStateWithLifecycle()
    val encounters by vm.encounters.collectAsStateWithLifecycle()
    val claims by vm.claims.collectAsStateWithLifecycle()
    val claimsSummary by vm.claimsSummary.collectAsStateWithLifecycle()
    val corrections by vm.corrections.collectAsStateWithLifecycle()
    val profiles by vm.handwritingProfiles.collectAsStateWithLifecycle()
    val pages by vm.capturedPages.collectAsStateWithLifecycle()
    val selectedProfile by vm.selectedProfile.collectAsStateWithLifecycle()
    val selectedHmo by vm.selectedHmoHint.collectAsStateWithLifecycle()
    val manualNote by vm.manualNoteInput.collectAsStateWithLifecycle()
    val interpState by vm.interpretationState.collectAsStateWithLifecycle()
    val apiTestStatus by vm.apiTestStatus.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val searchEncounters by vm.searchEncounters.collectAsStateWithLifecycle()
    val searchClaims by vm.searchClaims.collectAsStateWithLifecycle()
    val searchTariffs by vm.searchTariffs.collectAsStateWithLifecycle()

    val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.VISITS, Routes.CLAIMS, Routes.TARIFFS)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = { navController.navigate(Routes.HOME) { launchSingleTop = true; popUpTo(Routes.HOME) } },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                        label = { Text("Home") },
                        modifier = Modifier.testTag("nav_home")
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { navController.navigate(Routes.CAMERA) { launchSingleTop = true } },
                        icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = "Scan") },
                        label = { Text("Scan") },
                        modifier = Modifier.testTag("nav_scan")
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.VISITS,
                        onClick = { navController.navigate(Routes.VISITS) { launchSingleTop = true; popUpTo(Routes.HOME) } },
                        icon = { Icon(Icons.Rounded.ReceiptLong, contentDescription = "Visits") },
                        label = { Text("Visits") },
                        modifier = Modifier.testTag("nav_visits")
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.CLAIMS,
                        onClick = { navController.navigate(Routes.CLAIMS) { launchSingleTop = true; popUpTo(Routes.HOME) } },
                        icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = "Claims") },
                        label = { Text("Claims") },
                        modifier = Modifier.testTag("nav_claims")
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.TARIFFS,
                        onClick = { navController.navigate(Routes.TARIFFS) { launchSingleTop = true; popUpTo(Routes.HOME) } },
                        icon = { Icon(Icons.Rounded.UploadFile, contentDescription = "Tariffs") },
                        label = { Text("Tariffs") },
                        modifier = Modifier.testTag("nav_tariffs")
                    )
                }
            }
        }
    ) { padding ->
        NavHost(navController = navController, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeDashboardScreen(
                    settings = settings,
                    summary = claimsSummary,
                    recentEncounters = encounters,
                    onNewScan = { vm.resetInterpretationState(); navController.navigate(Routes.CAMERA) },
                    onManualEncounter = { vm.createBlankEncounter { id -> navController.navigate(Routes.confirm(id)) } },
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenTariffs = { navController.navigate(Routes.TARIFFS) },
                    onOpenHmos = { navController.navigate(Routes.HMOS) },
                    onOpenClaims = { navController.navigate(Routes.CLAIMS) },
                    onOpenVisits = { navController.navigate(Routes.VISITS) },
                    onOpenEncounter = { enc ->
                        if (enc.status == "REPORTED") navController.navigate(Routes.report(enc.id))
                        else navController.navigate(Routes.confirm(enc.id))
                    },
                    onLockApp = { vm.lockApp() },
                    contentPadding = padding
                )
            }

            composable(Routes.CAMERA) {
                CameraCaptureScreen(
                    pages = pages,
                    hmos = hmos,
                    profiles = profiles,
                    selectedProfile = selectedProfile,
                    selectedHmo = selectedHmo,
                    manualText = manualNote,
                    interpretationState = interpState,
                    onProfileChange = vm::setSelectedProfile,
                    onHmoChange = vm::setSelectedHmoHint,
                    onManualTextChange = vm::setManualNoteInput,
                    onCapturedFile = vm::addCapturedFile,
                    onImportGallery = vm::importGalleryUri,
                    onImportPdf = vm::importPdfUri,
                    onRotatePage = { vm.rotatePage(it) },
                    onCropPage = { vm.cropPageMargins(it) },
                    onEnhancePage = { vm.enhancePage(it) },
                    onRemovePage = vm::removePage,
                    onInterpretNow = vm::runInterpretation,
                    onResetError = vm::resetInterpretationState,
                    onInterpretedNavigate = { id ->
                        vm.resetInterpretationState()
                        navController.navigate(Routes.confirm(id)) {
                            popUpTo(Routes.CAMERA) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.CONFIRM,
                arguments = listOf(navArgument("encounterId") { type = NavType.LongType })
            ) { entry ->
                val encId = entry.arguments?.getLong("encounterId") ?: -1L
                val enc by remember(encId) { vm.observeEncounter(encId) }.collectAsStateWithLifecycle(initialValue = null)
                ConfirmReadingScreen(
                    encounter = enc,
                    onSaveFields = { e, f, learn -> vm.saveEncounterFieldConfirmation(e, f, learn) },
                    onGenerateReport = { id -> navController.navigate(Routes.report(id)) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.REPORT,
                arguments = listOf(navArgument("encounterId") { type = NavType.LongType })
            ) { entry ->
                val encId = entry.arguments?.getLong("encounterId") ?: -1L
                val enc by remember(encId) { vm.observeEncounter(encId) }.collectAsStateWithLifecycle(initialValue = null)
                var hmoTariffs by remember { mutableStateOf<List<TariffItemEntity>>(emptyList()) }
                LaunchedEffect(enc?.hmoName, tariffs) {
                    hmoTariffs = vm.getTariffsForHmo(enc?.hmoName.orEmpty())
                }
                ReportPreviewScreen(
                    encounter = enc,
                    settings = settings,
                    availableTariffs = hmoTariffs.ifEmpty { tariffs },
                    onSaveAndSync = { e, items, name, desig, pa, pdfPath, sync ->
                        vm.saveReportAndSyncClaim(e, items, name, desig, pa, pdfPath, sync)
                    },
                    onExportPdf = { e, f, items, name, desig, onReady ->
                        vm.exportReportPdf(e, f, items, name, desig, onReady)
                    },
                    onNotify = vm::postMessage,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.VISITS) {
                VisitLogScreen(
                    encounters = encounters,
                    onOpenEncounter = { enc ->
                        if (enc.status == "REPORTED") navController.navigate(Routes.report(enc.id))
                        else navController.navigate(Routes.confirm(enc.id))
                    },
                    onDeleteEncounter = vm::deleteEncounter,
                    onNewScan = { vm.resetInterpretationState(); navController.navigate(Routes.CAMERA) },
                    contentPadding = padding
                )
            }

            composable(Routes.CLAIMS) {
                ClaimsLedgerScreen(
                    claims = claims,
                    summary = claimsSummary,
                    hmos = hmos,
                    settings = settings,
                    onSaveClaim = vm::saveClaim,
                    onRecordPayment = vm::recordClaimPayment,
                    onDeleteClaim = vm::deleteClaim,
                    onNotify = vm::postMessage,
                    contentPadding = padding
                )
            }

            composable(Routes.HMOS) {
                HmoListScreen(
                    hmos = hmos,
                    onSaveHmo = vm::saveHmo,
                    onDeleteHmo = vm::deleteHmo,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.TARIFFS) {
                TariffUploadScreen(
                    tariffs = tariffs,
                    hmos = hmos,
                    onImportCsv = vm::importTariffCsv,
                    onSaveItem = vm::saveTariffItem,
                    onDeleteItem = vm::deleteTariffItem,
                    onBack = { navController.popBackStack() },
                    contentPadding = padding
                )
            }

            composable(Routes.SEARCH) {
                SearchScreen(
                    query = searchQuery,
                    encounters = searchEncounters,
                    claims = searchClaims,
                    tariffs = searchTariffs,
                    onQueryChange = vm::performSearch,
                    onOpenEncounter = { enc ->
                        if (enc.status == "REPORTED") navController.navigate(Routes.report(enc.id))
                        else navController.navigate(Routes.confirm(enc.id))
                    },
                    onOpenClaims = { navController.navigate(Routes.CLAIMS) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    apiKeyMasked = vm.getApiKeyMaskedPreview(),
                    apiTestStatus = apiTestStatus,
                    corrections = corrections,
                    onSaveApiKey = vm::saveApiKey,
                    onTestApiKey = vm::testSavedApiKey,
                    onUpdateModel = vm::updateGeminiModel,
                    onToggleGrounding = vm::toggleGrounding,
                    onSaveHospitalProfile = vm::saveHospitalProfile,
                    onSaveSignOffDefaults = vm::saveSignOffDefaults,
                    onSaveReminderSettings = vm::saveReminderSettings,
                    onTestNotification = vm::sendTestReminderNotification,
                    onChangePin = vm::changePin,
                    onToggleDarkMode = vm::toggleDarkMode,
                    onDeleteCorrection = vm::deleteCorrection,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
