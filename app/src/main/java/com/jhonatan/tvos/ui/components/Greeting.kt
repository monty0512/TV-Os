package com.jhonatan.tvos.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jhonatan.tvos.R
import java.util.Calendar

/** "Buenos días / Buenas tardes / Buenas noches, [nombre]" según la hora. */
@Composable
fun greeting(name: String, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
    val (withName, alone) = when (hour) {
        in 5..11 -> R.string.greeting_morning to R.string.greeting_morning_alone
        in 12..18 -> R.string.greeting_afternoon to R.string.greeting_afternoon_alone
        else -> R.string.greeting_night to R.string.greeting_night_alone
    }
    return if (name.isBlank()) stringResource(alone) else stringResource(withName, name)
}
