package com.dmc.stickersfaciles.core.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.media.*
import kotlinx.coroutines.delay

/** Outside taps and Back never dismiss an active operation; cancellation is explicit. */
@Composable
fun MediaProcessingDialog(progress: MediaProgress, detail:String? = null, onCancel: () -> Unit) {
    val started = rememberSaveable { SystemClock.elapsedRealtime() }
    var elapsed by remember { mutableLongStateOf((SystemClock.elapsedRealtime()-started)/1000) }
    LaunchedEffect(started) {
        while(true) {
            elapsed = (SystemClock.elapsedRealtime()-started)/1000
            delay(500)
        }
    }
    val fraction=progress.fraction
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false),
        title = { Text(stringResource(R.string.processing_title)) },
        text = {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                detail?.let { Text(it,style=MaterialTheme.typography.labelLarge) }
                Text(stringResource(when(progress.stage) {
                    MediaStage.PREPARING -> R.string.processing_preparing
                    MediaStage.VISUAL -> R.string.processing_visual
                    MediaStage.AUDIO -> R.string.processing_audio
                    MediaStage.VALIDATING -> R.string.processing_validating
                    MediaStage.SAVING -> R.string.processing_saving
                }))
                if(fraction==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())
                    Text(stringResource(R.string.processing_percent,(fraction*100).toInt()))
                }
                if(progress.attempt>1) Text(stringResource(R.string.processing_attempt,progress.attempt))
                Text(stringResource(R.string.processing_elapsed,"%d:%02d".format(elapsed/60,elapsed%60)))
                Text(stringResource(R.string.processing_wait))
            }
        },
        confirmButton = {
            if(progress.canCancel) TextButton(onClick=onCancel) { Text(stringResource(R.string.cancel)) }
        }
    )
}
