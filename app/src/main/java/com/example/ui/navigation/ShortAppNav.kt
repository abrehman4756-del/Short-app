package com.example.ui.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectRepository
import com.example.data.local.SettingsRepository
import com.example.data.local.StorageStats
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.ProjectType
import com.example.ui.ai.AiToolsScreen
import com.example.ui.collage.CollageScreen
import com.example.ui.photo.PhotoEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ShortAppTheme
import com.example.ui.video.VideoEditorScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

object ShortAppRoutes {
    const val LANGUAGE_ONBOARDING = "language_onboarding"
    const val HOME = "home"
    const val AI_TOOLS = "ai_tools"
    const val PROJECTS = "projects"
    const val SETTINGS = "settings"
    const val VIDEO_EDITOR = "video_editor"
    const val PHOTO_EDITOR = "photo_editor"
    const val COLLAGE_MAKER = "collage_maker"
}

class AppShellViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepo = SettingsRepository(application)
    private val projectRepo = ProjectRepository(application)

    val preferences: StateFlow<UserPreferences> = settingsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val recentProjects: StateFlow<List<ProjectEntity>> = projectRepo.recentProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProjects: StateFlow<List<ProjectEntity>> = projectRepo.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestDraft: StateFlow<ProjectEntity?> = projectRepo.latestDraft
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val exports: StateFlow<List<ExportHistoryEntity>> = projectRepo.exportHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storageStats = MutableStateFlow(StorageStats(0L, 0L, 0L))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(lang) }
    }

    fun setDarkMode(dark: Boolean) {
        viewModelScope.launch { settingsRepo.setDarkMode(dark) }
    }

    fun setExportDefaults(res: ExportResolution, fps: ExportFps, quality: ExportQuality) {
        viewModelScope.launch { settingsRepo.setExportDefaults(res, fps, quality) }
    }

    fun refreshStorageStats() {
        viewModelScope.launch { _storageStats.value = projectRepo.computeStorageStats() }
    }

    suspend fun clearTempFiles(): Long {
        val freed = projectRepo.clearTempFiles()
        _storageStats.value = projectRepo.computeStorageStats()
        return freed
    }

    fun dismissDraft(id: String) {
        viewModelScope.launch { projectRepo.markDraftDismissed(id) }
    }

    fun renameProject(id: String, title: String) {
        viewModelScope.launch { projectRepo.renameProject(id, title) }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch { projectRepo.duplicateProject(id) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch { projectRepo.deleteProject(id) }
    }
}

