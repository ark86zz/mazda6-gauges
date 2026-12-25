package pl.mazdagauges

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.sin

/** null = auto nie udostępnia tej wartości. */
data class CarData(
    val speed: Int? = null,
    val rpm: Int? = null,
    val powerKw: Double? = null,
    val powerEstimated: Boolean = false,
    val volts: Double? = null,
    val fuelLh: Double? = null,
    val status: String = "Łączenie…",
)

class ObdSource(private val ctx: Context, private val onData: (CarData) -> Unit) {
    @Volatile private var worker: Thread? = null
    @Volatile private var socket: BluetoothSocket? = null
    private val main = Handler(Looper.getMainLooper())

    fun start() {
        stop()
        val prefs = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        worker = thread(start = false) {
            if (prefs.getBoolean("demo", true)) demo()
            else real(prefs.getString("mac", null), prefs.getBoolean("diesel", false))
        }.also { it.start() }
    }

    fun stop() {
        worker?.interrupt()
        worker = null
        runCatching { socket?.close() }
    }

    private fun alive() = worker === Thread.currentThread()
    private fun emit(d: CarData) {
        val me = Thread.currentThread()
        main.post { if (worker === me) onData(d) }
    }
    private fun pause(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) {}

    private fun demo() {
        var t = 0.0
        while (alive()) {
            val w = (sin(t) + 1) / 2
            emit(CarData((30 + 110 * w).toInt(), (900 + 4200 * w).toInt(), 10 + 100 * w,
                false, 14.2, 1.5 + 12 * w, "DEMO"))
            t += 0.08
            pause(100)
        }
    }

    @SuppressLint("MissingPermission")
    private fun real(mac: String?, diesel: Boolean) {
        if (mac == null) return emit(CarData(status = "Wybierz adapter w telefonie"))
        while (alive()) {
            try {
                val device = ctx.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(mac)
                val s = device.createRfcommSocketToServiceRecord(
                    UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
                socket = s
                s.connect()
                listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0").forEach { send(s, it) }
                poll(s, diesel)
            } catch (e: Exception) {
                if (alive()) emit(CarData(status = "Brak połączenia z OBD"))
            } finally {
                runCatching { socket?.close() }
            }
            pause(3000)
        }
    }

    private fun send(s: BluetoothSocket, cmd: String): String {
        s.outputStream.write("$cmd\r".toByteArray())
        val out = StringBuilder()
        val deadline = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < deadline) {
            if (s.inputStream.available() > 0) {
                val c = s.inputStream.read()
                if (c < 0 || c.toChar() == '>') return out.toString()
                out.append(c.toChar())
            } else Thread.sleep(2)
        }
        throw java.io.IOException("timeout")
    }

    private val misses = HashMap<String, Int>()

    /** Zwraca bajty odpowiedzi trybu 01 albo null. */
    private fun pid(s: BluetoothSocket, id: String, bytes: Int): IntArray? {
        if ((misses[id] ?: 0) >= 5) return null
        val r = send(s, "01$id").replace(" ", "")
        val line = r.split('\r', '\n').firstOrNull { it.startsWith("41$id") && it.length >= 4 + bytes * 2 }
        if (line == null) {
            misses[id] = (misses[id] ?: 0) + 1
            return null
        }
        misses[id] = 0
        return IntArray(bytes) { line.substring(4 + it * 2, 6 + it * 2).toInt(16) }
    }

    private fun IntArray.word() = this[0] * 256 + this[1]

    private fun poll(s: BluetoothSocket, diesel: Boolean) {
        misses.clear()
        var n = 0
        var volts: Double? = null
        var refTorque: Int? = null
        while (alive()) {
            val rpm = pid(s, "0C", 2)?.let { it.word() / 4 }
            val speed = pid(s, "0D", 1)?.get(0)
            if (n % 20 == 0) {
                volts = send(s, "ATRV").trim().removeSuffix("V").toDoubleOrNull()
                if (refTorque == null) refTorque = pid(s, "63", 2)?.word()
            }
            val maf = if (diesel) null else pid(s, "10", 2)?.let { it.word() / 100.0 }

            // Moc: z momentu obrotowego ECU, a gdy go brak - szacunek z przepływu powietrza.
            val torquePct = if (refTorque != null) pid(s, "62", 1)?.let { it[0] - 125 } else null
            var estimated = false
            val kw = if (torquePct != null && rpm != null) {
                maxOf(0.0, torquePct / 100.0 * refTorque!! * rpm / 9549.0)
            } else maf?.let { estimated = true; it * 0.95 }

            // Paliwo: PID 5E, a dla benzyny zapasowo z MAF i lambdy.
            var fuel = pid(s, "5E", 2)?.let { it.word() / 20.0 }
            if (fuel == null && maf != null) {
                val lambda = pid(s, "44", 2)?.let { it.word() * 2.0 / 65536 }?.takeIf { it > 0.5 } ?: 1.0
                val cut = pid(s, "03", 2)?.get(0) == 4 && (pid(s, "04", 1)?.get(0) ?: 255) < 13
                fuel = if (cut) 0.0 else maf * 3600 / (14.7 * lambda * 745)
            }
            val status = if (rpm == null) "Włącz silnik / zapłon" else "OBD"
            emit(CarData(speed, rpm, kw, estimated, volts, fuel, status))
            // Silnik wyłączony: ponów próbę dla PID-ów uznanych za niedostępne.
            if (rpm == null || rpm == 0) { misses.clear(); pause(1000) }
            n++
        }
    }
}
