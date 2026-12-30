package com.jhonatan.navegador

import android.app.Application
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Datos.iniciar(this)
        Bloqueo.iniciar(this)
    }
}

/** Un solo hilo de fondo para disco, listas y sugerencias: suficiente, y ligero en un TV. */
val fondo = Executors.newSingleThreadExecutor { Thread(it, "fondo").apply { priority = Thread.MIN_PRIORITY + 1 } }
val pantalla = Handler(Looper.getMainLooper())

const val TAG = "Navegador"
