package com.dmc.stickersfaciles.feature.editor.animation

data class AnimationEncodingAttempt(val quality:Int,val minimumFrameMs:Int)
object AnimationEncodingPolicy {
    /** Plain exports need only 512px; custom rendering/crops retain source detail within the existing budget. */
    fun decodeSide(target:AnimationTarget, needsSourceDetail:Boolean) =
        if(target==AnimationTarget.WHATSAPP && !needsSourceDetail) AnimationCapabilities.WHATSAPP_SIDE else AnimationCapabilities.LOCAL_MAX_SIDE
    /** Preserve all planned timestamps before bounded temporal grouping; total duration never changes. */
    fun attempts(api:Int,target:AnimationTarget):List<AnimationEncodingAttempt> {
        val whatsapp=target==AnimationTarget.WHATSAPP
        val first=if(api>=30) listOf(AnimationEncodingAttempt(-1,if(whatsapp) 8 else 1)) else emptyList()
        return first+if(whatsapp) listOf(
            AnimationEncodingAttempt(90,8),AnimationEncodingAttempt(80,8),AnimationEncodingAttempt(70,8),
            AnimationEncodingAttempt(60,50),AnimationEncodingAttempt(50,84)
        ) else listOf(AnimationEncodingAttempt(95,1))
    }
}
