package com.dmc.stickersfaciles

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.media.*
import com.dmc.stickersfaciles.core.ui.MediaProcessingDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Prepared/compiled only. The agent does not inject events into any user's device. */
class MediaProcessingDialogTest {
    @get:Rule val compose=createComposeRule()
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun backAndOutsideTapDoNotDismissConversion() {
        compose.setContent { MaterialTheme { MediaProcessingDialog(MediaProgress(MediaStage.VISUAL,1,2)) {} } }
        compose.onNodeWithText(context.getString(R.string.processing_title)).assertIsDisplayed()
        Espresso.pressBack()
        val now=SystemClock.uptimeMillis()
        val y=context.resources.displayMetrics.heightPixels/2f
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        val down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,1f,y,0)
        val up=MotionEvent.obtain(now,now+30,MotionEvent.ACTION_UP,1f,y,0)
        try { automation.injectInputEvent(down,true);automation.injectInputEvent(up,true) }
        finally { down.recycle();up.recycle() }
        compose.onNodeWithText(context.getString(R.string.processing_title)).assertIsDisplayed()
    }
    @Test fun cancellationIsAnExplicitAction() {
        var cancelled=false
        compose.setContent { MaterialTheme { MediaProcessingDialog(MediaProgress(MediaStage.AUDIO)) { cancelled=true } } }
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }
    @Test fun commitDoesNotOfferMisleadingCancellation() {
        compose.setContent { MaterialTheme { MediaProcessingDialog(MediaProgress(MediaStage.SAVING)) {} } }
        compose.onNodeWithText(context.getString(R.string.cancel)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.processing_saving)).assertIsDisplayed()
    }
}
