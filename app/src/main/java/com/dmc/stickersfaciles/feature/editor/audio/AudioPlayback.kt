package com.dmc.stickersfaciles.feature.editor.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File

/** Foreground owner must call stop on ON_STOP/dispose. Position is the player's real clock, not a timer estimate. */
class AudioPlayback(context: Context) : AutoCloseable {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var endMs = Long.MAX_VALUE
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener({ change -> if(change < 0) pause() },handler).build()
    private val boundary = object : Runnable {
        override fun run() {
            val active = player ?: return
            if(active.isPlaying && active.currentPosition >= endMs) pause()
            else if(active.isPlaying) handler.postDelayed(this,25)
        }
    }
    val positionUs: Long get() = player?.currentPosition?.toLong()?.times(1000) ?: 0
    val playing: Boolean get() = player?.isPlaying == true
    /** Asynchronous prepare; never blocks UI on disk/codec initialization. */
    fun open(file: File, fromUs: Long = 0, toUs: Long = Long.MAX_VALUE, onReady: () -> Unit = {}, onError: () -> Unit = {}) {
        stop(); require(fromUs >= 0 && toUs > fromUs)
        endMs = if(toUs == Long.MAX_VALUE) Long.MAX_VALUE else toUs/1000
        val current = MediaPlayer(); player = current
        try {
            current.setAudioAttributes(attributes); current.setDataSource(file.path)
            current.setOnPreparedListener {
                if(player === it) { it.seekTo(fromUs/1000,MediaPlayer.SEEK_CLOSEST); onReady() }
            }
            current.setOnErrorListener { _,_,_ -> stop(); onError(); true }
            current.setOnCompletionListener { pause() }
            current.prepareAsync()
        } catch(e: Exception) { stop(); onError() }
    }
    fun play() {
        val current = player ?: return
        if(manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        current.start(); handler.post(boundary)
    }
    fun pause() { handler.removeCallbacks(boundary); if(player?.isPlaying == true) player?.pause(); manager.abandonAudioFocusRequest(focus) }
    fun seek(us: Long) { require(us >= 0); player?.seekTo(us/1000,MediaPlayer.SEEK_CLOSEST) }
    fun volume(value: Float) { require(value.isFinite() && value in 0f..1f); player?.setVolume(value,value) }
    fun stop() { handler.removeCallbacks(boundary); player?.release(); player = null; manager.abandonAudioFocusRequest(focus) }
    override fun close() = stop()
}
