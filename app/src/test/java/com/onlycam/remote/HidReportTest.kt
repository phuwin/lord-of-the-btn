package com.onlycam.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HidReportTest {
    @Test
    fun reportMapIsOneConsumerCollectionWithVolumeUpInBitZero() {
        val map = HidReport.REPORT_MAP.map { it.toInt() and 0xFF }
        assertEquals(listOf(0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01), map.take(6))
        assertEquals(0xC0, map.last())
        // Volume Increment (0xE9) is the first usage, so it is bit 0 of the report.
        assertEquals(listOf(0x09, 0xE9, 0x09, 0xEA), map.subList(16, 20))
    }

    @Test
    fun reportIsOneByte() {
        // 2 key bits and 6 padding bits.
        assertArrayEquals(byteArrayOf(1), HidReport.KEY_DOWN)
        assertArrayEquals(byteArrayOf(0), HidReport.KEY_UP)
    }

    @Test
    fun reportReferencePointsToInputReportOne() {
        assertArrayEquals(byteArrayOf(1, 1), HidReport.REPORT_REFERENCE)
        assertEquals(0x85.toByte(), HidReport.REPORT_MAP[6])
        assertEquals(1.toByte(), HidReport.REPORT_MAP[7])
    }

    @Test
    fun sliceSuppliesTheRestOfALongRead() {
        val value = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(value, HidReport.slice(value, 0))
        assertArrayEquals(byteArrayOf(3, 4), HidReport.slice(value, 2))
        assertArrayEquals(byteArrayOf(), HidReport.slice(value, 4))
        assertNull(HidReport.slice(value, 5))
        assertNull(HidReport.slice(value, -1))
    }

    @Test
    fun pressSendsAllKeyDownsBeforeTheFirstKeyUp() {
        val sequence = HidReport.pressSequence(listOf("a", "b"))
        assertEquals(listOf("a", "b", "a", "b"), sequence.map { it.first })
        assertEquals(listOf(1, 1, 0, 0), sequence.map { it.second[0].toInt() })
    }

    @Test
    fun pressForNoPhoneSendsNothing() {
        assertEquals(emptyList<Pair<String, ByteArray>>(), HidReport.pressSequence(emptyList()))
    }
}
