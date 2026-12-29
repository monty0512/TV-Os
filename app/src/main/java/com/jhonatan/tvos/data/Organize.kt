package com.jhonatan.tvos.data

/** Las apps de la caja del Inicio: favoritas (la barra) y las demás. Las ocultas solo se ven en Ajustes. */
data class AppLayout(val favorites: List<String>, val rest: List<String>, val hidden: List<String>)

/** Las filas de la caja y, debajo, los dos sitios donde soltar una app: para ocultarla y para desinstalarla. */
enum class Zone { FAVORITES, REST, HIDDEN, UNINSTALL }

/**
 * Una app tomada con el mando. [base] son las demás, sin ella; no cambia mientras se mueve, así Atrás no deja rastro.
 * En las dos zonas de abajo [index] es la columna por la que bajó. Las que vienen con la TV no son [removable].
 */
data class Moving(val app: String, val base: AppLayout, val zone: Zone, val index: Int, val columns: Int, val removable: Boolean = true) {

    /** Dónde queda todo si se suelta aquí. Con la barra llena, la última favorita baja con las demás. */
    val layout: AppLayout get() = when (zone) {
        Zone.FAVORITES -> (base.favorites.take(index) + app + base.favorites.drop(index)).let { base.copy(favorites = it.take(columns), rest = it.drop(columns) + base.rest) }
        Zone.REST -> base.copy(rest = base.rest.take(index) + app + base.rest.drop(index))
        // Sin soltarla no pasa nada: solo sale de la caja mientras está ahí.
        Zone.HIDDEN, Zone.UNINSTALL -> base.copy(hidden = base.hidden + app)
    }

    /** La app elegida al soltarla: ella misma o, si se oculta, la que tenía encima. */
    val after: String? get() = if (zone != Zone.HIDDEN) app else base.rest.lastOrNull()?.let { base.rest.getOrNull((base.rest.size - 1) / columns * columns + index) ?: it } ?: base.favorites.lastOrNull()

    private fun last(z: Zone) = when (z) {
        Zone.FAVORITES -> minOf(base.favorites.size, columns - 1)
        Zone.REST -> base.rest.size
        Zone.HIDDEN, Zone.UNINSTALL -> columns - 1
    }

    fun step(dx: Int, dy: Int): Moving {
        val end = last(zone)
        val below = zone == Zone.HIDDEN || zone == Zone.UNINSTALL
        if (below && dy == 0) return copy(zone = if (dx > 0 && removable) Zone.UNINSTALL else if (dx < 0) Zone.HIDDEN else zone)
        if (dy == 0) return copy(index = (index + dx).coerceIn(0, end))
        val column = index % columns
        val next = if (below) Zone.REST.takeIf { dy < 0 } else Zone.entries.getOrNull(zone.ordinal + dy)
        return when {
            dy < 0 && index >= columns -> copy(index = index - columns)
            dy > 0 && index / columns < end / columns -> copy(index = minOf(index + columns, end))
            next == null -> this
            // Al subir de sección se llega a su última fila.
            else -> last(next).let { n -> copy(zone = next, index = minOf(if (dy < 0) n / columns * columns + column else column, n)) }
        }
    }

    companion object {
        fun take(app: String, from: AppLayout, columns: Int, removable: Boolean = true): Moving? {
            val (zone, list) = listOf(Zone.FAVORITES to from.favorites, Zone.REST to from.rest, Zone.HIDDEN to from.hidden).firstOrNull { app in it.second } ?: return null
            return Moving(app, AppLayout(from.favorites - app, from.rest - app, from.hidden - app), zone, list.indexOf(app), columns, removable)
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

/** Una oculta vuelve a la caja, al final de las demás. */
fun UserSettings.unhide(app: String, installed: List<String>): UserSettings = layout(installed).let { with(it.copy(rest = it.rest + app, hidden = it.hidden - app)) }
