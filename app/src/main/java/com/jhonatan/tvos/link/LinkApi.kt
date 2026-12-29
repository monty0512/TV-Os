package com.jhonatan.tvos.link

import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.data.PhoneLook
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Lo que la TV sabe hacer para el móvil. Las órdenes devuelven false si no se pudieron cumplir. */
interface LinkHost {
    val tvName: String
    val tvId: String
    fun state(phone: LinkedPhone): JSONObject
    fun apps(): JSONObject
    fun icon(packageName: String): ByteArray?
    fun watching(): JSONArray
    fun picture(id: Long): ByteArray?
    fun inputs(): JSONArray
    fun profiles(): JSONArray
    fun openApp(packageName: String): Boolean
    fun openWatching(id: Long): Boolean
    fun openInput(id: String): Boolean
    fun openScreen(name: String): Boolean
    fun setVolume(level: Int): Boolean
    fun setMuted(muted: Boolean): Boolean
    fun setSleep(minutes: Int): Boolean
    fun scenes(): JSONObject
    /** Pone la escena [id] (vacío = quitarla), cambiando antes los valores que lleguen. */
    fun setScene(id: String, brightness: Int?, warmth: Int?, volume: Int?): Boolean
    fun useProfile(id: String): Boolean
    /** La persona de este móvil toma la TV. [favorites] null = no las envía. */
    fun use(phone: LinkedPhone, name: String, favorites: List<String>?, at: Long, claimed: Set<String>): JSONObject
    /** Guarda el tema de un perfil. Devuelve las fotos que faltan o null si el perfil ya no existe. */
    fun setTheme(profileId: String, look: PhoneLook): List<String>?
    fun themePhoto(sha: String, jpeg: ByteArray): Boolean
    /** Vacío = quitarla. */
    fun setPhoto(profileId: String, jpeg: ByteArray): Boolean
    fun powerOff(): Boolean
    /** Mueve el puntero, luego desplaza y al final pulsa. Devuelve la vía del clic ("" si no se pidió) o null si no se pudo. */
    fun pointer(x: Int, y: Int, wheel: Int, click: Boolean): String?
    /** Vuelve al Inicio y cierra la app. */
    fun closeApp(packageName: String): Boolean
}

