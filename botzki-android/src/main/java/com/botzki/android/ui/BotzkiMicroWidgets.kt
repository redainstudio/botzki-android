package com.botzki.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.model.BillingCycle
import com.botzki.android.model.LeadCaptureData
import com.botzki.android.model.MicroWidgetData
import kotlin.math.roundToInt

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
                BillingCycle("Annual (20% Off)", 0.20)
            )
        }
    }
    var selectedCycleIdx by remember { mutableIntStateOf(0) }
    val activeCycle = cycles.getOrElse(selectedCycleIdx) { cycles.first() }
    val basePrice = widget.basePrice ?: 29.0
    val unitPrice = widget.unitPrice ?: 10.0
    val rawTotal = basePrice + (units * unitPrice)
    val discounted = (rawTotal * (1.0 - activeCycle.discount)).roundToInt()

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                Text(
                    text = widget.title ?: "Cost & Pricing Estimator",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$$discounted / mo",
                color = palette.primary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${widget.unitName ?: "Seats"}: $units",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Slider(
                value = units.toFloat(),
                onValueChange = { units = it.roundToInt() },
                valueRange = minUnits.toFloat()..maxUnits.toFloat(),
                colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cycles.forEachIndexed { idx, cycle ->
                    val selected = idx == selectedCycleIdx
                    Surface(
                        color = if (selected) palette.primary else palette.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { selectedCycleIdx = idx }
                    ) {
                        Text(
                            text = cycle.label,
                            color = if (selected) Color.White else palette.textPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            if (!widget.ctaUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(widget.ctaUrl)))
                        } catch (_: Exception) {}
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(widget.ctaLabel ?: "Choose Plan", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotzkiSchedulerWidget(
    widget: MicroWidgetData,
    palette: BotzkiPalette,
    onBooked: (String) -> Unit
) {
    val dates = remember(widget.availableDates) {
        widget.availableDates.ifEmpty { listOf("Tomorrow", "Thu", "Fri") }
    }
    val slots = remember(widget.availableSlots) {
        widget.availableSlots.ifEmpty { listOf("10:00 AM", "2:00 PM", "4:30 PM") }
    }
    var selectedDate by remember { mutableStateOf(dates.first()) }
    var selectedSlot by remember { mutableStateOf(slots.first()) }
    var confirmed by remember { mutableStateOf(false) }

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (confirmed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Confirmed: $selectedDate at $selectedSlot (${widget.timezone ?: "UTC"})",
                        color = palette.success,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${widget.title ?: "Schedule a Demo"} (${widget.durationMinutes ?: 30}m)",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dates.forEach { d ->
                        val selected = d == selectedDate
                        Surface(
                            color = if (selected) palette.primary else palette.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { selectedDate = d }
                        ) {
                            Text(
                                text = d,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    slots.forEach { s ->
                        val selected = s == selectedSlot
                        Surface(
                            color = if (selected) palette.primary else palette.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { selectedSlot = s }
                        ) {
                            Text(
                                text = s,
                                color = if (selected) Color.White else palette.textPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        confirmed = true
                        onBooked("I'd like to book $selectedDate at $selectedSlot (${widget.timezone ?: "UTC"}).".trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(widget.submitLabel ?: "Confirm Booking", fontSize = 12.sp)
                }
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

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (ratedScore != null) {
                Text(
                    text = "Thank you for rating ($ratedScore)!",
                    color = palette.success,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = widget.question ?: "How satisfied are you with this answer?",
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (isStars) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { star ->
                            Icon(
                                imageVector = Icons.Rounded.StarBorder,
                                contentDescription = "$star stars",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier
                                    .size(26.dp)
                                    .clickable {
                                        ratedScore = star
                                        onRate(star)
                                    }
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { score ->
                            Surface(
                                color = palette.surfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable {
                                    ratedScore = score
                                    onRate(score)
                                }
                            ) {
                                Text(
                                    text = "$score",
                                    color = palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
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
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!leadCapture.description.isNullOrBlank()) {
                    Text(leadCapture.description, color = palette.textSecondary, fontSize = 11.5.sp)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email *", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { if (email.contains("@")) onSubmit(email.trim(), name.ifBlank { null }, phone.ifBlank { null }) },
                    enabled = email.contains("@"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Submit", fontSize = 12.sp)
                }
            }
        }
    }
}
