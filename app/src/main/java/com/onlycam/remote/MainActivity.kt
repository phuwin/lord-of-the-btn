package com.onlycam.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The screen. The Bluetooth remote and the phone list are in [Remote]. */
class MainActivity : Activity(), Remote.View {

    private var askedPermission = false

    private lateinit var countPill: TextView
    private lateinit var problemCard: LinearLayout
    private lateinit var problemText: TextView
    private lateinit var problemAction: TextView
    private lateinit var recordButton: FrameLayout
    private lateinit var eye: EyeView
    private lateinit var ring: RingView
    private lateinit var hintCard: TextView
    private lateinit var listTitle: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Remote.load(this)
        setContentView(buildScreen())
        render()
    }

    override fun onResume() {
        super.onResume()
        Remote.view = this
        tryStart()
        render()
    }

    override fun onPause() {
        super.onPause()
        if (Remote.view === this) Remote.view = null
    }

    override fun onDestroy() {
        // A new screen for a setting change keeps the remote. Only a real exit stops it.
        if (isFinishing) Remote.stop()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        tryStart()
    }

    // ---- Start checks ----

    @SuppressLint("MissingPermission")
    private fun tryStart() {
        if (Remote.running) return

        val missing = neededPermissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            if (!askedPermission) {
                askedPermission = true
                requestPermissions(missing.toTypedArray(), 1)
            } else {
                showProblem("The Bluetooth permission is not given.", "Open settings") {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    )
                }
            }
            return
        }

        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            showProblem("This phone has no Bluetooth.")
            return
        }
        if (!adapter.isEnabled) {
            showProblem("Bluetooth is off.", "Turn on") {
                startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
            return
        }
        if (adapter.bluetoothLeAdvertiser == null) {
            showProblem("This phone does not support the remote role. Use a different Android phone as the remote.")
            return
        }

        showProblem(null)
        Remote.start(this, adapter.name)
    }

    private fun neededPermissions(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyList()
        }

    // ---- Remote events ----

    override fun onRemoteChanged() {
        render()
    }

    override fun onRemoteError(message: String) {
        showProblem(message, "Try again") { tryStart() }
        render()
    }

    private fun pressAll() {
        if (!Remote.pressAll()) return
        recordButton.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        render()
    }

    // ---- Screen ----

    private fun buildScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), 0)
        }

        // Header: app name.
        root.addView(titleLine("Lord of the Buttons", 32, GOLD), LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(titleLine("One button to rule them all", 18, GOLD_DIM), LinearLayout.LayoutParams(MATCH, WRAP))

        // Problem card: shows a start problem and one button that corrects it.
        problemCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(PROBLEM_CARD, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE
        }
        problemText = text("", 15f, TEXT)
        problemAction = pill("", RED_SOFT)
        problemCard.addView(problemText)
        problemCard.addView(problemAction, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(12) })
        root.addView(problemCard, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })

        // Record button: gold ring around an eye of fire.
        eye = EyeView(this)
        ring = RingView(this, dp(24).toFloat())
        recordButton = FrameLayout(this).apply {
            contentDescription = "Record"
            setOnClickListener { pressAll() }
            addView(ring, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(eye, FrameLayout.LayoutParams(dp(CORE_DP), dp(CORE_DP), Gravity.CENTER))
        }
        root.addView(
            recordButton,
            LinearLayout.LayoutParams(dp(RING_DP), dp(RING_DP)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(48)
            },
        )

        // Camera phones.
        // List title on the left, connection count next to it.
        listTitle = text("Nazguls", 18f, GOLD_DIM).apply { typeface = resources.getFont(R.font.ringbearer) }
        countPill = text("", 13f, MUTED, bold = true).apply {
            background = shape(CARD, 100)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val listHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(listTitle)
            addView(countPill, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(12) })
        }
        hintCard = text("", 15f, TEXT).apply {
            background = shape(CARD, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(20))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(hintCard)
            addView(list)
        }
        root.addView(listHeader, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(32); bottomMargin = dp(10) })
        root.addView(
            ScrollView(this).apply {
                isVerticalScrollBarEnabled = false
                addView(content)
            },
            LinearLayout.LayoutParams(MATCH, 0, 1f),
        )
        // fitsSystemWindows replaces the padding of its view, so a wrapper takes the system bars.
        return FrameLayout(this).apply {
            fitsSystemWindows = true
            setBackgroundColor(BACKGROUND)
            addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    private fun render() {
        val all = Remote.phones.all()
        val targets = Remote.phones.targets()
        val canPress = Remote.running && targets.isNotEmpty()

        countPill.text = if (all.isEmpty()) "No phones" else "${targets.size}/${all.size} connected"
        countPill.setTextColor(
            when {
                all.isEmpty() || targets.isEmpty() -> MUTED
                targets.size == all.size -> GREEN
                else -> AMBER
            }
        )

        recordButton.isEnabled = canPress
        recordButton.alpha = if (canPress) 1f else 0.3f
        eye.recording = Remote.recording
        ring.recording = Remote.recording

        hintCard.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        hintCard.text = if (!Remote.advertising) {
            "The remote is not visible to other phones yet."
        } else {
            "Add a camera phone\n" +
                "1. On the camera phone, open the Bluetooth settings.\n" +
                "2. Select \"${Remote.name ?: "this phone"}\" and accept the pair request.\n" +
                "3. Open the camera app in video mode."
        }

        list.removeAllViews()
        all.forEachIndexed { index, phone ->
            list.addView(row(phone, index), LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) })
        }
    }

    /** One camera phone as a ringwraith. Its place in the list gives it its title. */
    private fun row(phone: Phone, index: Int): View {
        val burning = phone.connected && Remote.recording
        val row = FireRow(this, burning, index, dp(16).toFloat()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(CARD, 16)
            setPadding(dp(16), dp(14), dp(12), dp(14))
            // A tap sends one press to this phone only, as a test of its connection.
            if (phone.connected && Remote.running) {
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    (it as FireRow).flash()
                    Remote.press(phone.id)
                }
            }
        }
        val wraith = WraithView(this, phone.connected, burning)
        val title = WRAITHS.getOrElse(index) { "Wraith ${index + 1}" }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(
            // The text shrinks, so a long name fits next to the remove button.
            titleLine(title, 18, if (phone.connected) GOLD else MUTED),
        )
        labels.addView(text(phone.name, 12f, MUTED).apply { maxLines = 1 })
        if (!phone.connected) labels.addView(text("Lost in shadow. No connection", 13f, RED_SOFT))
        row.addView(wraith, LinearLayout.LayoutParams(dp(60), dp(72)).apply { marginEnd = dp(14) })
        row.addView(labels, LinearLayout.LayoutParams(0, WRAP, 1f))
        // A push to the side removes the phone. This works also without a connection.
        row.setOnTouchListener(SwipeToRemove { confirmRemove(phone, title) })
        return row
    }

    // A removed phone comes back only after a new pair procedure, so ask first.
    private fun confirmRemove(phone: Phone, title: String) {
        AlertDialog.Builder(this)
            .setTitle("Remove $title?")
            .setMessage("${phone.name} gets no more presses. To add it again, forget the remote in the Bluetooth settings of that phone, then pair again.")
            .setPositiveButton("Remove") { _, _ -> Remote.forget(phone.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showProblem(message: String?, action: String? = null, onAction: (() -> Unit)? = null) {
        problemCard.visibility = if (message == null) View.GONE else View.VISIBLE
        problemText.text = message ?: ""
        problemAction.text = action ?: ""
        problemAction.visibility = if (action == null) View.GONE else View.VISIBLE
        problemAction.setOnClickListener { onAction?.invoke() }
    }

    // ---- View helpers ----

    private fun text(value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    /** One line in the Ringbearer font. The text shrinks when the line is too narrow. */
    private fun titleLine(value: String, maxSp: Int, color: Int): TextView =
        text(value, maxSp.toFloat(), color).apply {
            typeface = resources.getFont(R.font.ringbearer)
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(8, maxSp, 1, TypedValue.COMPLEX_UNIT_SP)
        }

    /** Small outlined button. */
    private fun pill(value: String, color: Int): TextView =
        text(value, 14f, color, bold = true).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), OUTLINE)
            }
            setPadding(dp(18), dp(9), dp(18), dp(9))
        }

    private fun shape(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        const val RING_DP = 204
        const val CORE_DP = 132

        val BACKGROUND = Color.rgb(0x0A, 0x1F, 0x15)
        val CARD = Color.rgb(0x13, 0x30, 0x22)
        val GOLD = Color.rgb(0xE6, 0xC3, 0x5C)
        val GOLD_DIM = Color.rgb(0x9C, 0x84, 0x45)

        /**
         * Titles for the camera phones, in list sequence. There are nine ringwraiths.
         * Tolkien named only Khamul. The last seven names are from the Middle-earth
         * Role Playing game. The font has no letters with accents.
         */
        val WRAITHS = listOf(
            "The Witch-king",
            "Khamul the Easterling",
            "Dwar of Waw",
            "Indur Dawndeath",
            "Akhorahil the Blind",
            "Hoarmurath of Dir",
            "Adunaphel the Quiet",
            "Ren the Unclean",
            "Uvatha the Horseman",
        )
        val PROBLEM_CARD = Color.rgb(0x2B, 0x15, 0x17)
        val OUTLINE = Color.rgb(0x3A, 0x3A, 0x40)
        val TEXT = Color.rgb(0xF5, 0xF5, 0xF7)
        val MUTED = Color.rgb(0x8E, 0x8E, 0x93)
        val RED = Color.rgb(0xFF, 0x3B, 0x30)
        val RED_SOFT = Color.rgb(0xFF, 0x6B, 0x62)
        val GREEN = Color.rgb(0x34, 0xC7, 0x59)
        val AMBER = Color.rgb(0xFF, 0x9F, 0x0A)
    }
}
