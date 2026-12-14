package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.DocumentPrepScreen
import com.example.ui.screens.KioskScanScreen
import com.example.ui.screens.PortalScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.theme.SmartPrinterTheme
import com.example.viewmodel.SmartPrinterViewModel
import kotlinx.coroutines.launch

object SmartPrinterRoutes {
    const val ROUTE_PORTAL = "portal"
    const val ROUTE_PREP = "prep"
    const val ROUTE_SCAN = "scan"
    const val ROUTE_SUPPORT = "support"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val viewModel: SmartPrinterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            SmartPrinterTheme {
                SmartPrinterApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.dataString?.let { url ->
                    if (url.contains("smartprinter.in", ignoreCase = true)) {
                        viewModel.openPortalUrl(url, "Shared Link")
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    viewModel.inspectDocument(streamUri)
                }
            }
        }
    }
}

@Composable
fun SmartPrinterApp(viewModel: SmartPrinterViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentKiosks by viewModel.recentKiosks.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val tabs = remember {
        listOf(
            NavTab(
                route = SmartPrinterRoutes.ROUTE_PORTAL,
                labelRes = R.string.nav_portal,
                selectedIcon = Icons.Filled.Print,
                unselectedIcon = Icons.Outlined.Print,
                testTag = "tab_portal"
            ),
            NavTab(
                route = SmartPrinterRoutes.ROUTE_PREP,
                labelRes = R.string.nav_prep,
                selectedIcon = Icons.Filled.Calculate,
                unselectedIcon = Icons.Outlined.Calculate,
                testTag = "tab_prep"
            ),
            NavTab(
                route = SmartPrinterRoutes.ROUTE_SCAN,
                labelRes = R.string.nav_scan,
                selectedIcon = Icons.Filled.QrCodeScanner,
                unselectedIcon = Icons.Outlined.QrCodeScanner,
                testTag = "tab_scan"
            ),
            NavTab(
                route = SmartPrinterRoutes.ROUTE_SUPPORT,
                labelRes = R.string.nav_support,
                selectedIcon = Icons.AutoMirrored.Filled.HelpOutline,
                unselectedIcon = Icons.AutoMirrored.Filled.HelpOutline,
                testTag = "tab_support"
            )
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // If user shared a file into the app, take them directly to Prep & Quote to review it
    LaunchedEffect(uiState.preparedDocument?.uriString) {
        if (uiState.preparedDocument != null &&
            currentDestination?.route == SmartPrinterRoutes.ROUTE_PORTAL &&
            uiState.readyForPortalUpload
        ) {
            // Keep smooth experience: user can stay or switch via explicit action
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = SmartPrinterRoutes.ROUTE_PORTAL,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(SmartPrinterRoutes.ROUTE_PORTAL) {
                        PortalScreen(
                            portalUrl = uiState.activePortalUrl,
                            loadTrigger = uiState.portalLoadTrigger,
                            preparedDocument = uiState.preparedDocument,
                            readyForPortalUpload = uiState.readyForPortalUpload,
                            savedWebViewState = viewModel.savedWebViewState,
                            onSaveWebViewState = { bundle -> viewModel.savedWebViewState = bundle },
                            onClearPreparedBanner = { viewModel.markReadyForPortalUpload(false) },
                            onNavigateToPrepOffline = { navigateToTab(SmartPrinterRoutes.ROUTE_PREP) },
                            onShowMessage = { msg ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(SmartPrinterRoutes.ROUTE_PREP) {
                        DocumentPrepScreen(
                            preparedDocument = uiState.preparedDocument,
                            isInspecting = uiState.isInspectingDocument,
                            documentError = uiState.documentError,
                            printConfig = uiState.printConfig,
                            printEstimate = uiState.printEstimate,
                            onDocumentSelected = { uri -> viewModel.inspectDocument(uri) },
                            onClearDocument = { viewModel.clearPreparedDocument() },
                            onColorModeChange = { viewModel.updateColorMode(it) },
                            onSidesModeChange = { viewModel.updateSidesMode(it) },
                            onPaperSizeChange = { viewModel.updatePaperSize(it) },
                            onCopiesChange = { viewModel.updateCopies(it) },
                            onSendToPortal = {
                                if (uiState.preparedDocument != null) {
                                    viewModel.markReadyForPortalUpload(true)
                                }
                                navigateToTab(SmartPrinterRoutes.ROUTE_PORTAL)
                            }
                        )
                    }

                    composable(SmartPrinterRoutes.ROUTE_SCAN) {
                        KioskScanScreen(
                            scannedRaw = uiState.scannedKioskRaw,
                            scannedUrl = uiState.scannedKioskUrl,
                            recentKiosks = recentKiosks,
                            onQrDetected = { raw -> viewModel.onQrDetected(raw) },
                            onClearScannedQr = { viewModel.clearScannedQr() },
                            onOpenKioskUrl = { url, label ->
                                viewModel.openPortalUrl(url, label)
                                navigateToTab(SmartPrinterRoutes.ROUTE_PORTAL)
                            },
                            onShowMessage = { msg ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(SmartPrinterRoutes.ROUTE_SUPPORT) {
                        SupportScreen(
                            onOpenInPortal = { url ->
                                viewModel.openPortalUrl(url)
                                navigateToTab(SmartPrinterRoutes.ROUTE_PORTAL)
                            },
                            onShowMessage = { msg ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }
}
