package com.aoclinic.workspace

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.workspace.components.WorkspaceActionBar
import com.aoclinic.ui.screens.workspace.components.WorkspaceActionBarLayoutVariant
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.LocalStrings
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WorkspaceFrameTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun testInlineVariantCompletedRecord() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.COMPLETED,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO,
                        canFinish = true
                    )
                }
            }
        }
        // Cancel absent
        composeTestRule.onNodeWithText(EnglishStrings.general.cancel).assertDoesNotExist()
        // Finish present and disabled
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).assertIsDisplayed().assertIsNotEnabled()
        // Save present and enabled
        composeTestRule.onNodeWithText(EnglishStrings.general.save).assertIsDisplayed().assertIsEnabled()
        // No Reactivate
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.reactivate).assertDoesNotExist()
    }

    @Test
    fun testInlineCompletedRecordCanCancelCompletedTrue() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.COMPLETED,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = true,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO
                    )
                }
            }
        }
        // When canCancelCompleted is true on an inline COMPLETED record, Cancel button is shown
        composeTestRule.onNodeWithText(EnglishStrings.general.cancel).assertIsDisplayed()
    }

    @Test
    fun testInlineVariantCancelledRecord() {
        var reactivateClicked = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.CANCELLED,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = { reactivateClicked = true },
                        layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.reactivate).assertIsDisplayed().performClick()
        assertTrue(reactivateClicked)
    }

    @Test
    fun testDefaultVariantActiveRecordCompleteEnabled() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.ACTIVE,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.DEFAULT
                    )
                }
            }
        }
        // Complete procedure button is present and enabled for DEFAULT active record
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.complete).assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun testDefaultVariantCompletedRecordRegression() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.COMPLETED,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.DEFAULT
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.completed_cancel_info).assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.complete).assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun testFinishDisabledWhenReadOnly() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.ACTIVE,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = true,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO,
                        canFinish = true
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).assertIsNotEnabled()
    }

    @Test
    fun testFinishDisabledWhenCanFinishMissing() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceActionBar(
                        recordStatus = RecordStatus.ACTIVE,
                        procedureType = ProcedureType.RCT,
                        canCreate = true,
                        canEdit = true,
                        canDelete = true,
                        canCancelCompleted = false,
                        isLoading = false,
                        readOnly = false,
                        onSaveActive = {},
                        onComplete = {},
                        onCancel = { _, _ -> },
                        onReactivate = {},
                        layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).assertIsNotEnabled()
    }

    @Test
    fun testBannerDismissReadsCloseLabel() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceContextBar(
                        canEdit = true,
                        encounterConflict = null,
                        validationError = "Error message",
                        showNextAppointmentPrompt = false,
                        onSelectAppointment = {},
                        onDismissNextAppointment = {},
                        onClearError = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(EnglishStrings.general.close).assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.general.cancel).assertDoesNotExist()
    }
}
