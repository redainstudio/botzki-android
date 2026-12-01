package com.botzki.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.model.BillingCycle
import com.botzki.android.model.LeadCaptureData
import com.botzki.android.model.MicroWidgetData
import kotlin.math.roundToInt

@Composable
internal fun BotzkiWrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 6.dp,
    verticalSpacing: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val hSpacePx = horizontalSpacing.roundToPx()
        val vSpacePx = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<Placeable>>()
        val rowHeights = mutableListOf<Int>()
        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0
        var currentRowHeight = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentRowWidth + hSpacePx + placeable.width
            if (currentRow.isNotEmpty() && maxWidth != Int.MAX_VALUE && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowHeights.add(currentRowHeight)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
                currentRowHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentRowWidth = neededWidth
                currentRowHeight = maxOf(currentRowHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
        }

        val totalWidth = if (constraints.hasFixedWidth) {
            maxWidth
        } else {
            val widest = rows.maxOfOrNull { row ->
                row.sumOf { it.width } + hSpacePx * (row.size - 1).coerceAtLeast(0)
            } ?: 0
            widest.coerceIn(constraints.minWidth, maxWidth)
        }
        val totalHeight = (rowHeights.sum() + vSpacePx * (rows.size - 1).coerceAtLeast(0))
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIndex, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y)
                    x += placeable.width + hSpacePx
                }
                y += rowHeights[rowIndex] + vSpacePx
            }
        }
    }
}

@Composable
fun BotzkiMicroWidgetView(
    widget: MicroWidgetData,
    palette: BotzkiPalette,
    onActionMessage: (String) -> Unit = {},
    onFeedbackRating: (Int) -> Unit = {}
) {
    when (widget.type.lowercase()) {
        "calculator" -> BotzkiCalculatorWidget(widget, palette)
        "scheduler" -> BotzkiSchedulerWidget(widget, palette, onActionMessage)
        "nps_poll" -> BotzkiNpsWidget(widget, palette, onFeedbackRating)
    }
}

@Composable
private fun BotzkiRangeSlider(
    value: Int,
    min: Int,
    max: Int,
    primaryColor: Color,
    trackColor: Color,
    onValueChange: (Int) -> Unit
) {
    val safeMax = if (max > min) max else min + 1
    val fraction = ((value - min).toFloat() / (safeMax - min).toFloat()).coerceIn(0f, 1f)
    val thumbSize = 16.dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val thumbSizePx = with(density) { thumbSize.toPx() }
        val usableWidthPx = (totalWidthPx - thumbSizePx).coerceAtLeast(1f)

        fun updateFromPx(xPx: Float) {
            val clamped = ((xPx - thumbSizePx / 2f) / usableWidthPx).coerceIn(0f, 1f)
            val next = (min + clamped * (safeMax - min)).roundToInt().coerceIn(min, safeMax)
            onValueChange(next)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(min, safeMax) {
                    detectTapGestures { offset -> updateFromPx(offset.x) }
                }
                .pointerInput(min, safeMax) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Inactive track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(trackColor)
            )
            // Active track
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.01f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(primaryColor)
            )
            // Circular thumb
            val offsetX = (fraction * usableWidthPx).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX, 0) }
                    .size(thumbSize)
                    .shadow(2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(2.5.dp, primaryColor, CircleShape)
            )
        }
    }
}

