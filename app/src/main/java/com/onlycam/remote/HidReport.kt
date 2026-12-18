package com.onlycam.remote

/** Bytes of the shutter remote that the camera phones see. No Android types, so unit tests can run it. */
object HidReport {
    private const val REPORT_ID: Byte = 1

    /**
     * HID report descriptor: a consumer control with two 1-bit keys.
     * Bit 0 is Volume Up, bit 1 is Volume Down, the other 6 bits are padding.
     */
    val REPORT_MAP: ByteArray = bytes(
        0x05, 0x0C, // Usage Page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1, 0x01, // Collection (Application)
        0x85, 0x01, //   Report ID (1)
        0x15, 0x00, //   Logical Minimum (0)
        0x25, 0x01, //   Logical Maximum (1)
        0x75, 0x01, //   Report Size (1 bit)
        0x95, 0x02, //   Report Count (2)
        0x09, 0xE9, //   Usage (Volume Increment)
        0x09, 0xEA, //   Usage (Volume Decrement)
        0x81, 0x02, //   Input (Data, Variable, Absolute)
        0x95, 0x06, //   Report Count (6)
        0x81, 0x03, //   Input (Constant) padding
        0xC0,       // End Collection
    )

    /** Report value while the Volume Up key is down. The report ID is not part of the value. */
    val KEY_DOWN: ByteArray = bytes(0x01)

    /** Report value with all keys released. */
    val KEY_UP: ByteArray = bytes(0x00)

    /** HID version 1.11, no country code, flag "normally connectable". */
    val HID_INFORMATION: ByteArray = bytes(0x11, 0x01, 0x00, 0x02)

    /** Report Reference descriptor: report ID 1, type 1 (input). */
    val REPORT_REFERENCE: ByteArray = byteArrayOf(REPORT_ID, 0x01)

    /** Report protocol mode. */
    val PROTOCOL_MODE: ByteArray = bytes(0x01)

    /** PnP ID: source Bluetooth SIG, vendor 0xFFFF (no vendor), product 0x0001, version 0x0100. */
    val PNP_ID: ByteArray = bytes(0x01, 0xFF, 0xFF, 0x01, 0x00, 0x00, 0x01)

    /** Part of [value] that a read request with [offset] must receive, or null for an offset past the end. */
    fun slice(value: ByteArray, offset: Int): ByteArray? =
        if (offset < 0 || offset > value.size) null else value.copyOfRange(offset, value.size)

    /**
     * Messages for one press on the phones in [ids].
     * All key down messages go first, so the phones start as near to each other as the radio permits.
     */
    fun pressSequence(ids: List<String>): List<Pair<String, ByteArray>> =
        ids.map { it to KEY_DOWN } + ids.map { it to KEY_UP }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
