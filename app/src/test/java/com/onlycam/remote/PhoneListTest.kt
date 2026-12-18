package com.onlycam.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneListTest {
    @Test
    fun unknownDeviceThatConnectsIsNotACameraPhone() {
        val phones = PhoneList()
        assertFalse(phones.connected("AA", "Earbuds"))
        assertEquals(emptyList<Phone>(), phones.all())
    }

    @Test
    fun deviceThatSubscribesBecomesATarget() {
        val phones = PhoneList()
        phones.subscribed("AA", "iPhone of Lan")
        assertEquals(listOf(Phone("AA", "iPhone of Lan", true)), phones.all())
        assertEquals(listOf("AA"), phones.targets())
    }

    @Test
    fun disconnectedPhoneStaysInTheListButIsNoTarget() {
        val phones = PhoneList()
        phones.subscribed("AA", "Pixel")
        phones.subscribed("BB", "iPhone")
        phones.disconnected("AA")
        assertEquals(listOf("BB"), phones.targets())
        assertEquals(listOf("AA", "BB"), phones.all().map { it.id })
    }

    @Test
    fun knownPhoneIsATargetAgainWhenItConnectsWithoutASubscribe() {
        val phones = PhoneList()
        phones.subscribed("AA", "Pixel")
        phones.disconnected("AA")
        assertTrue(phones.connected("AA", null))
        assertEquals(listOf(Phone("AA", "Pixel", true)), phones.all())
    }

    @Test
    fun phoneWithoutANameShowsItsId() {
        val phones = PhoneList()
        phones.subscribed("AA", null)
        phones.subscribed("BB", "  ")
        assertEquals(listOf("AA", "BB"), phones.all().map { it.name })
    }

    @Test
    fun laterNameReplacesTheId() {
        val phones = PhoneList()
        phones.subscribed("AA", null)
        phones.connected("AA", "Pixel")
        assertEquals("Pixel", phones.all().single().name)
    }

    @Test
    fun savedListLoadsWithAllPhonesDisconnected() {
        val phones = PhoneList()
        phones.subscribed("AA", "Pixel 8")
        phones.subscribed("BB", "Lan's\tiPhone\n")
        val restored = PhoneList().apply { load(phones.save()) }
        assertEquals(
            listOf(Phone("AA", "Pixel 8", false), Phone("BB", "Lan's iPhone", false)),
            restored.all(),
        )
        assertEquals(emptyList<String>(), restored.targets())
    }

    @Test
    fun forgottenPhoneLeavesTheList() {
        val phones = PhoneList()
        phones.subscribed("AA", "Pixel")
        phones.subscribed("BB", "iPhone")
        phones.forget("AA")
        assertEquals(listOf(Phone("BB", "iPhone", true)), phones.all())
        assertEquals(listOf("BB"), phones.targets())
        assertFalse(phones.connected("AA", "Pixel"))
    }

    @Test
    fun emptyTextLoadsAnEmptyList() {
        assertEquals(emptyList<Phone>(), PhoneList().apply { load("") }.all())
    }
}
