package cl.kadmiel.controlador;

import android.media.midi.MidiDeviceService;
import android.media.midi.MidiDeviceStatus;
import android.media.midi.MidiReceiver;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Al conectarse mueve el control 74 y deja una nota pulsada, con mensajes partidos como los de un equipo real. */
public class Controlador extends MidiDeviceService {
    private int abiertos;

    @Override public MidiReceiver[] onGetInputPortReceivers() { return new MidiReceiver[0]; }

    @Override public void onDeviceStatusChanged(MidiDeviceStatus s) {
        Log.i("AuroraMidi", "puertos abiertos: " + s.getOutputPortOpenCount(0));
        int antes = abiertos;
        abiertos = s.getOutputPortOpenCount(0);
        if (antes > 0 || abiertos == 0) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                MidiReceiver r = getOutputPortReceivers()[0];
                r.send(new byte[] {(byte) 0xB0, 74, 20, 74, 100}, 0, 5);
                r.send(new byte[] {(byte) 0x90, 60}, 0, 2);
                r.send(new byte[] {110}, 0, 1);
                Log.i("AuroraMidi", "enviado");
            } catch (java.io.IOException e) { throw new RuntimeException(e); }
        }, 2000);
    }
}
