package com.jhonatan.tvos

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.PhotoKind
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.ThemePick
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.data.dataStore
import com.jhonatan.tvos.data.layout
import com.jhonatan.tvos.system.PhotoServer
import com.jhonatan.tvos.system.UsbPhotos
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Lo guardado por la 1.4 sigue ahí, y las fotos entran por la página del celular o desde una carpeta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = Application::class)
class DataTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val apps = ('a'..'l').map { "app.$it" }
    private val phoneTheme = """{\"nombre\":\"Mío\",\"claro\":false,\"fondo\":{\"tipo\":\"difuminado\",\"colores\":[\"#101010\",\"#202020\",\"#303030\"],\"direccion\":\"lados\"},\"tarjeta\":\"#80202020\",\"texto\":\"#ffffff\",\"tenue\":\"#aaaaaa\",\"linea\":\"#333333\",\"acento\":\"#5b8cff\",\"sobreAcento\":\"#000000\"}"""

    /** Con la forma exacta en que lo escribe la 1.4.0: "favorites" es un número y va fuera de los ajustes. */
    private val v14 = """[
{"id":"j","name":"Jhonatan","color":0,"bgVersion":0,"avatarVersion":7,"look":"","favorites":7,"favoritesAt":0,"settings":{"theme":"DARK","accent":0,"columns":"COMPACT","largeText":false,"highContrast":false,"order":["app.c","app.a","app.b","app.d","app.e","app.f","app.g","app.h"],"hidden":["app.k"],"activeScene":"NIGHT","scenes":{"DAY":{"brightness":100,"warmth":0,"volume":-1},"NIGHT":{"brightness":40,"warmth":60,"volume":12}}}},
{"id":"p","name":"Pepi","color":4,"bgVersion":0,"avatarVersion":0,"look":"{\"auto\":false,\"tema\":$phoneTheme}","favorites":4,"favoritesAt":5,"settings":{"theme":"LIGHT","accent":2,"columns":"MEDIUM","order":["app.l"],"hidden":[],"activeScene":"","scenes":{}}}]"""

    @Test fun conservaLosPerfilesDeLa14() = runBlocking {
        context.dataStore.edit {
            it[stringPreferencesKey("profiles_json")] = v14
            it[stringPreferencesKey("active_profile")] = "j"
            it[booleanPreferencesKey("onboarded")] = true
        }
        val store = ProfileStore(context)
        val s = store.state.first()
        assertTrue(s.onboarded)
        assertEquals(listOf("Jhonatan", "Pepi"), s.profiles.map { it.name })
        val j = s.active!!
        assertEquals("j", j.id)
        assertEquals("la misma barra y en el mismo orden", listOf("app.c", "app.a", "app.b", "app.d", "app.e", "app.f", "app.g"), j.settings.layout(apps).favorites)
        assertEquals(listOf("app.k"), j.settings.layout(apps).hidden)
        assertEquals(SceneId.NIGHT, j.settings.activeScene)
        assertEquals(12, j.settings.scene(SceneId.NIGHT).volume)
        assertEquals(7L, j.avatarVersion)
        assertNull("sin tema elegido se ve como antes", j.colorsAt(12))
        val p = s.profiles[1]
        assertEquals("Mío", p.colorsAt(12)?.name)
        assertEquals("app.l", p.settings.layout(apps).favorites.first())

        // Cambiar de persona, ponerle tema y volver no toca lo de la otra.
        store.setActive("p")
        store.change("p") { it.copy(settings = it.settings.copy(pick = ThemePick(one = "cherry"))) }
        store.updateActive { it.copy(highContrast = true) }
        val after = ProfileStore(context).state.first()
        assertEquals(j, after.profiles[0])
        assertEquals("cherry", after.active!!.settings.pick?.one)
        assertNotNull("el tema del celular no se borra", after.active!!.look)

        store.add(Profile("n", "Ana", 0))
        assertEquals("Ana", store.state.first().active!!.name)
        store.remove("n")
        assertEquals(listOf("j", "p"), store.state.first().profiles.map { it.id })
        store.remove("p")
        store.remove("j")
        assertEquals("siempre queda alguien", 1, store.state.first().profiles.size)
    }

    private fun jpeg(w: Int, h: Int) = ByteArrayOutputStream().also { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF2060C0.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    @Test fun paginaParaEnviarUnaFoto() {
        val got = ArrayList<ByteArray>()
        val server = PhotoServer(context) { b -> (BitmapFactory.decodeByteArray(b, 0, b.size) != null).also { if (it) got += b } }
        val url = server.start("127.0.0.1")!!
        fun call(address: String, body: ByteArray? = null) = (URL(address).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).run {
            if (body != null) {
                requestMethod = "POST"
                doOutput = true
                outputStream.use { it.write(body) }
            }
            responseCode to (if (responseCode == 200) inputStream.readBytes().decodeToString() else "")
        }
        val (code, page) = call(url)
        assertEquals(200, code)
        assertTrue(page, "type=\"file\"" in page && "\$('f')" in page && "\\$" !in page)
        File("build/capturas").mkdirs()
        File("build/capturas/pagina.html").writeText(page)
        assertEquals("sin la clave no hay nada", 404, call(url.substringBeforeLast('/') + "/").first)
        assertEquals(404, call(url.dropLast(1) + "x", jpeg(10, 10)).first)
        val photo = jpeg(800, 600)
        assertEquals(200, call(url, photo).first)
        assertArrayEquals(photo, got.single())
        assertEquals("lo que no es una imagen se rechaza", 415, call(url, ByteArray(50)).first)
        server.stop()
        assertTrue("al cerrar la ventana deja de responder", runCatching { call(url) }.isFailure)
    }

    @Test fun fotosDePersonasYTemas() {
        assertTrue(Backgrounds.save(context, PhotoKind.AVATAR, "j", jpeg(600, 400)))
        assertFalse(Backgrounds.save(context, PhotoKind.AVATAR, "j", ByteArray(9)))
        val (sha, tones, _) = Backgrounds.saveThemePhoto(context, jpeg(1600, 1200))!!
        assertEquals(3, tones.size)
        assertTrue(Backgrounds.themePhoto(context, sha).exists())
        assertNull(Backgrounds.saveThemePhoto(context, ByteArray(9)))
        Backgrounds.keepThemePhotos(context, setOf(sha))
        assertTrue(Backgrounds.themePhoto(context, sha).exists())
        Backgrounds.keepThemePhotos(context, emptySet())
        assertFalse(Backgrounds.themePhoto(context, sha).exists())
    }

    @Test fun fotosDeUnaUsb() {
        val root = File(context.cacheDir, "usb").apply { mkdirs() }
        File(root, "viaje/playa").mkdirs()
        File(root, "viaje/playa/mar.JPG").writeBytes(jpeg(20, 20))
        File(root, "nota.txt").writeText("x")
        File(root, ".oculta.jpg").writeBytes(jpeg(20, 20))
        File(root, "Android").mkdirs()
        File(root, "Android/cache.jpg").writeBytes(jpeg(20, 20))
        assertEquals(listOf("mar.JPG"), UsbPhotos.photosIn(root).map { it.name })
        assertEquals("sin USB no falla", 0, UsbPhotos.list(context).size)
    }
}
