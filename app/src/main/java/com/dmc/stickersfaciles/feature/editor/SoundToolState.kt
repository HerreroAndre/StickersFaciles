package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.File

/** Provisional changes are never part of the persisted recipe until Apply. */
data class SoundToolState(val candidate: SoundEdit? = null, val tracks: List<AudioTrackInfo> = emptyList(),
    val source: File? = null, val fromVideo: Boolean = false, val result: AudioResult? = null,
    val busy: Boolean = false, val recording: Boolean = false, val recordedUs: Long = 0,
    val reachedMaximum: Boolean = false, val progress: AudioProgress? = null)
