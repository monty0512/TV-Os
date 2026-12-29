package com.jhonatan.tvos.system

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.media.AudioManager
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.provider.Settings
import com.jhonatan.tvos.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Salta cuando vence el temporizador de apagado. */
class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SleepTimer.clear(context)
        Power.turnOff(context)
    }
}

/**
 * Apagado a través del servicio de accesibilidad de TV-Os (Xiaomi bloquea el administrador de dispositivo).
 * El servicio lo activa el script de instalación.
 */
object Power {
    fun isAvailable(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = TvOsAccessibilityService.isRunning

    /** Apaga la pantalla (reposo). */
    fun turnOff(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = TvOsAccessibilityService.lockScreen()
}

object SleepTimer {
    /** 11 h 59 min: lo que marcan las ruedas de la TV y del móvil. */
    const val MAX_MIN = 719
    private const val PREFS = "sleep_timer"
    private const val KEY_AT = "at_elapsed"
    private const val KEY_BOOT = "boot"

    /** Al reiniciar la TV se pierden la alarma y la cuenta: lo guardado antes no vale. */
    private fun boot(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, SleepReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 0 = desactivar. */
    fun set(context: Context, minutes: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(context))
        if (minutes <= 0) {
            clear(context)
            return
        }
        val at = SystemClock.elapsedRealtime() + minutes * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending(context))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_AT, at).putInt(KEY_BOOT, boot(context)).apply()
    }

    /** Minutos que faltan, o 0 si no hay temporizador. */
    fun remainingMinutes(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_BOOT, 0) != boot(context)) return 0
        val at = prefs.getLong(KEY_AT, 0L)
        val left = at - SystemClock.elapsedRealtime()
        return if (at == 0L || left <= 0) 0 else ((left + 59_999) / 60_000).toInt()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_AT).apply()
    }
}

object Memory {
    /**
     * Cierra las apps instaladas por el usuario que están en segundo plano.
     * Android no deja cerrar la app en primer plano ni servicios del sistema (se dejan en paz a propósito).
     * Devuelve los MB que el sistema reporta como recuperados.
     */
    suspend fun freeBackgroundApps(context: Context): Int = withContext(Dispatchers.IO) {
        val am = context.getSystemService(ActivityManager::class.java) ?: return@withContext 0
        val before = availableMb(am)
        context.packageManager.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
            .forEach { runCatching { am.killBackgroundProcesses(it.packageName) } }
        delay(1_000)
        (availableMb(am) - before).coerceAtLeast(0)
    }

    fun totalMb(context: Context): Int {
        val am = context.getSystemService(ActivityManager::class.java) ?: return 0
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return (info.totalMem / (1024 * 1024)).toInt()
    }

    fun availableMb(context: Context): Int =
        context.getSystemService(ActivityManager::class.java)?.let { availableMb(it) } ?: 0

    fun availableMb(am: ActivityManager): Int {
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return (info.availMem / (1024 * 1024)).toInt()
    }
}

data class TvInput(val id: String, val label: String)

object Inputs {
    /** Entradas físicas (HDMI, AV…) que expone el sistema de TV. */
    fun list(context: Context): List<TvInput> {
        val tim = context.getSystemService(TvInputManager::class.java) ?: return emptyList()
        return runCatching {
            tim.tvInputList
                .filter { it.isPassthroughInput }
                .map { TvInput(it.id, it.loadLabel(context).toString()) }
        }.getOrDefault(emptyList())
    }

    /** Cambia de entrada a través de la app de TV del fabricante. Se verifica en el MiTV. */
    fun open(context: Context, input: TvInput): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}

object Volume {
    private fun am(context: Context) = context.getSystemService(AudioManager::class.java)

    /** Volumen actual y máximo del sistema. */
    fun level(context: Context): Pair<Int, Int> {
        val am = am(context) ?: return 0 to 1
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) to am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    /** Pone el volumen en un porcentaje del máximo. */
    fun setPercent(context: Context, percent: Int) {
        val max = level(context).second
        runCatching { am(context)?.setStreamVolume(AudioManager.STREAM_MUSIC, (percent.coerceIn(0, 100) * max + 50) / 100, 0) }
    }

    fun isMuted(context: Context): Boolean = am(context)?.isStreamMute(AudioManager.STREAM_MUSIC) ?: false

    fun toggleMute(context: Context) {
        am(context)?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
    }

    /** Sube o baja un paso y muestra el indicador de volumen del sistema (el de Xiaomi). */
    fun step(context: Context, up: Boolean) {
        am(context)?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI,
        )
    }
}

enum class NetworkKind { WIFI, ETHERNET, NONE }

object Network {
    fun kind(context: Context): NetworkKind {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkKind.NONE
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkKind.NONE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            else -> NetworkKind.NONE
        }
    }
}

object SystemSettings {
    fun openWifi(context: Context) = open(context, Settings.ACTION_WIFI_SETTINGS)

    /**
     * Ajustes de imagen: Android TV no tiene un atajo estándar (ACTION_DISPLAY_SETTINGS abre la Wi-Fi en el MiTV).
     * Se usa la acción propia del fabricante de cada variante (MiTV: com.mitv.settings.PICTURE_SETTINGS,
     * encontrada con dumpsys) y, si no hay o no existe, los Ajustes generales.
     */
    fun openPicture(context: Context) =
        (BuildConfig.PICTURE_SETTINGS_ACTION.isNotEmpty() && open(context, BuildConfig.PICTURE_SETTINGS_ACTION)) ||
            openSettings(context)

    fun openSettings(context: Context) = open(context, Settings.ACTION_SETTINGS)

    private fun open(context: Context, action: String): Boolean = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
