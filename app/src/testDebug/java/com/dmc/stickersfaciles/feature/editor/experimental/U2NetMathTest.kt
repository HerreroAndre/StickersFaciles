package com.dmc.stickersfaciles.feature.editor.experimental

import org.junit.Assert.*
import org.junit.Test

class U2NetMathTest {
    @Test fun rgbOrderAndUpstreamNormalization() {
        val input = U2NetMath.input(IntArray(320 * 320) { 0xffff0000.toInt() })
        assertEquals((1f - .485f) / .229f, input[0], .00001f)
        assertEquals(-.456f / .224f, input[1], .00001f)
        assertEquals(-.406f / .225f, input[2], .00001f)
    }
    @Test fun perImageMaximumAndBlackRemainFinite() {
        val gray = U2NetMath.input(IntArray(320 * 320) { 0xff404040.toInt() })
        assertEquals((1f - .485f) / .229f, gray[0], .00001f)
        assertTrue(U2NetMath.input(IntArray(320 * 320) { 0xff000000.toInt() }).all { it.isFinite() })
    }
    @Test fun hiddenRgbDoesNotAffectTransparentInput() {
        assertArrayEquals(U2NetMath.input(IntArray(320 * 320) { 0x00ff0000 }),
            U2NetMath.input(IntArray(320 * 320) { 0x000000ff }), 0f)
    }
    @Test fun outputPreservesSoftValues() {
        val mask = U2NetMath.output(FloatArray(320 * 320) { (it % 3) * .5f }).pixels()
        assertEquals(0, mask[0].toInt() and 255)
        assertEquals(128, mask[1].toInt() and 255)
        assertEquals(255, mask[2].toInt() and 255)
    }
    @Test(expected = IllegalArgumentException::class)
    fun nonFiniteRejected() { U2NetMath.output(FloatArray(320 * 320) { Float.NaN }) }
    @Test(expected = IllegalArgumentException::class)
    fun collapsedOutputRejected() { U2NetMath.output(FloatArray(320 * 320) { .5f }) }
    @Test(expected = IllegalArgumentException::class)
    fun wrongOutputShapeRejected() { U2NetMath.output(floatArrayOf(0f, 1f)) }
    @Test fun cancelledAndSupersededRequestsCannotApply() {
        val gate = SegmentationRequestGate(); val first = gate.begin()
        assertTrue(gate.accepts(first, "a", 1, "a", 1))
        gate.cancel(); assertFalse(gate.accepts(first, "a", 1, "a", 1))
        val second = gate.begin(); val third = gate.begin()
        assertFalse(gate.accepts(second, "a", 1, "a", 1))
        assertTrue(gate.accepts(third, "a", 1, "a", 1))
    }
    @Test fun changedDraftOrRevisionRejectsResult() {
        val gate = SegmentationRequestGate(); val token = gate.begin()
        assertFalse(gate.accepts(token, "a", 1, "b", 1))
        assertFalse(gate.accepts(token, "a", 1, "a", 2))
        assertFalse(gate.accepts(token, "a", 1, null, null))
    }
}
