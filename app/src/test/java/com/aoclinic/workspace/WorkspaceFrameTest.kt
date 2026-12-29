package com.aoclinic.workspace

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.aoclinic.LocalAppLanguage
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.appointments.ClosePreviousVisitBottomSheet
import com.aoclinic.ui.screens.workspace.components.WorkspaceActionBar
import com.aoclinic.ui.screens.workspace.components.WorkspaceActionBarLayoutVariant
import com.aoclinic.ui.screens.workspace.components.WorkspaceClosePrompt
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.WorkspaceFrame
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AppLanguage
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
    fun testWorkspaceFrameRendersChromeAndInteractions() {
        var backClicked = false
        var cancelClicked = false
        var finishClicked = false
        var saveClicked = false
        var dismissErrorClicked = false
        var canFinishState by mutableStateOf(false)
        var errorTextState: String? = "Test error message"

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides EnglishStrings
            ) {
                MaterialTheme {
                    WorkspaceFrame(
                        patientName = "Jane Doe",
                        visitDateStr = "2025-05-01",
                        procedureType = ProcedureType.RCT,
                        recordStatus = RecordStatus.ACTIVE,
                        toothNumber = 21,
                        errorText = errorTextState,
                        onDismissError = { dismissErrorClicked = true },
                        canFinish = canFinishState,
                        readOnly = false,
                        finishLabel = EnglishStrings.endoGroup.finish_treatment,
                        onBack = { backClicked = true },
                        onCancel = { _, _ -> cancelClicked = true },
                        onFinish = { finishClicked = true },
                        onSave = { saveClicked = true },
                        content = { _ ->
                            Text("Body Slot Content")
                        }
                    )
                }
            }
        }

        // 1. Assert body slot renders
        composeTestRule.onNodeWithText("Body Slot Content").assertIsDisplayed()

        // 2. Assert back button calls onBack
        composeTestRule.onNodeWithContentDescription(EnglishStrings.general.back).performClick()
        assertTrue(backClicked)

        // 3. Assert error banner appears when errorText is set and Close calls onDismissError
        composeTestRule.onNodeWithText("Test error message").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.general.close).performClick()
        assertTrue(dismissErrorClicked)

        // 4. Assert Cancel button opens dialog and confirms
        composeTestRule.onAllNodesWithText(EnglishStrings.general.cancel).onLast().performClick()
        composeTestRule.onNodeWithText(EnglishStrings.procedureGroup.confirm_cancellation).performClick()
        assertTrue(cancelClicked)

        // 5. Assert Finish is disabled when canFinish is false
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).assertIsNotEnabled()

        // Enable canFinish
        canFinishState = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).assertIsEnabled()
        composeTestRule.onNodeWithText(EnglishStrings.endoGroup.finish_treatment).performClick()
        assertTrue(finishClicked)

        // 6. Assert Save button appears and triggers callback
        composeTestRule.onNodeWithText(EnglishStrings.general.save).assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.general.save).performClick()
        assertTrue(saveClicked)
    }

    @Test
    fun testClosePreviousSheetCloseItCallback() {
        var closeItClicked = false
        val prompt = WorkspaceClosePrompt(
            openVisitId = "VISIT_PREV",
            olderPatientName = "John Older Patient",
            appointmentId = "APPT_100"
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceFrame(
                        patientName = "Jane",
                        visitDateStr = "2025-05-01",
                        closePrompt = prompt,
                        onCloseIt = { closeItClicked = true },
                        content = { _ -> Text("Content") }
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("John Older Patient").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.appointmentGroup.action_close_it).performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(closeItClicked)
    }

    @Test
    fun testClosePreviousSheetLeaveOpenCallback() {
        var leaveOpenClicked = false
        val prompt = WorkspaceClosePrompt(
            openVisitId = "VISIT_PREV",
            olderPatientName = "John Older Patient",
            appointmentId = "APPT_100"
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceFrame(
                        patientName = "Jane",
                        visitDateStr = "2025-05-01",
                        closePrompt = prompt,
                        onLeaveOpen = { leaveOpenClicked = true },
                        content = { _ -> Text("Content") }
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("John Older Patient").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.appointmentGroup.action_leave_open).performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(leaveOpenClicked)
    }

    @Test
    fun testCloseSheetRealDismiss() {
        var dismissPromptCalled = false
        val prompt = WorkspaceClosePrompt(
            openVisitId = "VISIT_PREV",
            olderPatientName = "John Older Patient",
            appointmentId = "APPT_100"
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                MaterialTheme {
                    WorkspaceFrame(
                        patientName = "Jane",
                        visitDateStr = "2025-05-01",
                        closePrompt = prompt,
                        onDismissPrompt = { dismissPromptCalled = true },
                        content = { _ -> Text("Content") }
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("John Older Patient").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Drag handle").performSemanticsAction(SemanticsActions.Dismiss)
        composeTestRule.mainClock.advanceTimeBy(10000)
        composeTestRule.waitForIdle()
        assertTrue(dismissPromptCalled)
    }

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

    @Test
    fun testArabicResourceStringsRendering() {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.AR,
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    WorkspaceFrame(
                        patientName = "أحمد محمد",
                        visitDateStr = "2025-05-01",
                        procedureType = ProcedureType.FILLING,
                        recordStatus = RecordStatus.ACTIVE,
                        canFinish = true,
                        finishLabel = ArabicStrings.endoGroup.finish_treatment,
                        content = { _ -> Text("المحتوى") }
                    )
                }
            }
        }

        // Assert Arabic back icon content description resolves from resources ("رجوع")
        composeTestRule.onNodeWithContentDescription(ArabicStrings.general.back).assertIsDisplayed()

        // Assert Arabic finish button resolves from resources ("إنهاء المعالجة")
        composeTestRule.onNodeWithText(ArabicStrings.endoGroup.finish_treatment).assertIsDisplayed()

        // Assert Arabic save button resolves from resources ("حفظ")
        composeTestRule.onNodeWithText(ArabicStrings.general.save).assertIsDisplayed()

        // Assert Arabic keep open subtext resolves from resources ("إبقاء الإجراء مفتوح")
        composeTestRule.onNodeWithText(ArabicStrings.restorativeGroup.keep_open).assertIsDisplayed()

        // Assert Arabic cancel button resolves from resources ("إلغاء")
        composeTestRule.onNodeWithText(ArabicStrings.general.cancel).assertIsDisplayed()
    }
}
