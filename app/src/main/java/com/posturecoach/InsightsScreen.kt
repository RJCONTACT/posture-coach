package com.posturecoach

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val examples = listOf(
    Triple("This week", "Workouts, sets and reps, next to last week", "M8 42V28M22 42V16M36 42V32M50 42V10M64 42V22"),
    Triple("One exercise over time", "Your reps, with the good ones marked", "M6 38 22 26 38 30 66 8"),
    Triple("Weight lifted", "The heaviest weight in each workout", "M12 24h48M18 12v24M54 12v24M10 18v12M62 18v12"),
    Triple("Work on this", "The correction that comes up most", "M54 24a18 18 0 1 1-36 0a18 18 0 1 1 36 0ZM42 24a6 6 0 1 1-12 0a6 6 0 1 1 12 0Z"),
).map { (title, about, path) -> Triple(title, about, Icon(path, width = 72f, height = 48f, line = 4f)) }

/** What will come here. Nothing is worked out yet, and it says so. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.Insights(m: CoachModel) {
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Title("Insights"); SoonTag("Coming soon", 14, 12.dp, Modifier.align(Alignment.CenterVertically)) }
    Quiet("Your progress will show here, worked out from the sets in your History.", Modifier.padding(top = 12.dp, bottom = 14.dp))
    examples.forEach { (title, about, icon) ->
        Row(Modifier.padding(bottom = 12.dp).card().padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(96.dp, 72.dp).clip(RoundedCornerShape(16.dp)).background(Palette.tint), Alignment.Center) { Draw(icon, 48.dp, Color(0xFF6F9FE8)) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Heading(title); Quiet(about) }
        }
    }
    Pill("See your History", Modifier.padding(top = 4.dp)) { m.go(Tab.HISTORY) }
}
