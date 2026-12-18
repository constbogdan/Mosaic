package com.github.damontecres.wholphin.ui.preferences

import androidx.annotation.ArrayRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.PlaybackOverrides
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.profile.ProfileLevel
import kotlinx.coroutines.launch
import kotlin.enums.EnumEntries

/**
 * Choose the level for AVC or HEVC
 *
 * This works similarly to a [ChoicePreference] but has a few UI specific changes
 */
@Composable
fun <E> ChooseLevelPreference(
    title: String,
    preferences: AppPreferences,
    @ArrayRes possibleValues: Int,
    entries: EnumEntries<E>,
    detected: E?,
    getter: (PlaybackOverrides) -> Int,
    onValueChange: suspend (E?) -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) where E : Enum<E>, E : ProfileLevel {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val possibleValues = stringArrayResource(possibleValues)

    val value = getter.invoke(preferences.playbackPreferences.overrides)
    val level = remember(value) { entries.firstOrNull { it.level == value } }
    val selectedIndex = level?.ordinal?.plus(1) ?: 0

    val summary =
        remember(value, resources) {
            if (level == null) {
                resources.getString(R.string.automatic) + (detected?.let { " - " + possibleValues[it.ordinal] } ?: "")
            } else {
                possibleValues[level.ordinal]
            }
        }

    ChoicePreference(
        title = title,
        summary = summary,
        interactionSource = interactionSource,
        possibleValues = listOf(stringResource(R.string.automatic)) + possibleValues.toList(),
        selectedIndex = selectedIndex,
        onValueChange = { index ->
            scope.launch(ExceptionHandler()) {
                val newValue = if (index == 0) null else entries[index - 1]
                onValueChange.invoke(newValue)
            }
        },
        valueDisplay = { index, item ->
            Text(item)
        },
        subtitleDisplay = { index, item ->
            if (index == 0) {
                {
                    Text(stringResource(R.string.automatic))
                }
            } else {
                null
            }
        },
        modifier = modifier,
    )
}
