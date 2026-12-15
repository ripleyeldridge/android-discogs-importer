package com.discogsimporter.feature.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanResultGateTest {
    @Test
    fun `multiple-code frames wait for user to isolate one barcode`() {
        val gate = ScanResultGate()
        val results = mutableListOf<String>()
        val statuses = mutableListOf<ScanStatus>()
        gate.accept(listOf("012345678905", "96385074"), { results.add(it) }, { statuses.add(it) })
        assertEquals(emptyList<String>(), results)
        assertEquals(listOf(ScanStatus.MULTIPLE), statuses)
        gate.accept(listOf("96385074"), { results.add(it) }, { statuses.add(it) })
        assertEquals(listOf("96385074"), results)
    }

    @Test
    fun `repeated detections emit one callback until scanner reopens`() {
        val gate = ScanResultGate()
        val results = mutableListOf<String>()
        repeat(5) { gate.accept(listOf("96385074"), { results.add(it) }, {}) }
        gate.accept(listOf("012345678905"), { results.add(it) }, {})
        assertEquals(listOf("96385074"), results)
    }

    @Test
    fun `empty frames are harmless and duplicate detections are one code`() {
        val gate = ScanResultGate()
        val results = mutableListOf<String>()
        val statuses = mutableListOf<ScanStatus>()
        gate.accept(emptyList(), { results.add(it) }, { statuses.add(it) })
        gate.accept(listOf("96385074", "96385074"), { results.add(it) }, { statuses.add(it) })
        assertEquals(listOf(ScanStatus.AIM), statuses)
        assertEquals(listOf("96385074"), results)
    }
}
