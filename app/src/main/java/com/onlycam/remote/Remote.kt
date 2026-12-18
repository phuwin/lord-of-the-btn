package com.onlycam.remote

import android.content.Context

/**
 * The one remote of the app process. The screen can go away and come back,
 * but the Bluetooth remote and its connections stay here. A second remote in
 * the same process gives the camera phones a second key service that they do
 * not listen to, and then a press does nothing.
 */
object Remote : HidPeripheral.Listener {

    interface View {
        fun onRemoteChanged()
        fun onRemoteError(message: String)
    }

    val phones = PhoneList()
    var view: View? = null

    /** The camera phones send nothing back, so this is an estimate that flips on each press. */
    var recording = false
        private set
    var advertising = false
        private set
    var name: String? = null
        private set
    val running: Boolean get() = peripheral != null

    private var peripheral: HidPeripheral? = null
    private var appContext: Context? = null

    /** The take status before the last press on all phones. Null after a press on one phone. */
    private var beforePress: Boolean? = null

    fun load(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        phones.load(prefs()?.getString(PREF_PHONES, "") ?: "")
    }

    /** The caller must hold the Bluetooth permissions. */
    fun start(context: Context, remoteName: String?) {
        if (peripheral != null) return
        name = remoteName
        val created = HidPeripheral(context.applicationContext, this)
        peripheral = created
        created.start()
    }

    fun stop() {
        peripheral?.stop()
        peripheral = null
        advertising = false
        recording = false
        for (phone in phones.all()) phones.disconnected(phone.id)
    }

    /** Sends one press to all connected camera phones. Returns false when there is none. */
    fun pressAll(): Boolean {
        val targets = phones.targets()
        if (peripheral == null || targets.isEmpty()) return false
        // Set the status first, because a lost remote puts the old status back during the press.
        beforePress = recording
        recording = !recording
        peripheral?.press(targets)
        return true
    }

    /**
     * Sends one press to one camera phone. This tests the connection, and it
     * corrects a phone that is out of step. It does not change the take status.
     */
    fun press(id: String) {
        beforePress = null
        peripheral?.press(listOf(id))
    }

    /** Removes one camera phone from the list. Its Bluetooth pairing stays. */
    fun forget(id: String) {
        phones.forget(id)
        save()
        view?.onRemoteChanged()
    }

    // ---- Remote events ----

    override fun onAdvertising() {
        advertising = true
        view?.onRemoteChanged()
    }

    override fun onConnected(id: String, name: String?) {
        if (phones.connected(id, name)) save()
        view?.onRemoteChanged()
    }

    override fun onSubscribed(id: String, name: String?) {
        phones.subscribed(id, name)
        save()
        view?.onRemoteChanged()
    }

    override fun onDisconnected(id: String) {
        phones.disconnected(id)
        view?.onRemoteChanged()
    }

    override fun onError(message: String) {
        stop()
        view?.onRemoteError(message)
    }

    // The press did not arrive, so the take status goes back. A new remote replaces the dead one.
    override fun onLost() {
        val context = appContext ?: return
        val status = beforePress ?: recording
        val remoteName = name
        stop()
        recording = status
        start(context, remoteName)
        view?.onRemoteChanged()
    }

    private fun save() {
        prefs()?.edit()?.putString(PREF_PHONES, phones.save())?.apply()
    }

    // The same file that the screen used before, so the saved phones stay.
    private fun prefs() = appContext?.getSharedPreferences("MainActivity", Context.MODE_PRIVATE)

    private const val PREF_PHONES = "phones"
}
