package app.opentodo.wear

import android.content.Context
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.material3.lazy.transformedHeight
import java.time.LocalTime

private val defaultTimes = listOf(9, 12, 17, 20).map { LocalTime.of(it, 0) }

@Composable
internal fun ComposerTimePicker(
    due: ComposerDue,
    display: WearScheduleDisplay,
    dayParts: Boolean,
    onSelect: (ComposerDue) -> Unit,
) {
    val selected = due.time
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember { context.getSharedPreferences(WearStore.PREFS_NAME, Context.MODE_PRIVATE) }
    var times by remember {
        mutableStateOf(defaultTimes.mapIndexed { index, fallback ->
            val minute = prefs.getInt("timePreset:$index", -1)
            if (minute in 0..1439) LocalTime.ofSecondOfDay(minute * 60L) else fallback
        })
    }
    var configuring by remember { mutableStateOf(false) }
    var slot by remember { mutableStateOf<Int?>(null) }
    var initial by remember { mutableStateOf<LocalTime?>(null) }
    BackHandler(enabled = initial != null || configuring) {
        if (initial != null) initial = null else configuring = false
    }
    val start = initial
    if (start != null) {
        TimePicker(
            initialTime = start,
            timePickerType = if (DateFormat.is24HourFormat(context)) TimePickerType.HoursMinutes24H
                else TimePickerType.HoursMinutesAmPm12H,
            onTimePicked = { picked ->
                val time = picked.withSecond(0).withNano(0)
                val index = slot
                if (index == null) onSelect(due.withTime(time)) else {
                    prefs.edit().putInt("timePreset:$index", time.toSecondOfDay() / 60).apply()
                    times = times.toMutableList().apply { set(index, time) }
                    initial = null
                }
            },
        )
        return
    }

    ComposerPickerSubmenu(
        header = stringResource(if (configuring) R.string.wear_edit_times else R.string.wear_add_time),
        doneLabel = if (configuring) stringResource(R.string.wear_done) else null,
        onBack = { configuring = false },
    ) { spec ->
        if (!configuring) {
            for (part in DayPart.entries) {
                if (!dayParts && part != DayPart.EVENING && part != due.part) continue
                item(key = part.wire) {
                    OptionChip(
                        label = stringResource(part.label),
                        selected = due.part == part,
                        transformation = SurfaceTransformation(spec),
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    ) { onSelect(due.withPart(part)) }
                }
            }
        }
        repeat(2) { row ->
            item(key = "times-$row") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(2) { column ->
                        val index = row * 2 + column
                        val time = times[index]
                        Button(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                            colors = if (!configuring && selected == time) ButtonDefaults.buttonColors()
                                else ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                if (configuring) {
                                    slot = index
                                    initial = time
                                } else onSelect(due.withTime(time))
                            },
                        ) {
                            Text(
                                text = display.timeLabel(time.toString()).orEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        if (!configuring) {
            item(key = "custom") {
                OptionChip(
                    label = stringResource(R.string.wear_custom_time),
                    selected = selected != null && selected !in times,
                    transformation = SurfaceTransformation(spec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                ) {
                    slot = null
                    initial = selected ?: LocalTime.now().withSecond(0).withNano(0)
                }
            }
            if (selected != null || due.part != null) item(key = "clear") {
                OptionChip(
                    label = stringResource(R.string.wear_no_time),
                    selected = false,
                    transformation = SurfaceTransformation(spec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                ) { onSelect(due.withTime(null)) }
            }
            item(key = "edit-presets") {
                OptionChip(
                    label = stringResource(R.string.wear_edit_times),
                    selected = false,
                    transformation = SurfaceTransformation(spec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                ) { configuring = true }
            }
        }
    }
}
