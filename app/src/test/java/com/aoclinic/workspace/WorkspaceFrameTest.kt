package com.aoclinic.workspace

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aoclinic.ui.screens.workspace.components.WorkspaceFrame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WorkspaceFrameTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testWorkspaceFrameRendersChromeAndInteractions() {
        var cancelClicked = false
        var finishClicked = false
        var saveClicked = false
        var dismissErrorClicked = false
        var canFinishState by mutableStateOf(false)
        var errorTextState: String? = "Test error message"

        composeTestRule.setContent {
            MaterialTheme {
                WorkspaceFrame(
                    patientName = "Jane Doe",
                    visitDateStr = "2025-05-01",
                    toothLabel = "Tooth 21",
                    procedureLabel = "RCT",
                    errorText = errorTextState,
                    onDismissError = { dismissErrorClicked = true },
                    canFinish = canFinishState,
                    finishLabel = "Finish",
                    onCancel = { cancelClicked = true },
                    onFinish = { finishClicked = true },
                    onSave = { saveClicked = true },
                    content = { _ ->
                        Text("Body Slot Content")
                    }
                )
            }
        }

        // 1. Assert body slot renders
        composeTestRule.onNodeWithText("Body Slot Content").assertIsDisplayed()

        // 2. Assert error banner appears when errorText is set and Dismiss calls onDismissError
        composeTestRule.onNodeWithText("Test error message").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dismiss").performClick()
        org.junit.Assert.assertTrue(dismissErrorClicked)

        // 3. Assert Finish is disabled when canFinish is false
        composeTestRule.onNodeWithText("Finish").assertIsNotEnabled()

        // Enable canFinish
        canFinishState = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Finish").assertIsEnabled()
        composeTestRule.onNodeWithText("Finish").performClick()
        org.junit.Assert.assertTrue(finishClicked)

        // 4. Assert Save button appears and triggers callback
        composeTestRule.onNodeWithText("Save Progress (Keep Open)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Progress (Keep Open)").performClick()
        org.junit.Assert.assertTrue(saveClicked)
    }
}
