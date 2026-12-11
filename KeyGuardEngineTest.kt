package com.mike.keyguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyGuardEngineTest {

    @Test
    fun testAntiLoopPreservesValidSpanishWords() {
        val engine = SpanishTextEngine(null)
        assertNull(engine.computeSafeCorrection("rato", "al"))
        assertNull(engine.computeSafeCorrection("amor", "hola"))
        assertNull(engine.computeSafeCorrection("casa", "mi"))
        assertNull(engine.computeSafeCorrection("pero", "si"))
    }

    @Test
    fun testRejectWordBlocksReCorrection() {
        val engine = SpanishTextEngine(null)
        assertEquals("disfunción", engine.computeSafeCorrection("disfuncion", "tiene"))
        engine.rejectWord("disfuncion")
        assertNull(engine.computeSafeCorrection("disfuncion", "tiene"))
    }

    @Test
    fun testMexicanSpanishContextualAccents() {
        val engine = SpanishTextEngine(null)
        assertEquals("mamá", engine.computeSafeCorrection("mama", "mi"))
        assertNull(engine.computeSafeCorrection("mama", "bebe"))
        assertEquals("disfunción", engine.computeSafeCorrection("disfuncion", "tiene"))
        assertEquals("automáticamente", engine.computeSafeCorrection("automaticamente", "pone"))
        assertEquals("fíjese", engine.computeSafeCorrection("fijese", "profe"))
        assertEquals("comentó", engine.computeSafeCorrection("comento", "que"))
    }

    @Test
    fun testAutoOpeningPunctuation() {
        val engine = SpanishTextEngine(null)
        val res = engine.applyAutoOpeningPunctuation("Hola. como estas", '?')
        assertEquals("Hola. ¿Cómo estas?", res)
    }

    @Test
    fun testContextualNextWordPrediction() {
        val engine = SpanishTextEngine(null)
        val preds = engine.getPredictions("", "al")
        assertEquals("rato", preds.first())
    }
}
