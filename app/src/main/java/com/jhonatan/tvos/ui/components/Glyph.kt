package com.jhonatan.tvos.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/** Icono de línea del color indicado. */
@Composable
fun Glyph(@DrawableRes id: Int, size: Dp, color: Color, modifier: Modifier = Modifier) {
    Image(painterResource(id), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = modifier.size(size))
}
