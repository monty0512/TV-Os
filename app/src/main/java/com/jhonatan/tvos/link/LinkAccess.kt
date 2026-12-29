package com.jhonatan.tvos.link

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Un móvil vinculado. De su clave solo se guarda la huella. */
data class LinkedPhone(val id: String, val name: String, val keyHash: String, val profileId: String? = null, /** Última vez que tomó la TV. */ val usedAt: Long = 0)

/** Quién puede entrar: el código que muestra la TV y los móviles ya vinculados. */
class LinkAccess(
    saved: String?,
    private val now: () -> Long = System::currentTimeMillis,
    private val save: (String) -> Unit,
) {
    sealed interface Redeem {
        data class Ok(val phone: LinkedPhone, val token: String) : Redeem
        data object Wrong : Redeem
        data object Closed : Redeem
        data object Full : Redeem
    }

    private class Code(val value: String, val until: Long, var left: Int)

    private val random = SecureRandom()
    private var code: Code? = null
    private var list: List<LinkedPhone> = parse(saved)

    @get:Synchronized
    val phones: List<LinkedPhone> get() = list

    /** Código de 6 cifras: vence a los 5 minutos, sirve una vez y se anula al quinto fallo. */
    @Synchronized
    fun openCode(): String {
        val value = random.nextInt(1_000_000).toString().padStart(6, '0')
        code = Code(value, now() + CODE_MS, MAX_TRIES)
        return value
    }

    @Synchronized
    fun closeCode() { code = null }

    @get:Synchronized
    val codeOpen: Boolean get() = code?.let { now() < it.until } ?: false

    @Synchronized
    fun redeem(guess: String, name: String): Redeem {
        val c = code
        if (c == null || now() >= c.until) {
            code = null
            return Redeem.Closed
        }
        if (!same(guess, c.value)) {
            if (--c.left <= 0) code = null
            return Redeem.Wrong
        }
        if (list.size >= MAX_PHONES) return Redeem.Full
        code = null
        val id = randomText(9)
        val key = randomText(32)
        val phone = LinkedPhone(id, name.filter { !it.isISOControl() }.trim().take(40).ifEmpty { "Android" }, LinkIdentity.sha256(key.toByteArray()))
        update(list + phone)
        return Redeem.Ok(phone, "$id.$key")
    }

    @Synchronized
    fun find(token: String?): LinkedPhone? {
        val id = token?.substringBefore('.', "").orEmpty()
        val key = token?.substringAfter('.', "").orEmpty()
        if (id.isEmpty() || key.isEmpty()) return null
        val phone = list.firstOrNull { it.id == id } ?: return null
        return phone.takeIf { same(LinkIdentity.sha256(key.toByteArray()), it.keyHash) }
    }

    @Synchronized
    fun forget(id: String) = update(list.filterNot { it.id == id })

    /** El móvil toma la TV con su perfil. */
    @Synchronized
    fun use(id: String, profileId: String) =
        update(list.map { if (it.id == id) it.copy(profileId = profileId, usedAt = now()) else it })

    private fun update(next: List<LinkedPhone>) {
        list = next
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("key", it.keyHash).put("profile", it.profileId ?: "").put("used", it.usedAt)) }
        save(arr.toString())
    }

    private fun randomText(bytes: Int): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))

    companion object {
        const val CODE_MS = 5 * 60_000L
        const val MAX_TRIES = 5
        const val MAX_PHONES = 12

        private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

        private fun parse(saved: String?): List<LinkedPhone> = runCatching {
            val arr = JSONArray(saved ?: "[]")
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                LinkedPhone(o.getString("id"), o.getString("name"), o.getString("key"), o.optString("profile").ifEmpty { null }, o.optLong("used"))
            }
        }.getOrDefault(emptyList())
    }
}
