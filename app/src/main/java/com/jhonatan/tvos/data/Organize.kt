package com.jhonatan.tvos.data

/** Las apps como se ven en la página de abajo: favoritas (la barra del Inicio), las demás y las ocultas. */
data class AppLayout(val favorites: List<String>, val rest: List<String>, val hidden: List<String>)

enum class Zone { FAVORITES, REST, HIDDEN }

/** Una app tomada con el mando. [base] son las demás, sin ella; no cambia mientras se mueve, así Atrás no deja rastro. */
data class Moving(val app: String, val base: AppLayout, val zone: Zone, val index: Int, val columns: Int) {

    /** Dónde queda todo si se suelta aquí. Con la barra llena, la última favorita baja con las demás. */
    val layout: AppLayout get() = when (zone) {
        Zone.FAVORITES -> (base.favorites.take(index) + app + base.favorites.drop(index)).let { base.copy(favorites = it.take(columns), rest = it.drop(columns) + base.rest) }
        Zone.REST -> base.copy(rest = base.rest.take(index) + app + base.rest.drop(index))
        Zone.HIDDEN -> base.copy(hidden = base.hidden.take(index) + app + base.hidden.drop(index))
    }

    private fun last(z: Zone) = when (z) {
        Zone.FAVORITES -> minOf(base.favorites.size, columns - 1)
        Zone.REST -> base.rest.size
        Zone.HIDDEN -> base.hidden.size
    }

    fun step(dx: Int, dy: Int): Moving {
        val end = last(zone)
        if (dy == 0) return copy(index = (index + dx).coerceIn(0, end))
        val column = index % columns
        val next = Zone.entries.getOrNull(zone.ordinal + dy)
        return when {
            dy < 0 && index >= columns -> copy(index = index - columns)
            dy > 0 && index / columns < end / columns -> copy(index = minOf(index + columns, end))
            next == null -> this
            // Al subir de sección se llega a su última fila.
            else -> last(next).let { n -> copy(zone = next, index = minOf(if (dy < 0) n / columns * columns + column else column, n)) }
        }
    }

    companion object {
        fun take(app: String, from: AppLayout, columns: Int): Moving? {
            val (zone, list) = listOf(Zone.FAVORITES to from.favorites, Zone.REST to from.rest, Zone.HIDDEN to from.hidden).firstOrNull { app in it.second } ?: return null
            return Moving(app, AppLayout(from.favorites - app, from.rest - app, from.hidden - app), zone, list.indexOf(app), columns)
        }
    }
}

/** Cómo quedan [installed] (en orden alfabético) con estos ajustes. */
fun UserSettings.layout(installed: List<String>): AppLayout {
    val place = order.withIndex().associate { it.value to it.index }
    val visible = installed.filter { it !in hidden }.sortedBy { place[it] ?: Int.MAX_VALUE } // estable: el resto queda alfabético
    val all = visible.toSet()
    // Sin favoritas elegidas en la TV, las primeras del orden: las que ya salían en la 1.4.
    val bar = (favorites?.filter { it in all }?.ifEmpty { null } ?: visible).take(density.columns)
    return AppLayout(bar, visible - bar.toSet(), hidden.filter { it in installed.toSet() })
}

fun UserSettings.with(l: AppLayout): UserSettings {
    val shown = (l.favorites + l.rest + l.hidden).toSet()
    // Con menos sitios en la barra, las favoritas que no caben se guardan para cuando vuelvan a caber.
    val before = layoutBar(l)
    val waiting = if (l.favorites.size < density.columns) emptyList() else favorites.orEmpty().filter { it !in before && it !in l.favorites && it !in l.hidden }
    return copy(
        favorites = l.favorites + waiting,
        // Lo de las apps que ahora no están instaladas se conserva.
        order = l.favorites + l.rest + order.filter { it !in shown },
        hidden = LinkedHashSet(l.hidden + hidden.filter { it !in shown }),
    )
}

/** Las que estaban en la barra antes de [l]. */
private fun UserSettings.layoutBar(l: AppLayout): Set<String> {
    val visible = (l.favorites + l.rest + l.hidden).filter { it !in hidden }.toSet()
    return favorites.orEmpty().filter { it in visible }.take(density.columns).toSet()
}
