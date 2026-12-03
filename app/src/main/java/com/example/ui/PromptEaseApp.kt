package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
import com.example.data.model.PromptEaseSettings
import com.example.ui.screens.RecordScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.ScriptEditorScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TeleprompterScreen
import com.example.ui.theme.PromptEaseTheme
import com.example.ui.viewmodel.ReviewViewModel
import com.example.ui.viewmodel.ScriptEditorViewModel
import com.example.ui.viewmodel.ScriptsViewModel

object Routes {
    const val SCRIPTS = "scripts"
    const val RECORD = "record?scriptId={scriptId}"
    const val RECORDINGS = "recordings"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{scriptId}?ai={ai}"
    const val TELEPROMPTER = "teleprompter/{scriptId}"
    const val REVIEW = "review/{recordingId}"

    fun record(scriptId: String? = null): String =
        if (scriptId != null) "record?scriptId=$scriptId" else "record"

    fun editor(scriptId: String, openAi: Boolean = false): String =
        "editor/$scriptId?ai=$openAi"

    fun teleprompter(scriptId: String): String = "teleprompter/$scriptId"
    fun review(recordingId: String): String = "review/$recordingId"
}

private data class TopTab(
    val route: String,
    val basePrefix: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TopTabs = listOf(
    TopTab(Routes.SCRIPTS, "scripts", "Scripts", Icons.Filled.Description, Icons.Outlined.Description, "tab_scripts"),
    TopTab("record", "record", "Record", Icons.Filled.Videocam, Icons.Outlined.Videocam, "tab_record"),
    TopTab(Routes.RECORDINGS, "recordings", "Recordings", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "tab_recordings"),
    TopTab(Routes.SETTINGS, "settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings"),
)

@Composable
fun PromptEaseApp() {
    val scriptsViewModel: ScriptsViewModel = viewModel()
    val settings by scriptsViewModel.settingsFlow.collectAsStateWithLifecycle(initialValue = PromptEaseSettings())

    PromptEaseTheme(themeMode = settings.themeMode) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route.orEmpty()

        val showTopLevelNav = TopTabs.any { currentRoute.startsWith(it.basePrefix) }

        fun navigateTab(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (showTopLevelNav && !useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.navigationBarsPadding(),
                        ) {
                            TopTabs.forEach { tab ->
                                val selected = currentRoute.startsWith(tab.basePrefix)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (showTopLevelNav) Modifier.padding(innerPadding) else Modifier
                        ),
                ) {
                    if (showTopLevelNav && useNavigationRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            TopTabs.forEach { tab ->
                                val selected = currentRoute.startsWith(tab.basePrefix)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.SCRIPTS,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable(Routes.SCRIPTS) {
                            ScriptsScreen(
                                viewModel = scriptsViewModel,
                                onOpenScriptEditor = { scriptId ->
                                    navController.navigate(Routes.editor(scriptId, openAi = false))
                                },
                                onStartTeleprompter = { scriptId ->
                                    navController.navigate(Routes.teleprompter(scriptId))
                                },
                                onRecordScript = { scriptId ->
                                    navController.navigate(Routes.record(scriptId))
                                },
                                onOpenAiWriter = {
                                    scriptsViewModel.createNewScript { newId ->
                                        navController.navigate(Routes.editor(newId, openAi = true))
                                    }
                                },
                                onOpenSettings = { navigateTab(Routes.SETTINGS) },
                            )
                        }

                        composable(
                            route = Routes.RECORD,
                            arguments = listOf(
                                navArgument("scriptId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            ),
                        ) { entry ->
                            val scriptId = entry.arguments?.getString("scriptId")
                            RecordScreen(
                                initialScriptId = scriptId,
                                settings = settings,
                                onRecordingFinished = { recordingId ->
                                    navController.navigate(Routes.review(recordingId))
                                },
                            )
                        }

                        composable(Routes.RECORDINGS) {
                            RecordingsScreen(
                                onPlayRecording = { recordingId ->
                                    navController.navigate(Routes.review(recordingId))
                                },
                                onGoToRecord = { navigateTab("record") },
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen()
                        }

                        composable(
                            route = Routes.EDITOR,
                            arguments = listOf(
                                navArgument("scriptId") { type = NavType.StringType },
                                navArgument("ai") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                },
                            ),
                        ) { entry ->
                            val scriptId = entry.arguments?.getString("scriptId") ?: return@composable
                            val openAi = entry.arguments?.getBoolean("ai") ?: false
                            val editorVm: ScriptEditorViewModel = viewModel()
                            ScriptEditorScreen(
                                scriptId = scriptId,
                                viewModel = editorVm,
                                onBack = { navController.popBackStack() },
                                onStartTeleprompter = { id ->
                                    navController.navigate(Routes.teleprompter(id))
                                },
                                onStartRecord = { id ->
                                    navController.navigate(Routes.record(id))
                                },
                                defaultLanguage = settings.defaultLanguage,
                                openAiImmediately = openAi,
                            )
                        }

                        composable(
                            route = Routes.TELEPROMPTER,
                            arguments = listOf(navArgument("scriptId") { type = NavType.StringType }),
                        ) { entry ->
                            val scriptId = entry.arguments?.getString("scriptId") ?: return@composable
                            TeleprompterScreen(
                                scriptId = scriptId,
                                initialSettings = settings,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = Routes.REVIEW,
                            arguments = listOf(navArgument("recordingId") { type = NavType.StringType }),
                        ) { entry ->
                            val recordingId = entry.arguments?.getString("recordingId") ?: return@composable
                            val reviewVm: ReviewViewModel = viewModel()
                            ReviewScreen(
                                recordingId = recordingId,
                                viewModel = reviewVm,
                                onSaved = {
                                    navController.navigate(Routes.RECORDINGS) {
                                        popUpTo(Routes.SCRIPTS)
                                        launchSingleTop = true
                                    }
                                },
                                onDiscarded = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
