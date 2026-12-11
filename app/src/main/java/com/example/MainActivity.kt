package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.AssetsLabScreen
import com.example.ui.screens.InspectScreen
import com.example.ui.screens.ScaffoldScreen
import com.example.ui.screens.ToolsMatrixScreen
import com.example.ui.theme.UnityModAdvisorTheme
import com.example.viewmodel.AdvisorTab
import com.example.viewmodel.ModAdvisorViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UnityModAdvisorTheme {
                UnityModAdvisorApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnityModAdvisorApp(
    viewModel: ModAdvisorViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { msg ->
            scope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Launcher 1: Pick .apk file
    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectApkUri(uri)
        }
    }

    // Launcher 2: Pick Unity folder and inspect immediately
    val inspectFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.setTargetTreeUri(uri, alsoInspect = true)
        }
    }

    // Launcher 3: Pick target folder for scaffolding / texture lab
    val targetFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.setTargetTreeUri(uri, alsoInspect = false)
        }
    }

    // Launcher 4: Pick single texture (.png/.dds/.tga)
    val textureFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectSingleTextureUri(uri)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "Unity Mod Advisor",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AdvisorTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AdvisorTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_rail_${tab.name}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp)

                    when (state.activeTab) {
                        AdvisorTab.INSPECT -> InspectScreen(
                            state = state,
                            onPickApk = {
                                apkPickerLauncher.launch(
                                    arrayOf("application/vnd.android.package-archive", "*/*"),
                                )
                            },
                            onPickUnityFolder = { inspectFolderLauncher.launch(null) },
                            onScanWorkspace = { viewModel.inspectLocalWorkspaceFolder() },
                            onJumpToScaffold = { viewModel.selectTab(AdvisorTab.SCAFFOLD) },
                            modifier = contentModifier,
                        )
                        AdvisorTab.SCAFFOLD -> ScaffoldScreen(
                            state = state,
                            onPickFolder = { targetFolderLauncher.launch(null) },
                            onUseAppWorkspace = { viewModel.useAppWorkspaceFolder() },
                            onUpdateOptions = { viewModel.updateScaffoldOptions(it) },
                            onGenerateScaffold = { viewModel.generateBepInExScaffold() },
                            onShowMessage = showMessage,
                            modifier = contentModifier,
                        )
                        AdvisorTab.ASSETS -> AssetsLabScreen(
                            state = state,
                            onPickFolder = { targetFolderLauncher.launch(null) },
                            onUseAppWorkspace = { viewModel.useAppWorkspaceFolder() },
                            onScanFolderTextures = { viewModel.scanTargetTextures() },
                            onPickSingleTexture = {
                                textureFileLauncher.launch(arrayOf("image/png", "application/octet-stream", "*/*"))
                            },
                            onSelectPngSize = { viewModel.selectPngSize(it) },
                            onExportPngs = { viewModel.exportReplacementPngs() },
                            onSelectShader = { viewModel.selectShaderTemplate(it) },
                            onToggleMaterialPreview = { viewModel.toggleMaterialPreview(it) },
                            onExportShaderAndMat = { viewModel.exportShaderAndMaterial() },
                            onShowMessage = showMessage,
                            modifier = contentModifier,
                        )
                        AdvisorTab.TOOLS -> ToolsMatrixScreen(
                            state = state,
                            onSelectCategory = { viewModel.selectToolCategory(it) },
                            onSearchChanged = { viewModel.updateToolSearch(it) },
                            modifier = contentModifier,
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: AdvisorTab, selected: Boolean): ImageVector = when (tab) {
    AdvisorTab.INSPECT -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
    AdvisorTab.SCAFFOLD -> if (selected) Icons.Filled.CreateNewFolder else Icons.Outlined.CreateNewFolder
    AdvisorTab.ASSETS -> if (selected) Icons.Filled.Texture else Icons.Outlined.Texture
    AdvisorTab.TOOLS -> if (selected) Icons.Filled.Build else Icons.Outlined.Build
}
