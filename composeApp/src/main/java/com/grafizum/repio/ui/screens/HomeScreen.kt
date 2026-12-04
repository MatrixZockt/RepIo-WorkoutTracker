package com.grafizum.repio.ui.screens

import com.grafizum.repio.util.getString
import com.grafizum.repio.util.getQuantityString
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.grafizum.repio.R
import com.grafizum.repio.data.*
import com.grafizum.repio.ui.components.*
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getTodayDayOfWeek
import com.grafizum.repio.util.startOfTodayMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import com.grafizum.repio.ui.theme.LocalDeveloperSkin
import com.grafizum.repio.ui.components.LocalWindowSize
import com.grafizum.repio.ui.components.ScreenHeader
import com.grafizum.repio.ui.components.brandTabTitleStyle
import com.grafizum.repio.ui.components.brandTitleStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: WorkoutViewModel,
    onNavigateToWorkoutNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val routineDays by viewModel.allRoutineDays.collectAsState()
    val allExercises by viewModel.allRoutineExercises.collectAsState()
    val loggedSets by viewModel.allLoggedSets.collectAsState()
    val todayRecap by viewModel.todayRecap.collectAsState()
    val userStats by viewModel.userStats.collectAsState()
    // The schedule's level line is read from the stored progression state, so it has to follow every
    // level write - the same revision RoutineScreen keys its row on.
    val progressionRevision by viewModel.progressionRevision.collectAsState()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val window = LocalWindowSize.current

    val todayStr = getTodayDayOfWeek()
    val todayRoutineDay = remember(routineDays, todayStr) { routineDays.find { it.dayOfWeek == todayStr } }
    val todayExercises = remember(allExercises, todayStr) { allExercises.filter { it.dayOfWeek == todayStr } }
    
    // Only sets logged on the actual calendar day count as "done today";
    // filtering by weekday name alone would count same-weekday sets from previous weeks.
    // The day-millis key also refreshes the filter when the calendar day flips.
    val todayLoggedSets = remember(loggedSets, todayStr, startOfTodayMillis()) {
        val startOfToday = startOfTodayMillis()
        loggedSets.filter { it.dayOfWeek == todayStr && it.timestamp >= startOfToday }
    }

    val expandedExerciseIds = remember { mutableStateListOf<Long>() }
    val listState = rememberLazyListState()

    var pendingScrollIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingScrollIndex) {
        pendingScrollIndex?.let { index ->
            val headerCount = 5
            val scrollOffset = with(density) { 32.dp.roundToPx() }
            listState.animateScrollToItem(headerCount + index, -scrollOffset)
            pendingScrollIndex = null
        }
    }

    val nextUpIndex = remember(todayExercises, todayLoggedSets) {
        todayExercises.indexOfFirst { ex ->
            todayLoggedSets.filter { it.exerciseName == ex.name }.size < ex.targetSets
        }
    }

    // The day is FINISHED when every scheduled exercise has its target sets
    // (the same -1 the "next up" highlighting answers). Owner, 2026-10-17:
    // the recap REPLACES the schedule section once that happens - "not have
    // both shown" - so Home reads as the plan while training and as the result
    // once done. A rest day keeps its "no exercises today" card: an empty
    // schedule is not a finished workout.
    val showRecapInsteadOfSchedule =
        todayExercises.isNotEmpty() && nextUpIndex == -1 && todayRecap != null

    var hasAutoScrolled by remember { mutableStateOf(false) }
    // The rank scale, opened from the Overall Level card: the card states one
    // band, and the table is what makes it readable as a scale.
    var showRankTable by remember { mutableStateOf(false) }
    LaunchedEffect(todayExercises) {
        // Nothing to scroll to when the list has been swapped for the recap.
        if (todayExercises.isNotEmpty() && !hasAutoScrolled && !showRecapInsteadOfSchedule) {
            val indexToScroll = if (nextUpIndex == -1) todayExercises.size - 1 else nextUpIndex
            
            if (expandedExerciseIds.isEmpty() && nextUpIndex != -1) {
                expandedExerciseIds.add(todayExercises[nextUpIndex].id)
            }
            
            val headerCount = 5
            val scrollOffset = with(density) { 16.dp.roundToPx() }
            listState.animateScrollToItem(headerCount + indexToScroll, -scrollOffset)
            hasAutoScrolled = true
        }
    }

    // The consecutive-days streak no longer lives on this screen: the slot below
    // the hero reports the overall level instead. The streak itself is unchanged
    // and still shown on the Analytics screen ("Consecutive Days").
    // Non-null exactly when the calculator had enough exercises to report a
    // level, so one null check drives both the value and the "locked" hint.
    val overallLevel = userStats?.takeIf { it.overallLevelReady }?.overallStrengthLevel
    val isDeveloper = LocalDeveloperSkin.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = window.screenPadding)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                })
            }
    ) {
        Spacer(modifier = Modifier.height(window.sectionSpacing))

        // TOP APP HEADER — "Smart Workout Assistant" is one of the longest titles in the
        // app (and longer still in DE/IT), so it goes through ScreenHeader which lets the
        // title wrap inside its own column instead of squeezing whatever sits beside it.
        ScreenHeader(
            title = getString("smart_workout_assistant"),
            icon = Icons.Default.Home,
            // The tab titles wear the wordmark's face (see brandTabTitleStyle).
            titleStyle = brandTabTitleStyle()
        )

        Spacer(modifier = Modifier.height(window.sectionSpacing))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth()
        ) {
            // HERO BANNER - WORKOUT NOW PROMINENT TRIGGER
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    border = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { testTag = "hero_workout_now_card" }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    )
                                )
                            )
                            .padding(window.cardPadding)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(20.dp),
                                    border = null) {
                                    Text(
                                        text = getString("todays_workout"),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }

                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(28.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            val dayName = when (todayStr.uppercase()) {
                                "MONDAY" -> getString("monday")
                                "TUESDAY" -> getString("tuesday")
                                "WEDNESDAY" -> getString("wednesday")
                                "THURSDAY" -> getString("thursday")
                                "FRIDAY" -> getString("friday")
                                "SATURDAY" -> getString("saturday")
                                "SUNDAY" -> getString("sunday")
                                else -> todayStr
                            }

                            val focusSubtitle = if (todayExercises.isNotEmpty()) {
                                todayExercises.map { effectiveMuscleGroup(it.name, it.muscleGroup) }
                                    .map { getString(com.grafizum.repio.ui.components.getUpperCategoryKey(it)) }
                                    .distinct()
                                    .joinToString(", ")
                            } else {
                                if (todayRoutineDay != null && !todayRoutineDay.isRestDay) {
                                    val translatedTitle = com.grafizum.repio.ui.components.translateDayTitle(todayRoutineDay.title)
                                    if (translatedTitle.contains("—")) {
                                        translatedTitle.substringAfter("—").trim()
                                    } else if (translatedTitle.contains("-")) {
                                        translatedTitle.substringAfter("-").trim()
                                    } else {
                                        translatedTitle
                                    }
                                } else {
                                    ""
                                }
                            }

                            // The day wears the same face as the day title at the top of
                            // the My Workout tab (brandTabTitleStyle), so the two tabs name
                            // the same day the same way instead of Home using plain
                            // ExtraBold body type (owner, 2026-12-03).
                            Text(
                                text = dayName,
                                style = brandTabTitleStyle(),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (focusSubtitle.isNotBlank()) {
                                Text(
                                    text = focusSubtitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Text(
                                text = if (todayRoutineDay?.isRestDay == true) {
                                    getString("rest_day_active")
                                } else {
                                    getQuantityString("exercises_scheduled", todayExercises.size)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(20.dp))

                            // SINGLE TAP WORKOUT NOW BUTTON
                            Button(
                                onClick = {
                                    viewModel.selectDayForWorkoutNow(todayStr)
                                    onNavigateToWorkoutNow()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(16.dp),
                                border = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .semantics { testTag = "workout_now_button" }
                            ) {
                                Text(
                                    text = getString("workout_now"),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.5.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(window.sectionSpacing)) }

            // OVERALL LEVEL — the app-wide strength stat, replacing the streak
            // that used to sit here. It is derived (see OverallLevelCalculator),
            // so it is read straight from user_stats and never computed in the UI.
            item {
                val level = overallLevel
                // Null until the calculator has enough exercises, so an unrated
                // user shows no badge rather than a bottom-tier one.
                val rank = OverallLevelRank.of(userStats)
                // Long-press (or hover) explains where the number comes from — the
                // five-exercise requirement is not self-evident from a bare "—",
                // and the letter alone does not say what the next rank is.
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = {
                        PlainTooltip {
                            OverallLevelTooltip(
                                level = level,
                                rank = rank,
                                exerciseCount = userStats?.exercisesCountForLevel ?: 0
                            )
                        }
                    },
                    state = rememberTooltipState()
                ) {
                    StatCard(
                        title = getString("overall_level_label"),
                        // The RANK, never the percentage. The owner ruled
                        // (2026-10-02) that the 0-100 figure and the median behind
                        // it stay backend-only, so the headline number a user reads
                        // is the letter their progress has earned. The figure is
                        // still computed and still stored - it is what the letter is
                        // derived from - it just is not printed.
                        value = if (level != null && rank != null) {
                            // The LEVEL, not the rank word. The owner asked for
                            // "the actual level with only the rank symbol next to
                            // it": the letter is already the card's leading badge
                            // (RankBadge below), so printing "Rank E" as well
                            // said the same thing twice and hid the one number
                            // that moves every session.
                            getString(
                                "overall_level_value_format",
                                OverallLevelRank.displayLevel(level)
                            )
                        } else {
                            getString("overall_level_none")
                        },
                        subtitle = "",
                        // The rank letter takes the slot the trophy used to own, so
                        // it reads BEFORE the number rather than after it, in the same
                        // themed tile every other stat on this screen uses. With no
                        // rank yet there is no letter to show, and `leading` wins over
                        // `icon`, so the trophy falls back into the same tile rather
                        // than leaving it empty.
                        icon = if (rank == null) Icons.Default.EmojiEvents else null,
                        iconColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRankTable = true },
                        badgeText = if (level != null) {
                            null
                        } else {
                            getString("overall_level_not_ready")
                        },
                        compact = true,
                        leading = if (rank != null) {
                            {
                                RankBadge(
                                    rank = rank.rank,
                                    contentDescription = getString("rank_badge_content_desc", rank.letter),
                                    size = 40.dp
                                )
                            }
                        } else {
                            null
                        }
                    )
                }

                // Tapping the card opens the whole scale. Long-press already
                // explains where the number comes from (the tooltip above); this
                // answers the other question a bare letter raises — what the
                // letters are, and which levels each one covers.
                if (showRankTable) {
                    OverallLevelRanksDialog(
                        currentLevel = level?.let { OverallLevelRank.displayLevel(it) },
                        currentRank = rank,
                        onDismiss = { showRankTable = false }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(window.sectionSpacing)) }

            if (showRecapInsteadOfSchedule) {
                // THE SWAP: done for the day, so Home answers "what was
                // done" instead of "what is planned" - never both at once
                // (owner, 2026-10-17: "i want 'session recap' instead of
                // 'todays schedule' ... and not have both shown"). The card
                // is the same [WorkoutRecapCard] the Workout Now completion
                // view shows - one source, one rendering.
                item {
                    // The finished label now lives INSIDE the card as its
                    // header (owner correction, same day) — one box, not two.
                    todayRecap?.let { recap ->
                        WorkoutRecapCard(recap = recap)
                    }
                }
            } else {
                // TODAY'S EXERCISES LIST PREVIEW
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = getString("todays_schedule"),
                            style = brandTitleStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)),
                            // weight only, never fill: the "expand all" chip keeps its size and a
                            // long translated title ellipsizes rather than squeezing it.
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val isAllExpanded by remember(todayExercises, expandedExerciseIds) {
                            derivedStateOf { 
                                todayExercises.isNotEmpty() && expandedExerciseIds.size == todayExercises.size 
                            }
                        }
                        Surface(
                            onClick = {
                                if (isAllExpanded) {
                                    expandedExerciseIds.clear()
                                } else {
                                    expandedExerciseIds.clear()
                                    expandedExerciseIds.addAll(todayExercises.map { it.id })
                                }
                            },
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(bottom = 2.dp, end = 4.dp)
                        ) {
                            Text(
                                text = if (isAllExpanded) getString("collapse_all") else getString("expand_all"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (todayExercises.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = getString("no_exercises_today"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(todayExercises, key = { _, ex -> ex.id }) { index, exercise ->
                        val isLast = index == todayExercises.size - 1
                        val setsForThisExercise = remember(todayLoggedSets, exercise.name) {
                            todayLoggedSets.filter { it.exerciseName == exercise.name }
                        }
                        val isCompleted = setsForThisExercise.size >= exercise.targetSets
                        val isExpanded = expandedExerciseIds.contains(exercise.id)
                        val isActive = index == nextUpIndex

                        val primaryColor = MaterialTheme.colorScheme.primary
                        val primaryDisabledColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        val outlineColor = MaterialTheme.colorScheme.outline
                    
                        val lineColor = if (isCompleted) primaryColor else primaryDisabledColor

                        // Calculate previous item's line color state
                        val prevCompleted = if (index > 0) {
                            val prevExercise = todayExercises[index - 1]
                            val prevSets = todayLoggedSets.filter { it.exerciseName == prevExercise.name }
                            prevSets.size >= prevExercise.targetSets
                        } else false

                        val prevLineColor = if (prevCompleted) primaryColor else primaryDisabledColor

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .drawBehind {
                                    // THE SPINE HAS TO MIRROR WITH THE ROW.
                                    //
                                    // `drawBehind` works in PHYSICAL pixels - it has no start and
                                    // no end, so a flat `18.dp.toPx()` is always the LEFT edge.
                                    // The row's children do mirror: under an RTL configuration the
                                    // 36dp dot box becomes the rightmost child and the titles align
                                    // to the right. The line stayed on the left while the rest of
                                    // the row moved right, which is the Home screen in the owner's
                                    // Arabic screenshot: the timeline walked down the wrong side of
                                    // every exercise. Measure the same 18dp from the row's real
                                    // start instead, so the line sits through the centre of the dot
                                    // box in either direction.
                                    val startInset = 18.dp.toPx()
                                    val centerX = if (layoutDirection == LayoutDirection.Rtl) {
                                        size.width - startInset
                                    } else {
                                        startInset
                                    }
                                    val dotCenterY = 12.dp.toPx() // Align with Title text center (Box height 24 / 2)
                                
                                    // Calculate gap based on symbol size
                                    val symbolRadius = if (isCompleted) 14.dp.toPx() // Check icon (24dp + small buffer)
                                                      else if (isActive) 10.dp.toPx() // Active dot (16dp + buffer)
                                                      else 8.dp.toPx() // Inactive dot (12dp + buffer)
                                
                                    val gap = 2.dp.toPx() // Additional clean space
                                    val totalGap = symbolRadius + gap

                                    // Line ABOVE the dot (except for the first item)
                                    if (index > 0) {
                                        val lineEndY = dotCenterY - totalGap
                                        if (lineEndY > 0) {
                                            drawLine(
                                                color = prevLineColor,
                                                start = androidx.compose.ui.geometry.Offset(centerX, 0f),
                                                end = androidx.compose.ui.geometry.Offset(centerX, lineEndY),
                                                strokeWidth = 3.dp.toPx()
                                            )
                                        }
                                    }

                                    // Line BELOW the dot (except for the last item)
                                    if (!isLast) {
                                        val lineStartY = dotCenterY + totalGap
                                        if (lineStartY < size.height) {
                                            drawLine(
                                                color = lineColor,
                                                start = androidx.compose.ui.geometry.Offset(centerX, lineStartY),
                                                end = androidx.compose.ui.geometry.Offset(centerX, size.height),
                                                strokeWidth = 3.dp.toPx()
                                            )
                                        }
                                    }
                                }
                                .clickable {
                                    if (isExpanded) {
                                        expandedExerciseIds.remove(exercise.id)
                                    } else {
                                        expandedExerciseIds.clear()
                                        expandedExerciseIds.add(exercise.id)
                                        pendingScrollIndex = index
                                    }
                                }
                        ) {
                            // Timeline Column (Just the dot/icon)
                            Box(
                                modifier = Modifier.width(36.dp).height(24.dp), // Height 24 to match title line height
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCompleted) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = primaryColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(if (isActive) 16.dp else 12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isActive) primaryColor 
                                                else outlineColor.copy(alpha = 0.4f)
                                            )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            // Exercise Info Column
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = 20.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = translateExerciseName(exercise.name),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (isActive || isExpanded) FontWeight.Black else FontWeight.Bold,
                                            lineHeight = 24.sp
                                        ),
                                        color = when {
                                            isExpanded -> MaterialTheme.colorScheme.primary
                                            isActive -> MaterialTheme.colorScheme.primary
                                            isCompleted -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f),
                                        maxLines = if (isExpanded) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (isExpanded) {
                                        Icon(
                                            imageVector = Icons.Default.ExpandLess,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            
                                Spacer(modifier = Modifier.height(2.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        // THE LEVEL AND THE SETS, THE SAME LINE THE EDIT SCREEN
                                        // DRAWS. Owner, 2026-12-02 (task_4m225u49153h2q512s0p612b):
                                        // *"Sets and reps of the exervises in the home screen are not
                                        // at all accurate, replace them with the level and sets system
                                        // the same that is in the edit screen."* It said "3 sets x
                                        // 8-12 reps" - the ROW's stored range, which the level system
                                        // then overrides, so the schedule and the card disagreed on
                                        // every levelled exercise. A level-managed row now reads
                                        // "Level 6 x 3 sets"; a movement with no ladder (a custom
                                        // exercise, or the level system switched off) keeps the old
                                        // sets-and-reps line, because there is no level to name.
                                        text = if (viewModel.isExerciseLevelManaged(exercise.name)) {
                                            // Read through the revision so a level picked in the editor
                                            // is on this row the moment Home is drawn again.
                                            progressionRevision
                                            exerciseLevelSummaryLabel(
                                                targetSets = exercise.targetSets,
                                                level = viewModel.storedProgressionLevel(exercise.name),
                                            )
                                        } else {
                                            exerciseSetsSummaryLabel(
                                                exerciseName = exercise.name,
                                                targetSets = exercise.targetSets,
                                                storedTarget = exercise.targetReps,
                                                prescribed = viewModel.progressionDisplayLevel(exercise.name)
                                                    ?.let { viewModel.progressionPrescribedAt(exercise.name, it) },
                                            )
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (exercise.tempo.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = getTempoLabel(exercise.tempo),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(muscleGroupColor(effectiveMuscleGroup(exercise.name, exercise.muscleGroup)))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = formatMuscleGroup(exercise.muscleGroup, exercise.name),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        // Same hue family as the dot, Home's chip and the Analytics
                                        // breakdown, but read as TEXT: on light themes the deep tone
                                        // keeps yellow/amber hues legible on the near-white surface.
                                        color = muscleGroupTextColor(effectiveMuscleGroup(exercise.name, exercise.muscleGroup)),
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // WHAT THE SET IS SUPPOSED TO FEEL LIKE, on the list a user reads
                                // BEFORE training rather than only where the routine is edited.
                                //
                                // Owner prompt, 2026-10-15: RPE and RIR "integrated in the workout
                                // creation or exercises (just as labels for users nothing more)".
                                //
                                // IT GETS ITS OWN LINE, and that is a measurement, not a preference.
                                // On the 1080px emulator, inline after the sets summary it rendered
                                // 512-905 and squeezed the muscle group from 255px to its own
                                // ellipsis at 58px - the row's fixed content (310px of summary, 393px
                                // of label, 66px of dot and gaps) is already over the 840px the row
                                // has to spend, so SOMETHING had to lose and it was the group name.
                                // A short form would not have saved it (even "RPE 7 - 3 RIR" leaves
                                // the name 112px of the 255 it needs), so the figure moves instead of
                                // the group: nothing on the summary line changes width, and the label
                                // is measured here against the full row.
                                //
                                // Same helper as the card, so the two can never describe one value
                                // two ways, and the same "word (figures)" form - a summary that
                                // abbreviates what the card spells out is a second vocabulary.
                                if (exercise.targetIntensity.isNotBlank()) {
                                    val displayIntensity = displayIntensityLabel(exercise.targetIntensity)
                                    if (displayIntensity.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "• $displayIntensity",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)) + 
                                            expandVertically(animationSpec = spring(stiffness = Spring.StiffnessLow), expandFrom = Alignment.Top),
                                    exit = fadeOut(animationSpec = spring(stiffness = Spring.StiffnessLow)) + 
                                           shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessLow), shrinkTowards = Alignment.Top)
                                ) {
                                    Column {
                                        val (description, _) = getExerciseDetails(exercise.name, exercise.muscleGroup, exercise.targetIntensity)
                                    
                                        Spacer(modifier = Modifier.height(10.dp))
                                        if (description.isNotBlank()) {
                                            Text(
                                                text = description,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