/** Rutas del enlace. Todo, menos el saludo y la vinculación, exige la clave del móvil. */
class LinkApi(
    private val access: LinkAccess,
    private val host: LinkHost,
    private val onLinked: (LinkedPhone) -> Unit = {},
    private val onForgotten: () -> Unit = {},
    private val onSeen: (LinkedPhone) -> Unit = {},
    /** Cambió qué móvil usa la TV. */
    private val onUsed: () -> Unit = {},
) {
    /** Las fotos pesan más que una orden; solo se aceptan de un móvil vinculado. */
    fun maxBody(path: String, token: String?): Int = when {
        path == "/v1/perfil/foto" && access.find(token) != null -> 256 * 1024
        path == "/v1/tema/foto" && access.find(token) != null -> 600 * 1024
        else -> LinkServer.MAX_BODY
    }

    fun handle(r: LinkRequest): LinkResponse {
        when (r.path) {
            "/v1/hola" -> return get(r) {
                LinkResponse.json(JSONObject().put("app", "tvdeck").put("version", VERSION).put("id", host.tvId).put("nombre", host.tvName).put("vinculando", access.codeOpen))
            }
            "/v1/vincular" -> return post(r) { link(r) }
        }
        val phone = access.find(r.token) ?: return LinkResponse.error(401, "clave")
        onSeen(phone)
        return when (r.path) {
            "/v1/estado" -> get(r) { LinkResponse.json(host.state(phone)) }
            "/v1/apps" -> get(r) { LinkResponse.json(host.apps()) }
            "/v1/icono" -> get(r) { bytes("image/png", r.query["paquete"]?.let(host::icon)) }
            "/v1/viendo" -> get(r) { LinkResponse.json(JSONObject().put("viendo", host.watching())) }
            "/v1/imagen" -> get(r) { bytes("image/jpeg", r.query["id"]?.toLongOrNull()?.let(host::picture)) }
            "/v1/entradas" -> get(r) { LinkResponse.json(JSONObject().put("entradas", host.inputs())) }
            "/v1/perfiles" -> get(r) { LinkResponse.json(JSONObject().put("perfiles", host.profiles()).put("mio", phone.profileId ?: JSONObject.NULL)) }
            "/v1/escenas" -> get(r) { LinkResponse.json(host.scenes()) }
            "/v1/escena" -> post(r) { scene(r.json) }
            "/v1/puntero" -> post(r) { pointer(r.json) }
            "/v1/cerrar" -> post(r) { done(host.closeApp(r.json.getString("paquete"))) }
            "/v1/abrir" -> post(r) { open(r.json) }
            "/v1/volumen" -> post(r) { volume(r.json) }
            "/v1/temporizador" -> post(r) {
                val min = r.json.getInt("minutos")
                if (min in 0..MAX_SLEEP) done(host.setSleep(min)) else LinkResponse.error(400, "minutos")
            }
            "/v1/perfil" -> post(r) {
                val id = r.json.optString("id").ifEmpty { phone.profileId.orEmpty() }
                if (id.isEmpty()) return@post LinkResponse.error(400, "perfil")
                if (!host.useProfile(id)) return@post LinkResponse.error(404, "perfil")
                access.use(phone.id, id)
                onUsed()
                LinkResponse.ok()
            }
            "/v1/activo" -> post(r) { use(phone, r.json) }
            "/v1/tema" -> post(r) {
                val look = PhoneLook.parse(r.json)
                val missing = phone.profileId?.let { host.setTheme(it, look) } ?: return@post LinkResponse.error(409, "sin-perfil")
                LinkResponse.json(JSONObject().put("ok", true).put("faltan", JSONArray(missing)))
            }
            "/v1/tema/foto" -> post(r) {
                val sha = r.query["id"].orEmpty()
                if (LinkIdentity.sha256(r.body) == sha && host.themePhoto(sha, r.body)) LinkResponse.ok() else LinkResponse.error(400, "foto")
            }
            "/v1/perfil/foto" -> post(r) {
                val id = phone.profileId ?: return@post LinkResponse.error(409, "sin-perfil")
                if (host.setPhoto(id, r.body)) LinkResponse.ok() else LinkResponse.error(400, "foto")
            }
            "/v1/apagar" -> post(r) { done(host.powerOff()) }
            "/v1/olvidar" -> post(r) {
                access.forget(phone.id)
                onForgotten()
                LinkResponse.ok()
            }
            else -> LinkResponse.error(404, "ruta")
        }
    }

    private fun link(r: LinkRequest): LinkResponse =
        when (val got = access.redeem(r.json.getString("codigo").filter(Char::isDigit), r.json.optString("nombre"))) {
            is LinkAccess.Redeem.Ok -> {
                onLinked(got.phone)
                LinkResponse.json(JSONObject().put("clave", got.token).put("id", host.tvId).put("nombre", host.tvName))
            }
            LinkAccess.Redeem.Wrong -> LinkResponse.error(403, "codigo")
            LinkAccess.Redeem.Closed -> LinkResponse.error(409, "vencido")
            LinkAccess.Redeem.Full -> LinkResponse.error(409, "lleno")
        }

    private fun use(phone: LinkedPhone, o: JSONObject): LinkResponse {
        val name = o.optString("nombre").filterNot(Char::isISOControl).trim().take(40)
        if (name.isEmpty()) return LinkResponse.error(400, "nombre")
        val favorites = if (o.has("favoritas")) o.getJSONArray("favoritas").let { a -> List(a.length()) { a.getString(it) } }.filter { it.isNotBlank() } else null
        if (favorites != null && favorites.size > MAX_FAVORITES) return LinkResponse.error(400, "favoritas")
        val claimed = access.phones.filter { it.id != phone.id }.mapNotNullTo(HashSet()) { it.profileId }
        val answer = host.use(phone, name, favorites, o.optLong("cuando"), claimed)
        access.use(phone.id, answer.getJSONObject("perfil").getString("id"))
        onUsed()
        return LinkResponse.json(answer.put("ok", true))
    }

    private fun open(o: JSONObject): LinkResponse {
        val opened = when {
            o.has("paquete") -> host.openApp(o.getString("paquete"))
            o.has("viendo") -> host.openWatching(o.getLong("viendo"))
            o.has("entrada") -> host.openInput(o.getString("entrada"))
            o.has("pantalla") -> host.openScreen(o.getString("pantalla"))
            else -> return LinkResponse.error(400, "peticion")
        }
        return done(opened)
    }

    private fun scene(o: JSONObject): LinkResponse {
        fun percent(key: String) = if (o.has(key)) o.getInt(key).also { if (it !in 0..100) throw JSONException(key) } else null
        return done(host.setScene(o.getString("id"), percent("brillo"), percent("calidez"), percent("volumen")))
    }

    private fun pointer(o: JSONObject): LinkResponse {
        fun number(key: String, limit: Int) = if (o.has(key)) o.getInt(key).coerceIn(-limit, limit) else 0
        val click = o.optBoolean("clic")
        val via = host.pointer(number("x", 1920), number("y", 1920), number("rueda", 10), click) ?: return done(false)
        return if (click) LinkResponse.json(JSONObject().put("ok", true).put("via", via)) else LinkResponse.ok()
    }

    private fun volume(o: JSONObject): LinkResponse {
        if (!o.has("nivel") && !o.has("silencio")) return LinkResponse.error(400, "peticion")
        val level = !o.has("nivel") || host.setVolume(o.getInt("nivel"))
        val muted = !o.has("silencio") || host.setMuted(o.getBoolean("silencio"))
        return done(level && muted)
    }

    private fun done(ok: Boolean) = if (ok) LinkResponse.ok() else LinkResponse.error(409, "no-se-pudo")
    private fun bytes(type: String, data: ByteArray?) = if (data == null) LinkResponse.error(404, "no-hay") else LinkResponse(200, type, data)
    private inline fun get(r: LinkRequest, what: () -> LinkResponse) = if (r.method == "GET") what() else LinkResponse.error(405, "metodo")
    private inline fun post(r: LinkRequest, what: () -> LinkResponse) = if (r.method == "POST") what() else LinkResponse.error(405, "metodo")

    companion object {
        const val MAX_FAVORITES = 60
        const val MAX_SLEEP = SleepTimer.MAX_MIN

        /** Sube cuando cambia el contrato (enlace-tv.md). */
        const val VERSION = 4
    }
}
