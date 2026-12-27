import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;

/**
 * Toca con varios dedos a la vez, o mantiene teclas de un teclado, en un Android emulado. "adb shell input" solo tiene un dedo.
 * Se queda en cada posición hasta que le llega una línea, para poder mirar la pantalla mientras tanto.
 *
 * dedos y corrimiento x1 x2 x3...   posa los dedos juntos, los desliza y los levanta
 * cortar y corrimiento x1 x2 x3...  lo mismo, pero el sistema le quita el toque a la app
 * doble y 0 x                        dos toques seguidos con un dedo
 * teclas c1 c2 c3...                códigos de lugar de las teclas (scancode)
 */
public class Dedos {
    static Object entrada; static Method inyectar;

    static void mandar(InputEvent e) throws Exception {
        if (!(Boolean) inyectar.invoke(entrada, e, 2)) System.out.println("rechazado " + e);
    }

    static void toque(long t0, int accion, float[] x, float y, int n) throws Exception {
        MotionEvent.PointerProperties[] p = new MotionEvent.PointerProperties[n]; MotionEvent.PointerCoords[] c = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            p[i] = new MotionEvent.PointerProperties(); p[i].id = i; p[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            c[i] = new MotionEvent.PointerCoords(); c[i].x = x[i]; c[i].y = y; c[i].pressure = 1; c[i].size = 1;
        }
        mandar(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), accion, n, p, c, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0));
    }

    static void espera(String t) throws Exception { System.out.println(t); System.out.flush(); while (System.in.read() != '\n') {} }

    public static void main(String[] a) throws Exception {
        Class<?> k;
        try { k = Class.forName("android.hardware.input.InputManagerGlobal"); } catch (ClassNotFoundException e) { k = Class.forName("android.hardware.input.InputManager"); }
        entrada = k.getMethod("getInstance").invoke(null); inyectar = k.getMethod("injectInputEvent", InputEvent.class, int.class);
        long t0 = SystemClock.uptimeMillis();
        if (a[0].equals("teclas")) {
            for (int accion = 0; accion < 2; accion++) {
                for (int i = 1; i < a.length; i++) mandar(new KeyEvent(t0, SystemClock.uptimeMillis(), accion, KeyEvent.KEYCODE_UNKNOWN, 0, 0, -1, Integer.parseInt(a[i]), 0, InputDevice.SOURCE_KEYBOARD));
                if (accion == 0) espera("abajo");
            }
            return;
        }
        float y = Float.parseFloat(a[1]), dx = Float.parseFloat(a[2]); int n = a.length - 3; float[] x = new float[n];
        for (int i = 0; i < n; i++) x[i] = Float.parseFloat(a[3 + i]);
        if (a[0].equals("doble")) {
            // Cada evento lleva la hora que le toca, aunque el emulador se demore en entregarlo.
            for (int v = 0; v < 2; v++) for (int s = 0; s < 2; s++) {
                long abajo = t0 + v * 150, hora = abajo + s * 50; while (SystemClock.uptimeMillis() < hora) Thread.sleep(2);
                MotionEvent m = MotionEvent.obtain(abajo, hora, s == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, x[0], y, 0); m.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                if (!(Boolean) inyectar.invoke(entrada, m, 0)) System.out.println("rechazado " + m);
            }
            espera("abajo"); return;
        }
        for (int i = 0; i < n; i++) toque(t0, i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, x, y, i + 1);
        espera("abajo");
        for (int s = 0; s < 30; s++) { for (int i = 0; i < n; i++) x[i] += dx / 30; toque(t0, MotionEvent.ACTION_MOVE, x, y, n); Thread.sleep(16); }
        if (a[0].equals("cortar")) { toque(t0, MotionEvent.ACTION_CANCEL, x, y, n); return; }
        espera("deslizados");
        for (int i = n - 1; i >= 0; i--) toque(t0, i == 0 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, x, y, i + 1);
    }
}
