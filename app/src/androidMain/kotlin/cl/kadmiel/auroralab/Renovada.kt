package cl.kadmiel.auroralab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas

/** Android llama aquí, ya con la versión nueva, cuando termina de reemplazar la app. No la deja abrirse sola, así que se avisa: al tocarlo, se abre. */
class Renovada : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        // Solo si la actualización se pidió desde la app.
        val a = c.getSharedPreferences("instalar", Context.MODE_PRIVATE)
        if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED || a.getString("clave", null) == null) return
        Idioma.poner(a.getString("idioma", null) ?: "es")
        val n = c.getSystemService(NotificationManager::class.java) ?: return
        n.createNotificationChannel(NotificationChannel(CANAL, tr("Actualizaciones"), NotificationManager.IMPORTANCE_HIGH))
        n.notify(AVISO, Notification.Builder(c, CANAL).setSmallIcon(R.drawable.aviso).setLargeIcon(icono(c, 192)).setColor(0xFF2DD4BF.toInt()).setAutoCancel(true)
            .setContentTitle(tr("AuroraLab {0} instalada", BuildConfig.VERSION_NAME.substringBefore('-'))).setContentText(tr("Toca aquí para abrirla"))
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PendingIntent.FLAG_IMMUTABLE)).build())
    }
    companion object {
        const val CANAL = "actualizaciones"; const val AVISO = 1
        /** El ícono de la app como imagen. */
        fun icono(c: Context, lado: Int): Bitmap = c.packageManager.getApplicationIcon(c.applicationInfo).let { d -> Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, lado, lado); d.draw(Canvas(it)) } }
    }
}
