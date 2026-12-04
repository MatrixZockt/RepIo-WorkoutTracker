package com.grafizum.repio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.WeightUnit
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getString
import kotlin.math.roundToInt

/**
 * "ABOUT YOU" - sex (female / male / not given) and an optional bodyweight, with
 * the reason the app asks for them (owner, 2026-11-11: "add a description as an
 * answer for the reason as to why we asked for that data, it's so we can
 * personalize the exercises better for each person").
 *
 * ONE component for both places it appears - the welcome screen and Settings - so
 * the two can never ask different questions or explain them differently. Every
 * change is written through immediately: there is no draft state to lose.
 *
 * AND ONE OF THE TWO PLACES LOCKS THE SEX (owner, 2026-11-20: "Dont make it changeable in the
 * settings, instead show it and tell the user to create a new exercise for the week so the new
 * informations can be generated with the different weight / sex", then "Actually allow the user
 * to change weight but say that this is only for show it will not change the exercises
 * configuration of the week"). On the welcome screen [sexLocked] is false - the plan has not been
 * built yet, so the choice is free. In Settings it is true for sex and the bodyweight keeps its
 * field, both with the line that says a new week is what applies them: the plan is priced with a
 * profile frozen at generation (WorkoutViewModel.freezePlanProfile), so nothing here can silently
 * rewrite the numbers of the week the user is halfway through.
 *
 * The bodyweight is typed in the user's own unit and stored in kilograms, like
 * every other weight in the app. A value outside the plausible range is shown as
 * an error and NOT saved - a typo of 8 or 800 must not re-price every ladder.
 */
@Composable
fun LifterProfileBlock(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier,
    sexLocked: Boolean = false
) {
    val profile by viewModel.lifterProfile.collectAsState()
    // The FIELD's unit, which the suffix toggles - not the app's weight unit.
    val unit by viewModel.bodyweightUnit.collectAsState()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ProgressionEngine.Sex.FEMALE to "lifter_sex_female",
                ProgressionEngine.Sex.MALE to "lifter_sex_male",
                ProgressionEngine.Sex.NOT_GIVEN to "lifter_sex_not_given",
            ).forEach { (sex, key) ->
                val selected = profile.sex == sex
                val contentColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "lifterSexContent"
                )
                Text(
                    text = getString(key),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(
                            enabled = !sexLocked,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { viewModel.setLifterSex(sex) }
                        .padding(vertical = 12.dp, horizontal = 4.dp)
                        .testTag("lifter_sex_${sex.name.lowercase()}"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // WHY THE CHIPS DO NOTHING HERE: the week is already priced, so the honest thing is to
        // say so at the control rather than to let a tap rewrite a plan in progress.
        if (sexLocked) {
            Text(
                text = getString("lifter_sex_locked_hint"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.testTag("lifter_sex_locked_hint")
            )
        }

        // The field holds TEXT so a half-typed "7" is not rejected as a bodyweight;
        // it is seeded once per unit from the stored kilograms.
        var text by remember(unit) {
            mutableStateOf(profile.bodyweightKg?.let { formatBodyweight(unit.fromKg(it)) } ?: "")
        }
        var invalid by remember(unit) { mutableStateOf(false) }
        val unitLabel = if (unit == WeightUnit.KG) "kg" else "lb"
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                val cleaned = raw.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)
                text = cleaned
                if (cleaned.isBlank()) {
                    invalid = false
                    viewModel.setLifterBodyweightKg(null)
                } else {
                    val kg = cleaned.toDoubleOrNull()?.let { unit.toKg(it) }
                    invalid = kg == null || !viewModel.setLifterBodyweightKg(kg)
                }
            },
            label = { Text(getString("lifter_bodyweight_label")) },
            placeholder = { Text(getString("lifter_bodyweight_placeholder")) },
            // THE UNIT IS A QUIET TOGGLE (owner, 2026-11-11: "allow me to tap on it to
            // change it to pounds ... dont make it a too obvious button"): the suffix is
            // the same small text it always was, drawn in the accent with a tiny swap
            // mark, and a tap shows the saved weight in the other unit.
            suffix = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        // The field re-seeds from the stored kilograms when the unit
                        // changes (remember(unit) above), so 65 kg reads 143.3 lb.
                        .clickable { viewModel.toggleBodyweightUnit() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("lifter_bodyweight_unit")
                ) {
                    Text(unitLabel, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = getString("lifter_bodyweight_unit_toggle"),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            },
            singleLine = true,
            isError = invalid,
            supportingText = when {
                invalid -> {
                    {
                        val range = ProgressionEngine.BODYWEIGHT_RANGE_KG
                        Text(
                            getString(
                                "lifter_bodyweight_invalid",
                                unit.fromKg(range.start).roundToInt(),
                                unit.fromKg(range.endInclusive).roundToInt(),
                                unitLabel
                            )
                        )
                    }
                }
                // The number is saved and shown, but the week in front of the user keeps the
                // weights it was built with - so say that here instead of letting the tap look
                // like it just changed the plan.
                sexLocked -> {
                    {
                        Text(
                            text = getString("lifter_bodyweight_display_only"),
                            modifier = Modifier.testTag("lifter_bodyweight_display_only")
                        )
                    }
                }
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("lifter_bodyweight")
        )

        // WHY WE ASK - collapsible: the title is always on screen, the answer
        // unfolds only when the user taps it, so the block stays compact by
        // default (owner: "Make a 'why we ask' a drop down the user can extend").
        var whyExpanded by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { whyExpanded = !whyExpanded }
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = getString("lifter_profile_why_title"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (whyExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            ExpandReveal(visible = whyExpanded) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = getString("lifter_profile_why_body"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

/** A bodyweight without a trailing ".0" when it is whole. */
internal fun formatBodyweight(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}
