package com.dmc.stickersfaciles.feature.editor.audio.lab

import org.junit.Assert.*
import org.junit.Test

class SoundPocRouteTest {
    @Test fun officialSoundRouteIsAllowlisted() { SoundPocStore.route("/stickers_asset/sf_sound_static_04/o_"+"a".repeat(32)+".opus") }
    @Test fun metadataAndBothVisualKindsAreSupported() { SoundPocStore.route("/metadata");SoundPocStore.ids.forEach { SoundPocStore.route("/metadata/$it");SoundPocStore.route("/stickers/$it") } }
    @Test fun unknownPackTraversalAndPrivateMediaAreRejected() {
        listOf("/metadata/foreign","/stickers_asset/sf_sound_static_04/../o.opus","/stickers_asset/sf_sound_static_04/%2f.opus",
            "/stickers_asset/sf_sound_static_04/source.wav","/drafts","/stickers/sound_only",
            "/stickers_asset/sf_sound_static_04/nested/o_"+"a".repeat(32)+".opus").forEach {
            try { SoundPocStore.route(it);fail(it) } catch(_:IllegalArgumentException) {}
        }
    }
}
