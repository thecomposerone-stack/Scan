package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.DetectorScreen
import com.example.ui.screens.DetectorViewModel
import com.example.ui.screens.DocumentScreen
import com.example.ui.screens.DocumentViewModel
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.ScannerViewModel
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.VaultViewModel
import com.example.ui.theme.CrimsonInfrared
import com.example.ui.theme.SafeScannerTheme

enum class AppDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    SCANNER(R.string.nav_qr, Icons.Rounded.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_scanner"),
    DOCUMENTS(R.string.nav_docs, Icons.Rounded.Description, Icons.Outlined.Description, "nav_documents"),
    DETECTOR(R.string.nav_detector, Icons.Rounded.Security, Icons.Outlined.Security, "nav_detector"),
    VAULT(R.string.nav_vault, Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_vault")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val app = application as SafeScannerApp
        setContent {
            SafeScannerTheme {
                SafeScannerRoot(app)
            }
        }
    }
}

@Composable
private fun SafeScannerRoot(app: SafeScannerApp) {
    val repository = app.container.scanRepository
    val scannerVm: ScannerViewModel = viewModel(factory = ScannerViewModel.Factory(app, repository))
    val documentVm: DocumentViewModel = viewModel(factory = DocumentViewModel.Factory(app, repository))
    val detectorVm: DetectorViewModel = viewModel(factory = DetectorViewModel.Factory(app, repository))
    val vaultVm: VaultViewModel = viewModel(factory = VaultViewModel.Factory(app, repository))

    var currentDest by rememberSaveable { mutableStateOf(AppDestination.SCANNER) }

    if (currentDest != AppDestination.SCANNER) {
        BackHandler { currentDest = AppDestination.SCANNER }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            val activeColor = if (dest == AppDestination.DETECTOR) CrimsonInfrared
                            else MaterialTheme.colorScheme.primary
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = activeColor,
                                    selectedTextColor = activeColor,
                                    indicatorColor = activeColor.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        DestinationContent(
                            dest = currentDest,
                            scannerVm = scannerVm,
                            documentVm = documentVm,
                            detectorVm = detectorVm,
                            vaultVm = vaultVm
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            val activeColor = if (dest == AppDestination.DETECTOR) CrimsonInfrared
                            else MaterialTheme.colorScheme.primary
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = activeColor,
                                    selectedTextColor = activeColor,
                                    indicatorColor = activeColor.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    DestinationContent(
                        dest = currentDest,
                        scannerVm = scannerVm,
                        documentVm = documentVm,
                        detectorVm = detectorVm,
                        vaultVm = vaultVm
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationContent(
    dest: AppDestination,
    scannerVm: ScannerViewModel,
    documentVm: DocumentViewModel,
    detectorVm: DetectorViewModel,
    vaultVm: VaultViewModel
) {
    when (dest) {
        AppDestination.SCANNER -> ScannerScreen(scannerVm)
        AppDestination.DOCUMENTS -> DocumentScreen(documentVm)
        AppDestination.DETECTOR -> DetectorScreen(detectorVm)
        AppDestination.VAULT -> VaultScreen(vaultVm)
    }
}
