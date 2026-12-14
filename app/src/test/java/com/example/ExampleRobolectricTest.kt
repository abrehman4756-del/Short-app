package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ProjectRepository
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.media.AudioLibraryEngine
import com.example.media.CollageLayouts
import com.example.model.CollageCellItem
import com.example.model.CollageProjectState
import com.example.model.PhotoProjectState
import com.example.model.StickerKind
import com.example.model.VideoClipItem
import com.example.model.VideoProjectState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.theme.ShortAppTheme
import com.example.viewmodel.VideoEditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Keep pinned to 36; Robolectric 4.16.1 does not support API 37
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appNameMatchesShortApp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Short App", appName)
    }

    @Test
    fun languageSelectionScreen_selectsUrduRtlAndContinues() {
        var selectedLanguage: AppLanguage? = null
        composeTestRule.setContent {
            ShortAppTheme(darkTheme = true) {
                LanguageSelectionScreen(
                    initialLanguage = AppLanguage.ENGLISH,
                    isOnboarding = true,
                    onSelectAndContinue = { selectedLanguage = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lang_option_ur").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Button text updates dynamically to Urdu translation
        composeTestRule.onNodeWithText(stringsFor(AppLanguage.URDU).continueBtn).assertIsDisplayed()
        composeTestRule.onNodeWithTag("language_continue_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppLanguage.URDU, selectedLanguage)
        assertTrue(AppLanguage.URDU.isRtl)
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertEquals(11, AppLanguage.entries.size)
    }

    @Test
    fun homeScreen_rendersStudioCardsAndSupportsRtl() {
        var clickedVideo = false
        var clickedPhoto = false
        var clickedCollage = false
        var clickedAi = false

        composeTestRule.setContent {
            val urduStrings = stringsFor(AppLanguage.URDU)
            ShortAppTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalAppStrings provides urduStrings,
                    LocalLayoutDirection provides LayoutDirection.Rtl
                ) {
                    HomeScreen(
                        recentProjects = emptyList(),
                        latestDraft = null,
                        currentLanguage = AppLanguage.URDU,
                        onNewVideo = { clickedVideo = true },
                        onNewPhoto = { clickedPhoto = true },
                        onNewCollage = { clickedCollage = true },
                        onOpenAiTools = { clickedAi = true },
                        onOpenProject = {},
                        onDismissDraft = {},
                        onOpenAllProjects = {},
                        onOpenSettings = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_hero_new_video").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("home_new_photo_card").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("home_collage_card").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("home_ai_tools_card").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("home_settings_button").assertIsDisplayed()
        composeTestRule.waitForIdle()

        assertTrue(clickedVideo)
        assertTrue(clickedPhoto)
        assertTrue(clickedCollage)
        assertTrue(clickedAi)
    }

    @Test
    fun collageLayouts_providesOver100ValidTemplatesAcrossCounts() {
        val all = CollageLayouts.allTemplates
        assertTrue("Expected >= 100 templates, found ${all.size}", all.size >= 100)
        assertEquals(all.size, all.map { it.id }.toSet().size)

        for (count in 1..9) {
            val matching = CollageLayouts.templatesForCount(count)
            assertTrue("Expected templates for $count photos", matching.isNotEmpty())
            matching.forEach { template ->
                assertEquals(count, template.slots.size)
                template.slots.forEach { slot ->
                    assertTrue(slot.left >= 0f && slot.left < slot.right && slot.right <= 1.01f)
                    assertTrue(slot.top >= 0f && slot.top < slot.bottom && slot.bottom <= 1.01f)
                }
            }
        }
    }

    @Test
    fun audioLibraryEngine_synthesizesValidWavAndWaveform() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sfx = AudioLibraryEngine.builtinTracks.first { it.isSfx }
        val file = AudioLibraryEngine.ensureBuiltinAudioFile(context, sfx)

        assertTrue(file.exists())
        assertTrue(file.length() > 44L)
        val header = file.readBytes().take(12).toByteArray().decodeToString()
        assertTrue(header.startsWith("RIFF"))
        assertTrue(header.endsWith("WAVE"))

        val samples = AudioLibraryEngine.computeWaveformSamples(
            context,
            android.net.Uri.fromFile(file),
            buckets = 48
        )
        assertEquals(48, samples.size)
        assertTrue(samples.all { it in 0.12f..1.0f })
    }

    @Test
    fun projectRepository_savesLoadsRenamesDuplicatesAndDeletes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ProjectRepository(context)

        val videoState = VideoProjectState(
            projectId = "test_vid_1",
            title = "My Reel",
            clips = listOf(
                VideoClipItem(
                    id = "c1",
                    uri = "content://media/external/video/1",
                    displayName = "Clip 1",
                    originalDurationMs = 5000L
                )
            )
        )
        repo.saveVideoProject(videoState, isDraft = true)

        val loadedVideo = repo.loadVideoProject("test_vid_1")
        assertNotNull(loadedVideo)
        assertEquals("My Reel", loadedVideo?.title)
        assertEquals(5000L, loadedVideo?.totalDurationMs)

        repo.renameProject("test_vid_1", "Renamed Reel")
        assertEquals("Renamed Reel", repo.loadVideoProject("test_vid_1")?.title)

        repo.duplicateProject("test_vid_1")
        val allAfterDup = repo.allProjects.first()
        assertTrue(allAfterDup.any { it.title == "Renamed Reel (Copy)" })

        val photoState = PhotoProjectState(projectId = "test_photo_1", title = "Portrait Edit")
        repo.savePhotoProject(photoState, isDraft = false)
        assertEquals("Portrait Edit", repo.loadPhotoProject("test_photo_1")?.title)

        val collageState = CollageProjectState(
            projectId = "test_collage_1",
            title = "Weekend Grid",
            cells = listOf(CollageCellItem(id = "cell1"), CollageCellItem(id = "cell2"))
        )
        repo.saveCollageProject(collageState, isDraft = false)
        assertEquals("Weekend Grid", repo.loadCollageProject("test_collage_1")?.title)

        repo.deleteProject("test_vid_1")
        assertNull(repo.loadVideoProject("test_vid_1"))
    }

    @Test
    fun videoEditorViewModel_supportsSplitUndoRedoAndCopyPaste() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = VideoEditorViewModel(app)
        vm.initNewOrLoad(null)

        vm.addTextLayer("Studio Title")
        assertEquals(1, vm.project.value.textLayers.size)
        assertTrue(vm.canUndo.value)

        vm.copySelection()
        vm.setPlayhead(1500L)
        vm.pasteClipboard()
        assertEquals(2, vm.project.value.textLayers.size)

        vm.undo()
        assertEquals(1, vm.project.value.textLayers.size)
        assertTrue(vm.canRedo.value)

        vm.redo()
        assertEquals(2, vm.project.value.textLayers.size)

        vm.addSticker(StickerKind.EMOJI, "🔥")
        assertEquals(1, vm.project.value.stickerLayers.size)
        vm.deleteSelectedSticker()
        assertFalse(vm.project.value.stickerLayers.isNotEmpty())
    }
}
