package pl.mazdagauges

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*

/** Ustawienia na telefonie: adapter, rodzaj paliwa, tryb demo. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
        else buildUi()
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) = buildUi()

    @SuppressLint("MissingPermission")
    private fun buildUi() {
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        fun check(label: String, key: String, def: Boolean) = root.addView(CheckBox(this).apply {
            text = label
            isChecked = prefs.getBoolean(key, def)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
        })
        check("Tryb demo (bez adaptera)", "demo", true)
        check("Silnik Diesla (SKYACTIV-D)", "diesel", false)

        val status = TextView(this)
        fun show() { status.text = "Adapter: ${prefs.getString("name", "nie wybrano")}" }
        show()
        root.addView(status)

        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val devices = try { adapter?.bondedDevices?.toList().orEmpty() } catch (e: SecurityException) { emptyList() }
        if (devices.isEmpty()) root.addView(TextView(this).apply {
            text = "Najpierw sparuj ELM327 w ustawieniach Bluetooth i zezwól na dostęp."
        })
        devices.forEach { d ->
            root.addView(Button(this).apply {
                text = d.name ?: d.address
                setOnClickListener {
                    prefs.edit().putString("mac", d.address).putString("name", text.toString()).apply()
                    show()
                }
            })
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
