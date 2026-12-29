package com.jhonatan.tvos.link

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Enlace con la app TV Deck del móvil. Vive en el proceso del servicio de accesibilidad, que Android mantiene activo.
 * Solo escucha en la red si hay algún móvil vinculado o si la pantalla de vincular está abierta.
 */
object TvDeckLink {
    data class Offer(val code: String, val address: String, val qr: String)

    private const val TAG = "TvOs"
    private const val SERVICE = "_tvdeck._tcp"
    private const val NEAR_MS = 12_000L
    private const val KEY_PHONES = "phones"
    private val PORTS = listOf(8791, 8792, 8793)

    private class Parts(val context: Context, val identity: LinkIdentity, val access: LinkAccess, val server: LinkServer, val host: TvLinkHost)

    // Un solo hilo: crear el certificado y abrir el puerto no deben frenar la interfaz.
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "tvdeck-link").apply { isDaemon = true } }
    private var parts: Parts? = null
    private var announced: NsdManager.RegistrationListener? = null
    private var pairing = false

    private val _phones = MutableStateFlow<List<LinkedPhone>>(emptyList())
    val phones: StateFlow<List<LinkedPhone>> = _phones

    /** Código vigente en la pantalla de vincular; null si no hay red o el código ya no sirve. */
    private val _offer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = _offer

    /** El último móvil vinculado con la pantalla abierta. */
    private val _justLinked = MutableStateFlow<LinkedPhone?>(null)
    val justLinked: StateFlow<LinkedPhone?> = _justLinked

    fun start(context: Context) = run(context) { refresh(it) }

    fun openPairing(context: Context) = run(context) {
        pairing = true
        _justLinked.value = null
        refresh(it)
        offer(it)
    }

    /** Se llama al vencer el código, con la pantalla aún abierta. */
    fun renewCode(context: Context) = run(context) { if (pairing) offer(it) }

    fun closePairing(context: Context) = run(context) {
        pairing = false
        _offer.value = null
        it.access.closeCode()
        refresh(it)
    }

    fun forget(context: Context, phoneId: String) = run(context) { p ->
        p.access.forget(phoneId)
        refresh(p)
    }

    /** Última petición de cada móvil (reloj desde el arranque). */
    private val seen = ConcurrentHashMap<String, Long>()

    /** true si el móvil tiene la app abierta: pregunta el estado cada pocos segundos. */
    fun isNear(phoneId: String) = seen[phoneId]?.let { SystemClock.elapsedRealtime() - it < NEAR_MS } ?: false

    private fun localAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    private fun run(context: Context, what: (Parts) -> Unit) {
        val app = context.applicationContext
        worker.execute {
            runCatching { what(parts ?: create(app).also { parts = it }) }
                .onFailure { Log.w(TAG, "enlace: ${it.javaClass.simpleName} ${it.message}") }
        }
    }

    private fun create(context: Context): Parts {
        val prefs = context.getSharedPreferences("tvdeck_link", Context.MODE_PRIVATE)
        val access = LinkAccess(prefs.getString(KEY_PHONES, null)) { prefs.edit().putString(KEY_PHONES, it).apply() }
        val identity = LinkIdentity.load(File(context.filesDir, "tvdeck.p12"))
        val host = TvLinkHost(context, identity.fingerprint.take(16))
        val api = LinkApi(
            access, host,
            onLinked = { phone ->
                _justLinked.value = phone
                run(context) { refresh(it) }
            },
            onForgotten = { run(context) { refresh(it) } },
            onSeen = { seen[it.id] = SystemClock.elapsedRealtime() },
            onUsed = { run(context) { refresh(it) } },
        )
        return Parts(context, identity, access, LinkServer(identity, PORTS, { Log.w(TAG, "enlace: $it") }, api::maxBody, api::handle), host)
    }

    private fun refresh(p: Parts) {
        _phones.value = p.access.phones
        val wanted = pairing || p.access.phones.isNotEmpty()
        if (wanted && p.server.port == null) {
            if (p.server.start()) announce(p) else Log.w(TAG, "enlace: sin puerto libre")
        } else if (!wanted && p.server.port != null) {
            hide(p)
            p.server.stop()
        }
    }

    private fun offer(p: Parts) {
        val ip = localAddress()
        val port = p.server.port
        _offer.value = if (ip == null || port == null) null else {
            val code = p.access.openCode()
            val qr = Uri.Builder().scheme("tvdeck").authority("vincular")
                .appendQueryParameter("h", ip).appendQueryParameter("p", port.toString())
                .appendQueryParameter("c", code).appendQueryParameter("f", p.identity.fingerprint)
                .build().toString()
            Offer(code, "$ip:$port", qr)
        }
    }

    private fun announce(p: Parts) {
        val nsd = p.context.getSystemService(NsdManager::class.java) ?: return
        val info = NsdServiceInfo().apply {
            serviceName = p.host.tvName.take(60)
            serviceType = SERVICE
            port = p.server.port ?: return
            setAttribute("v", "1")
            setAttribute("id", p.host.tvId)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                Log.w(TAG, "enlace: no se pudo anunciar ($error)")
                worker.execute { if (announced === this) announced = null }
            }
        }
        announced = listener
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    private fun hide(p: Parts) {
        val listener = announced ?: return
        announced = null
        runCatching { p.context.getSystemService(NsdManager::class.java)?.unregisterService(listener) }
    }
}