@Composable
fun ShortAppRoot(shellViewModel: AppShellViewModel = viewModel()) {
    val prefs by shellViewModel.preferences.collectAsStateWithLifecycle()
    val recentProjects by shellViewModel.recentProjects.collectAsStateWithLifecycle()
    val allProjects by shellViewModel.allProjects.collectAsStateWithLifecycle()
    val latestDraft by shellViewModel.latestDraft.collectAsStateWithLifecycle()
    val exports by shellViewModel.exports.collectAsStateWithLifecycle()
    val storageStats by shellViewModel.storageStats.collectAsStateWithLifecycle()

    val strings = stringsFor(prefs.language)
    val layoutDirection = if (prefs.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    ShortAppTheme(darkTheme = prefs.isDarkMode) {
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides layoutDirection
        ) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route

            val startDest = if (prefs.hasSelectedLanguage) ShortAppRoutes.HOME else ShortAppRoutes.LANGUAGE_ONBOARDING

            val showBottomBar = currentRoute in setOf(
                ShortAppRoutes.HOME,
                ShortAppRoutes.AI_TOOLS,
                ShortAppRoutes.PROJECTS,
                ShortAppRoutes.SETTINGS
            )

            val openProject: (ProjectEntity) -> Unit = { project ->
                when (project.type) {
                    ProjectType.VIDEO.name -> navController.navigate("${ShortAppRoutes.VIDEO_EDITOR}?projectId=${project.id}")
                    ProjectType.PHOTO.name -> navController.navigate("${ShortAppRoutes.PHOTO_EDITOR}?projectId=${project.id}")
                    ProjectType.COLLAGE.name -> navController.navigate("${ShortAppRoutes.COLLAGE_MAKER}?projectId=${project.id}")
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            NavigationBarItem(
                                selected = currentRoute == ShortAppRoutes.HOME,
                                onClick = {
                                    navController.navigate(ShortAppRoutes.HOME) {
                                        popUpTo(ShortAppRoutes.HOME) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(Icons.Rounded.Home, contentDescription = strings.home) },
                                label = { Text(strings.home) },
                                modifier = Modifier.testTag("nav_home")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ShortAppRoutes.AI_TOOLS,
                                onClick = {
                                    navController.navigate(ShortAppRoutes.AI_TOOLS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = strings.aiTools) },
                                label = { Text(strings.aiTools) },
                                modifier = Modifier.testTag("nav_ai_tools")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ShortAppRoutes.PROJECTS,
                                onClick = {
                                    navController.navigate(ShortAppRoutes.PROJECTS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = strings.myProjects) },
                                label = { Text(strings.myProjects) },
                                modifier = Modifier.testTag("nav_projects")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ShortAppRoutes.SETTINGS,
                                onClick = {
                                    navController.navigate(ShortAppRoutes.SETTINGS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.settings) },
                                label = { Text(strings.settings) },
                                modifier = Modifier.testTag("nav_settings")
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
                    NavHost(
                        navController = navController,
                        startDestination = startDest
                    ) {
                        composable(ShortAppRoutes.LANGUAGE_ONBOARDING) {
                            LanguageSelectionScreen(
                                initialLanguage = prefs.language,
                                isOnboarding = !prefs.hasSelectedLanguage,
                                onSelectAndContinue = { chosen ->
                                    shellViewModel.setLanguage(chosen)
                                    if (!prefs.hasSelectedLanguage) {
                                        navController.navigate(ShortAppRoutes.HOME) {
                                            popUpTo(ShortAppRoutes.LANGUAGE_ONBOARDING) { inclusive = true }
                                        }
                                    } else {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(ShortAppRoutes.HOME) {
                            HomeScreen(
                                recentProjects = recentProjects,
                                latestDraft = latestDraft,
                                currentLanguage = prefs.language,
                                onNewVideo = { navController.navigate(ShortAppRoutes.VIDEO_EDITOR) },
                                onNewPhoto = { navController.navigate(ShortAppRoutes.PHOTO_EDITOR) },
                                onNewCollage = { navController.navigate(ShortAppRoutes.COLLAGE_MAKER) },
                                onOpenAiTools = {
                                    navController.navigate(ShortAppRoutes.AI_TOOLS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                },
                                onOpenProject = openProject,
                                onDismissDraft = { shellViewModel.dismissDraft(it) },
                                onOpenAllProjects = {
                                    navController.navigate(ShortAppRoutes.PROJECTS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSettings = {
                                    navController.navigate(ShortAppRoutes.SETTINGS) {
                                        popUpTo(ShortAppRoutes.HOME)
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(ShortAppRoutes.AI_TOOLS) {
                            AiToolsScreen(
                                prefs = prefs,
                                onOpenVideoProject = { id ->
                                    navController.navigate("${ShortAppRoutes.VIDEO_EDITOR}?projectId=$id")
                                },
                                onOpenPhotoProject = { id ->
                                    navController.navigate("${ShortAppRoutes.PHOTO_EDITOR}?projectId=$id")
                                }
                            )
                        }

                        composable(ShortAppRoutes.PROJECTS) {
                            MyProjectsScreen(
                                projects = allProjects,
                                exports = exports,
                                onOpenProject = openProject,
                                onRenameProject = { id, title -> shellViewModel.renameProject(id, title) },
                                onDuplicateProject = { id -> shellViewModel.duplicateProject(id) },
                                onDeleteProject = { id -> shellViewModel.deleteProject(id) }
                            )
                        }

                        composable(ShortAppRoutes.SETTINGS) {
                            SettingsScreen(
                                prefs = prefs,
                                storageStats = storageStats,
                                onRefreshStorage = { shellViewModel.refreshStorageStats() },
                                onToggleDarkMode = { shellViewModel.setDarkMode(it) },
                                onOpenLanguagePicker = { navController.navigate(ShortAppRoutes.LANGUAGE_ONBOARDING) },
                                onUpdateExportDefaults = { res, fps, q -> shellViewModel.setExportDefaults(res, fps, q) },
                                onClearTempFiles = { shellViewModel.clearTempFiles() }
                            )
                        }

                        composable(
                            route = "${ShortAppRoutes.VIDEO_EDITOR}?projectId={projectId}",
                            arguments = listOf(navArgument("projectId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId")
                            VideoEditorScreen(
                                projectId = projectId,
                                prefs = prefs,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = "${ShortAppRoutes.PHOTO_EDITOR}?projectId={projectId}",
                            arguments = listOf(navArgument("projectId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId")
                            PhotoEditorScreen(
                                projectId = projectId,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = "${ShortAppRoutes.COLLAGE_MAKER}?projectId={projectId}",
                            arguments = listOf(navArgument("projectId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId")
                            CollageScreen(
                                projectId = projectId,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
