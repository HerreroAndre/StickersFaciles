package com.dmc.stickersfaciles.feature.editor

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class EditorMediaSaversTest {
    private val bundleScope=object:SaverScope {
        override fun canBeSaved(value:Any):Boolean=value is Float || value is List<*>
    }
    @Test fun provisionalRangeSavesAsBundleCompatibleFloatEndpoints() {
        val saved=with(MediaRangeSaver) { bundleScope.save(.125f..3.75f) }
        assertEquals(listOf(.125f,3.75f),saved)
    }
    @Test fun restoringRangeKeepsBothUncommittedBoundaries() {
        val restored=MediaRangeSaver.restore(listOf(.125f,3.75f))!!
        assertEquals(.125f,restored.start,0f);assertEquals(3.75f,restored.endInclusive,0f)
    }
}
