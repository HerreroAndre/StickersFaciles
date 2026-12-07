package com.dmc.stickersfaciles.feature.library

import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.core.library.data.LocalImageLoader
import java.io.File
import kotlinx.coroutines.CancellationException

@Composable
fun MediaPreview(sticker: Sticker, file: File?, playing: Boolean, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    var drawable by remember(sticker.id, playing) { mutableStateOf<Drawable?>(null) }
    var failed by remember(sticker.id, playing) { mutableStateOf(false) }
    LaunchedEffect(file, playing) {
        try {
            drawable = file?.let { LocalImageLoader.load(it, playing, resources) }
            failed = false
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(drawable, playing, owner) {
        val animation = drawable as? AnimatedImageDrawable
        fun update() {
            if (playing && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) animation?.start() else animation?.stop()
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        owner.lifecycle.addObserver(observer)
        update()
        onDispose { owner.lifecycle.removeObserver(observer); animation?.stop() }
    }
    Box(modifier) {
        if (failed) Text(stringResource(R.string.media_preview_error))
        else if (file != null && drawable == null) CircularProgressIndicator()
        AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            update = { it.setImageDrawable(drawable); it.contentDescription = sticker.name },
            onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop(); it.setImageDrawable(null) },
            modifier = Modifier.matchParentSize())
    }
}
