package cl.kadmiel.auroralab

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Abre solo cualquier controlador que se conecte, por USB o Bluetooth ya emparejado. */
class EntradaMidi(contexto: Context, private val motor: MotorNativo, private val alCambiar: (nombres: List<String>, seFue: Boolean) -> Unit) {
    private val gestor = contexto.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val hilo = Handler(Looper.getMainLooper())
    private val abiertos = LinkedHashMap<Int, MidiDevice>()
    private val puertos = HashMap<Int, List<MidiOutputPort>>()
    private val pedidos = HashSet<Int>()

    private val receptor = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            motor.midi(msg, offset, count)
        }
    }
    private val aviso = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(d: MidiDeviceInfo) = abrir(d)
        override fun onDeviceRemoved(d: MidiDeviceInfo) {
            pedidos.remove(d.id)
            puertos.remove(d.id)?.forEach { runCatching { it.close() } }
            abiertos.remove(d.id)?.let { runCatching { it.close() } }
            avisar(true)
        }
    }

    @Suppress("DEPRECATION")
    fun iniciar() {
        val g = gestor ?: return
        g.registerDeviceCallback(aviso, hilo)
        g.devices.forEach(::abrir)
    }

    fun terminar() {
        gestor?.unregisterDeviceCallback(aviso)
        puertos.values.flatten().forEach { runCatching { it.close() } }
        puertos.clear()
        abiertos.values.forEach { runCatching { it.close() } }
        abiertos.clear()
        pedidos.clear()
    }

    private fun abrir(info: MidiDeviceInfo) {
        if (info.outputPortCount == 0 || !pedidos.add(info.id)) return
        gestor?.openDevice(info, { d ->
            if (d == null || info.id !in pedidos) { d?.close(); pedidos.remove(info.id); return@openDevice }
            abiertos[info.id] = d
            puertos[info.id] = (0 until info.outputPortCount).mapNotNull { p -> d.openOutputPort(p)?.also { it.connect(receptor) } }
            if (puertos[info.id].isNullOrEmpty()) Log.w("AuroraLab", "El controlador no entregó ningún puerto")
            avisar(false)
        }, hilo)
    }

    private fun avisar(seFue: Boolean) = alCambiar(abiertos.values.map { d ->
        val p = d.info.properties
        p.getString(MidiDeviceInfo.PROPERTY_NAME) ?: p.getString(MidiDeviceInfo.PROPERTY_PRODUCT) ?: tr("Controlador MIDI")
    }, seFue)
}
