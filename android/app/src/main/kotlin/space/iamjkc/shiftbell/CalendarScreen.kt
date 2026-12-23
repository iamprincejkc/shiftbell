package space.iamjkc.shiftbell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.iamjkc.shiftbell.core.Alarm
import space.iamjkc.shiftbell.core.AlarmCalendar
import space.iamjkc.shiftbell.core.AlarmCopy
import space.iamjkc.shiftbell.core.CalendarDay
import space.iamjkc.shiftbell.core.OneTimeStatus
import space.iamjkc.shiftbell.core.ShiftbellSettings
import space.iamjkc.shiftbell.core.ShiftbellState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** A day shows at most this many dots; the list under the month names every alarm. */
private const val DOTS = 3

/**
 * The one-time alarms by date: a month of dots, and the selected day's alarms under it. The selected day decides the
 * month too, so changing month is selecting a day in it.
 */
@Composable
internal fun CalendarScreen(
    settings: ShiftbellSettings,
    state: ShiftbellState,
    now: LocalDateTime,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onBack: () -> Unit,
    onToggle: (Alarm, Boolean) -> Unit,
    onEdit: (Alarm) -> Unit,
    onAdd: (LocalDate) -> Unit,
) {
    val today = now.toLocalDate()
    val month = YearMonth.from(selected)
    val days = AlarmCalendar.month(settings, state, month, now)
    fun show(other: YearMonth) = onSelect(AlarmCalendar.dayToShow(settings, other, today))
    // The gesture outlives a month change, so it must call the newest step, not the one it started with.
    val step by rememberUpdatedState { by: Long -> show(month.plusMonths(by)) }

    Box(Modifier.fillMaxSize().background(Palette.Paper)) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Calendar", Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                IconText("✕", onBack, "Close calendar")
            }
            Text("Alarms that ring once", color = Palette.InkSoft, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(AlarmCalendar.monthTitle(month), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                if (selected != today) {
                    TextButton(onClick = { onSelect(today) }) { Text("Today", color = Palette.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
                IconText("‹", { show(month.minusMonths(1)) }, "Previous month")
                IconText("›", { show(month.plusMonths(1)) }, "Next month")
            }

            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged <= -60.dp.toPx()) step(1) else if (dragged >= 60.dp.toPx()) step(-1) },
                    ) { _, by -> dragged += by }
                },
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics { }) {
                    for (day in DayOfWeek.entries) {
                        Text(day.getDisplayName(TextStyle.NARROW, Locale.US), Modifier.weight(1f), color = Palette.InkFaint, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
                for (week in days.chunked(7)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (day in week) DayCell(day, today, day.date == selected, { onSelect(day.date) }, Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(AlarmCalendar.dayTitle(selected), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
            Spacer(Modifier.height(10.dp))
            val alarms = days.first { it.date == selected }.alarms
            if (alarms.isEmpty()) {
                Text("No one-time alarm on this day.", color = Palette.InkSoft, fontSize = 14.sp)
            }
            for (once in alarms) {
                AlarmRow(
                    once.alarm,
                    onToggle = { onToggle(once.alarm, it) },
                    onClick = { onEdit(once.alarm) },
                    detail = once.detail,
                    dimmed = once.status != OneTimeStatus.Upcoming,
                    canSwitch = !once.alarm.isOver(now),
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(88.dp))
        }

        if (selected >= today) {
            AddAlarmButton({ onAdd(selected) }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp))
        }
    }
}

@Composable
private fun DayCell(day: CalendarDay, today: LocalDate, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val isToday = day.date == today
    val spoken = buildList {
        add(AlarmCalendar.dayTitle(day.date) + if (isToday) ", today" else "")
        day.alarms.forEach { add("${it.alarm.name} ${AlarmCopy.time(it.alarm.ringAt)}") }
    }.joinToString(", ")
    Surface(
        onClick = onClick,
        color = if (selected) Palette.Card else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(1.5.dp, Palette.Ink) else null,
        modifier = modifier
            .padding(1.dp)
            .height(50.dp)
            .alpha(if (day.inMonth) 1f else 0.35f)
            .clearAndSetSemantics {
                contentDescription = spoken
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(26.dp).background(if (isToday) Palette.Amber else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                Text("${day.date.dayOfMonth}", color = if (isToday) Palette.OnAccent else Palette.Ink, fontSize = 14.sp, fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal)
            }
            Row(Modifier.height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                // What is still to come first, so finished alarms never push it past the last dot.
                for (once in day.alarms.sortedBy { it.status != OneTimeStatus.Upcoming }.take(DOTS)) {
                    Box(Modifier.size(6.dp).background(if (once.status == OneTimeStatus.Upcoming) accent(once.alarm.role) else Palette.InkFaint.copy(alpha = 0.55f), CircleShape))
                }
            }
        }
    }
}

/** Opens the calendar from Home. Drawn, because the calendar character is a colour emoji next to the plain gear. */
@Composable
internal fun CalendarButton(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color.Transparent, modifier = Modifier.size(44.dp).semantics { contentDescription = "Calendar" }) {
        val ink = Palette.InkSoft
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                val line = 1.7.dp.toPx()
                val top = 3.dp.toPx()
                drawRoundRect(
                    ink,
                    topLeft = Offset(line / 2, top),
                    size = Size(size.width - line, size.height - top - line / 2),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    style = Stroke(line),
                )
                drawLine(ink, Offset(line / 2, 8.dp.toPx()), Offset(size.width - line / 2, 8.dp.toPx()), line)
                for (x in listOf(6.dp.toPx(), size.width - 6.dp.toPx())) {
                    drawLine(ink, Offset(x, line / 2), Offset(x, 5.dp.toPx()), line, StrokeCap.Round)
                }
            }
        }
    }
}
