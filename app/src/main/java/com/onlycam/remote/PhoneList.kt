package com.onlycam.remote

data class Phone(val id: String, val name: String, val connected: Boolean)

/**
 * Camera phones that the remote knows.
 *
 * A phone enters the list when it subscribes to the key reports. A paired phone does not
 * subscribe again at later connections, so the list must survive an app restart: see [save] and [load].
 */
class PhoneList {
    private val phones = LinkedHashMap<String, Phone>()

    fun all(): List<Phone> = phones.values.toList()

    /** Ids of the phones that can receive a press now. */
    fun targets(): List<String> = phones.values.filter { it.connected }.map { it.id }

    /** A device connected. Returns false for a device that is not a known camera phone. */
    fun connected(id: String, name: String?): Boolean {
        val phone = phones[id] ?: return false
        phones[id] = phone.copy(name = clean(name) ?: phone.name, connected = true)
        return true
    }

    /** A device asked for key reports, so it is a camera phone. */
    fun subscribed(id: String, name: String?) {
        phones[id] = Phone(id, clean(name) ?: phones[id]?.name ?: id, connected = true)
    }

    fun disconnected(id: String) {
        phones[id]?.let { phones[id] = it.copy(connected = false) }
    }

    /** Removes a phone from the list. It gets no more presses. */
    fun forget(id: String) {
        phones.remove(id)
    }

    fun save(): String = phones.values.joinToString("\n") { "${it.id}\t${it.name}" }

    fun load(text: String) {
        phones.clear()
        for (line in text.lines()) {
            val parts = line.split("\t", limit = 2)
            val id = parts[0]
            if (id.isBlank()) continue
            phones[id] = Phone(id, parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: id, connected = false)
        }
    }

    // Tabs and line breaks separate the fields in save(), so a name must not contain them.
    private fun clean(name: String?): String? =
        name?.replace(Regex("\\p{Cntrl}"), " ")?.trim()?.takeIf { it.isNotEmpty() }
}
