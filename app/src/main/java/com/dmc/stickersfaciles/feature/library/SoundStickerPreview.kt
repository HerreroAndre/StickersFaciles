package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.animation.openFrameReader
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.feature.editor.audio.AudioPlayback
import com.dmc.stickersfaciles.feature.editor.animation.AnimationEngine
import java.io.File
import kotlinx.coroutines.*

/** One user-started foreground preview; no audio exists in grid thumbnail compositions. */
@Composable
fun SoundStickerPreview(sticker:Sticker,visual:File,audio:File,playing:Boolean,onFinished:()->Unit,modifier:Modifier) {
    val context=LocalContext.current
    val player=remember(sticker.id) { AudioPlayback(context.applicationContext) }
    val owner=LocalLifecycleOwner.current
    var failed by remember(sticker.id) { mutableStateOf(false) }
    var image by remember(sticker.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    DisposableEffect(player,owner) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) { player.stop();onFinished() } }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer);player.close() }
    }
    LaunchedEffect(playing,sticker.id) {
        if(!playing) { player.stop();return@LaunchedEffect }
        try {
            val engine=AnimationEngine()
            val info=if(sticker.asset.animated) engine.inspect(visual) else null
            failed=false
            var ready=false;var prepareFailed=false
            player.open(audio,onReady={ready=true;player.play()},onError={prepareFailed=true})
            withTimeout(10_000) { while(!ready && !prepareFailed) delay(10) }
            if(prepareFailed || !player.playing) { failed=true;onFinished();return@LaunchedEffect }
            val audioUs=(sticker.audio?.durationMs ?: 0)*1000
            val length=maxOf(audioUs,info?.durationUs ?: 0)
            var tail=0L
            var previous=-1
            val reader=info?.let { withContext(Dispatchers.Default) { openFrameReader(visual,it,384) } }
            try {
            while(isActive) {
                val at=if(tail>0) audioUs+(android.os.SystemClock.elapsedRealtime()-tail)*1000
                else if(player.playing) player.positionUs else {
                    if(player.positionUs<audioUs-80_000) break
                    tail=android.os.SystemClock.elapsedRealtime();audioUs
                }
                if(info!=null) {
                    val frame=info.frames.last { it.timestampUs<=at.coerceAtMost(info.durationUs-1) }
                    if(frame.index!=previous) {
                        image=withContext(Dispatchers.Default) { requireNotNull(reader).frame(frame.index,frame.timestampUs) }
                        previous=frame.index
                    }
                }
                if(at>=length) break
                delay(33)
            }
            } finally { withContext(NonCancellable + Dispatchers.Default) { reader?.close() } }
            onFinished()
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { failed=true;onFinished() }
        finally { player.stop() }
    }
    val bitmap=image
    Box(modifier) {
        if(playing && bitmap!=null) Image(bitmap.asImageBitmap(),sticker.name,Modifier.matchParentSize())
        else MediaPreview(sticker,visual,false,Modifier.matchParentSize())
        if(failed) Text(stringResource(R.string.sound_error_processing))
    }
}
