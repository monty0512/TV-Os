package com.jhonatan.tvos.link

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.PhoneLook
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.ProfilesState
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.UserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** El perfil de la TV es el de la persona que usa la app del móvil. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = Application::class)
class PhoneProfileTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val old = UserSettings(order = listOf("a", "b", "c", "d", "e", "f", "g"), hidden = setOf("z"), activeScene = SceneId.NIGHT)
    private val before = ProfilesState(listOf(Profile("j", "Jhonatán", 0, old), Profile("p", "Pepi", 1, old)), "j", true)

    @Test fun recuperaElPerfilPorNombre() {
        val u = before.used("jhonatan ", null, listOf("x", "b", "z"), 100, emptySet())
        assertFalse(u.isNew)
        assertEquals("j", u.profile.id)
        assertEquals("las del móvil primero y detrás las que tenía la TV", listOf("x", "b", "z", "a", "c", "d", "e", "f"), u.profile.favoriteApps)
        assertEquals("g", u.profile.settings.order.last())
        assertFalse("una favorita no queda oculta", "z" in u.profile.settings.hidden)
        assertEquals(SceneId.NIGHT, u.profile.settings.activeScene)
        assertEquals("Pepi no se borra", 2, u.state.profiles.size)
    }

    @Test fun mandaElUltimoCambioDeFavoritas() {
        val s = before.used("Jhonatan", null, listOf("x"), 100, emptySet()).state
        assertEquals(listOf("y"), s.used("Jhonatan", "j", listOf("y"), 200, emptySet()).profile.favoriteApps)
        assertEquals("x", s.used("Jhonatan", "j", listOf("y"), 50, emptySet()).profile.favoriteApps.first())
        assertEquals("x", s.used("Jhonatan", "j", null, 0, emptySet()).profile.favoriteApps.first())
    }

    @Test fun alPasarASieteLaSeptimaEsFavoritaTambienEnElMovil() {
        val linked = Profile("j", "Jhonatan", 0, old, favoritesAt = 100)
        val seven = linked.adjusted(old.copy(density = Density.COMPACT), 500)
        assertEquals(old.order, seven.favoriteApps)
        assertEquals(500, seven.favoritesAt)
        val five = seven.adjusted(seven.settings.copy(density = Density.LARGE), 900)
        assertEquals("ver menos no borra favoritas", old.order, five.favoriteApps)
        assertEquals(500, five.favoritesAt)
        val few = linked.copy(favorites = 3).adjusted(old.copy(density = Density.COMPACT), 500)
        assertEquals("no añade favoritas a quien eligió menos", 3, few.favorites)
    }

    @Test fun nombreNuevoYPerfilSinNombre() {
        val u = before.used("Ana", null, null, 0, emptySet())
        assertTrue(u.isNew)
        assertEquals(3, u.state.profiles.size)
        assertEquals(u.profile.id, u.state.activeId)
        assertEquals("cambiar el nombre en el móvil no cambia de perfil", "p", before.used("Pepita", "p", null, 0, emptySet()).profile.id)
        val blank = ProfilesState(listOf(Profile("s", "", 0, old)), "s", true)
        assertEquals("adopta lo hecho sin móvil", "s", blank.used("Ana", null, null, 0, emptySet()).profile.id)
        assertEquals("otro móvil de la misma persona", "p", before.used("Pepi", null, null, 0, setOf("p")).profile.id)
    }

    private fun theme(photo: String) = """{"nombre":"Mío","claro":false,"fondo":{"tipo":"foto","colores":["#101010"],"foto":"$photo"},"tarjeta":"#80202020","texto":"#ffffff","tenue":"#aaaaaa","linea":"#333333","acento":"#5b8cff","sobreAcento":"#000000"}"""

    @Test fun conLaTvDeVerdad() = runBlocking {
        val store = ProfileStore(context)
        val host = TvLinkHost(context, "tv")
        val phone = LinkedPhone("m", "Mi 9T", "")
        val got = host.use(phone, "Jhonatan", listOf("com.uno"), Long.MAX_VALUE, emptySet())
        val id = got.getJSONObject("perfil").getString("id")
        assertTrue(got.getBoolean("nuevo"))
        assertTrue("un reloj adelantado no gana para siempre", got.getLong("cuando") <= got.getLong("ahora"))
        val jpeg = ByteArrayOutputStream().also { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        val sha = LinkIdentity.sha256(jpeg)
        assertFalse("solo guarda las fotos que pidió", host.themePhoto(sha, jpeg))
        val look = PhoneLook.parse(JSONObject("""{"auto":false,"tema":${theme(sha)}}"""))
        assertEquals(listOf(sha), host.setTheme(id, look))
        assertTrue(host.themePhoto(sha, jpeg))
        assertEquals(emptyList<String>(), host.setTheme(id, look))
        assertNull(host.setTheme("otro", look))
        assertTrue(host.setPhoto(id, jpeg))
        val saved = store.state.first()
        assertEquals("sobrevive a reiniciar", look, saved.active!!.look)
        assertTrue(saved.onboarded)
        assertTrue(saved.active!!.avatarVersion > 0)
        assertFalse(host.setPhoto(id, byteArrayOf(1)))
        assertTrue(host.setPhoto(id, ByteArray(0)))
        val state = host.state(phone.copy(profileId = id))
        assertTrue(state.getBoolean("miPerfilActivo"))
        assertTrue(state.isNull("escena"))
        // Al cambiar de foto, la anterior se borra.
        host.setTheme(id, PhoneLook.parse(JSONObject("""{"auto":false,"tema":${theme("1".repeat(64))}}""")))
        assertFalse(Backgrounds.themePhoto(context, sha).exists())
    }

    @Test fun ajustesDeLaVersionInstalada() {
        val old = JSONArray("""[{"id":"j","name":"Jhonatan","color":0,"settings":{"theme":"DARK","order":["a"]}}]""").getJSONObject(0)
        assertNull(PhoneLook.restore(old.optString("look")))
    }
}