@Composable
fun BotzkiCalculatorWidget(
    widget: MicroWidgetData,
    palette: BotzkiPalette
) {
    val context = LocalContext.current
    val minUnits = widget.minUnits ?: 1
    val maxUnits = widget.maxUnits ?: 100
    var units by remember { mutableIntStateOf((widget.defaultUnits ?: 10).coerceIn(minUnits, maxUnits)) }
    val cycles = remember(widget.billingCycles) {
        widget.billingCycles.ifEmpty {
            listOf(
                BillingCycle("Monthly", 0.0),
                BillingCycle("Annual (-20%)", 0.20)
            )
        }
    }
    var selectedCycleIdx by remember { mutableIntStateOf(0) }
    val activeCycle = cycles.getOrElse(selectedCycleIdx) { cycles.first() }
    val basePrice = widget.basePrice ?: 29.0
    val unitPrice = widget.unitPrice ?: 10.0
    val rawTotal = basePrice + (units * unitPrice)
    val discounted = (rawTotal * (1.0 - activeCycle.discount)).roundToInt()

    val accentSky = Color(0xFF0EA5E9)
    val cardBg = accentSky.copy(alpha = if (palette.isDark) 0.08f else 0.04f)
    val cardBorder = accentSky.copy(alpha = if (palette.isDark) 0.22f else 0.16f)
    val titleColor = if (palette.isDark) Color(0xFFF0F9FF) else Color(0xFF0369A1)
    val badgeBg = accentSky.copy(alpha = if (palette.isDark) 0.20f else 0.12f)
    val badgeText = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header + Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = widget.title ?: "Cost & Pricing Estimator",
                    color = titleColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CALCULATOR",
                        color = badgeText,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    )
                }
            }

            // Segmented Billing Control
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (palette.isDark) Color.Black.copy(alpha = 0.25f)
                        else Color.Black.copy(alpha = 0.05f)
                    )
                    .padding(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    cycles.forEachIndexed { idx, cycle ->
                        val selected = idx == selectedCycleIdx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (selected) palette.primary else Color.Transparent)
                                .clickable { selectedCycleIdx = idx }
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cycle.label.replace("Annually", "Annual"),
                                color = if (selected) Color.White else palette.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Quantity Label + Slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quantity (${widget.unitName ?: "seats"}):",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Text(
                        text = "$units",
                        color = badgeText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                BotzkiRangeSlider(
                    value = units,
                    min = minUnits,
                    max = maxUnits,
                    primaryColor = palette.primary,
                    trackColor = if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFFCBD5E1),
                    onValueChange = { units = it }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        if (palette.isDark) Color.White.copy(alpha = 0.08f)
                        else Color.Black.copy(alpha = 0.06f)
                    )
            )

            // Compact Price + Action Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "$$discounted",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "/mo",
                        color = palette.textSecondary,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                    if (activeCycle.discount > 0.0) {
                        Text(
                            text = "$${rawTotal.roundToInt()}",
                            color = palette.textSecondary.copy(alpha = 0.65f),
                            fontSize = 10.sp,
                            textDecoration = TextDecoration.LineThrough,
                            modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)
                        )
                    }
                }

                if (!widget.ctaUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.primary)
                            .clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(widget.ctaUrl)))
                                } catch (_: Exception) {}
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${widget.ctaLabel ?: "Choose Plan"} →",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BotzkiSchedulerWidget(
    widget: MicroWidgetData,
    palette: BotzkiPalette,
    onBooked: (String) -> Unit
) {
    val dates = remember(widget.availableDates) {
        widget.availableDates.ifEmpty { listOf("Tomorrow", "In 2 Days", "In 3 Days") }
    }
    val slots = remember(widget.availableSlots) {
        widget.availableSlots.ifEmpty { listOf("09:00 AM", "11:00 AM", "02:00 PM", "04:00 PM") }
    }
    var selectedDate by remember { mutableStateOf(dates.first()) }
    var selectedSlot by remember { mutableStateOf(slots.first()) }
    var confirmed by remember { mutableStateOf(false) }

    if (confirmed) {
        val emerald = Color(0xFF10B981)
        Surface(
            color = emerald.copy(alpha = if (palette.isDark) 0.15f else 0.10f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, emerald.copy(alpha = if (palette.isDark) 0.35f else 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
                Text(
                    text = "Confirmed: $selectedDate at $selectedSlot (${widget.timezone ?: "UTC"})",
                    color = palette.success,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        return
    }

    val indigo = Color(0xFF6366F1)
    val cardBg = indigo.copy(alpha = if (palette.isDark) 0.08f else 0.04f)
    val cardBorder = indigo.copy(alpha = if (palette.isDark) 0.25f else 0.18f)
    val titleColor = if (palette.isDark) Color(0xFFE0E7FF) else Color(0xFF3730A3)
    val badgeBg = indigo.copy(alpha = if (palette.isDark) 0.20f else 0.12f)
    val badgeText = if (palette.isDark) Color(0xFFA5B4FC) else Color(0xFF4F46E5)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = widget.title ?: "Schedule a Demo",
                    color = titleColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${widget.durationMinutes ?: 30}m",
                        color = badgeText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Select Date:",
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                BotzkiWrapRow(
                    horizontalSpacing = 5.dp,
                    verticalSpacing = 5.dp
                ) {
                    dates.forEach { d ->
                        val selected = d == selectedDate
                        Surface(
                            color = if (selected) palette.primary else Color.Transparent,
                            shape = RoundedCornerShape(5.dp),
                            border = if (selected) null else BorderStroke(1.dp, palette.border),
                            modifier = Modifier.clickable { selectedDate = d }
                        ) {
                            Text(
                                text = d,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Select Time (${widget.timezone ?: "UTC"}):",
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                BotzkiWrapRow(
                    horizontalSpacing = 5.dp,
                    verticalSpacing = 5.dp
                ) {
                    slots.forEach { s ->
                        val selected = s == selectedSlot
                        Surface(
                            color = if (selected) palette.primary else Color.Transparent,
                            shape = RoundedCornerShape(5.dp),
                            border = if (selected) null else BorderStroke(1.dp, palette.border),
                            modifier = Modifier.clickable { selectedSlot = s }
                        ) {
                            Text(
                                text = s,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    confirmed = true
                    onBooked("I'd like to book $selectedDate at $selectedSlot (${widget.timezone ?: "UTC"}).".trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(widget.submitLabel ?: "Confirm Booking", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun BotzkiNpsWidget(
    widget: MicroWidgetData,
    palette: BotzkiPalette,
    onRate: (Int) -> Unit
) {
    var ratedScore by remember { mutableStateOf<Int?>(null) }
    val isStars = widget.scaleType == "stars_5"
    val maxScore = if (isStars) 5 else 10

    if (ratedScore != null) {
        val emerald = Color(0xFF10B981)
        Surface(
            color = emerald.copy(alpha = if (palette.isDark) 0.15f else 0.10f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, emerald.copy(alpha = if (palette.isDark) 0.30f else 0.20f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "★ Thank you for your feedback! ($ratedScore / $maxScore)",
                color = palette.success,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        return
    }

    val amber = Color(0xFFF59E0B)
    val cardBg = amber.copy(alpha = if (palette.isDark) 0.08f else 0.05f)
    val cardBorder = amber.copy(alpha = if (palette.isDark) 0.25f else 0.18f)
    val titleColor = if (palette.isDark) Color(0xFFFEF3C7) else Color(0xFF92400E)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = widget.question ?: "How satisfied are you with this answer?",
                color = titleColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (isStars) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (1..5).forEach { star ->
                        Icon(
                            imageVector = Icons.Rounded.StarBorder,
                            contentDescription = "$star stars",
                            tint = amber,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(24.dp)
                                .clickable {
                                    ratedScore = star
                                    onRate(star)
                                }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    (1..10).forEach { score ->
                        Surface(
                            color = palette.surface,
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    ratedScore = score
                                    onRate(score)
                                }
                        ) {
                            Text(
                                text = "$score",
                                color = palette.textPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (!widget.minLabel.isNullOrBlank() || !widget.maxLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = widget.minLabel.orEmpty(),
                        color = palette.textSecondary,
                        fontSize = 9.5.sp
                    )
                    Text(
                        text = widget.maxLabel.orEmpty(),
                        color = palette.textSecondary,
                        fontSize = 9.5.sp
                    )
                }
            }
        }
    }
}

@Composable
fun BotzkiLeadCaptureWidget(
    leadCapture: LeadCaptureData,
    palette: BotzkiPalette,
    onSubmit: (email: String, name: String?, phone: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (leadCapture.submitted) {
                Text(
                    text = "Thanks! Our team will reach out shortly.",
                    color = palette.success,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = leadCapture.title ?: "Share your contact details",
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!leadCapture.description.isNullOrBlank()) {
                    Text(leadCapture.description, color = palette.textSecondary, fontSize = 11.sp)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email *", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { if (email.contains("@")) onSubmit(email.trim(), name.ifBlank { null }, phone.ifBlank { null }) },
                    enabled = email.contains("@"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(7.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Text("Submit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
