package com.wanderlust.app.ui.trips

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.domain.Baggage
import com.wanderlust.app.domain.Baggage.Bag
import com.wanderlust.app.domain.Directions
import com.wanderlust.app.ui.components.GlassCard
import kotlinx.coroutines.launch

private val CabinColor = Color(0xFF4F8CFF)
private val CheckedColor = Color(0xFFF29D38)
private val EitherColor = Color(0xFF8A90A6)

fun Bag.tint() = when (this) { Bag.CABIN -> CabinColor; Bag.CHECKED -> CheckedColor; Bag.EITHER -> EitherColor }

/** The airline baggage rules for this trip's flights, plus how the packing list splits between bags. */
@Composable
fun BaggageRulesCard(f: TripFull, modifier: Modifier = Modifier) {
    val rules = remember(f.transports) { Baggage.rulesFor(f.transports) }
    if (rules.isEmpty()) return
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val packing = f.checklist.filter { Baggage.isPackingList(it.listName) }
    val counts = packing.groupingBy { Baggage.bagOf(it) }.eachCount()
    val warnings = packing.count { Baggage.conflict(it) != null }
    GlassCard(modifier.fillMaxWidth(), onClick = { open = !open }) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Luggage, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Cabin or check-in", fontWeight = FontWeight.SemiBold)
                    Text(Bag.entries.filter { (counts[it] ?: 0) > 0 }.joinToString(" · ") { "${it.emoji} ${it.label} ${counts[it]}" }
                        .ifBlank { "Tags show where each item goes" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (warnings > 0) {
                    Icon(Icons.Default.Warning, "$warnings items break a baggage rule", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (open) "Hide rules" else "Show rules")
            }
            if (open) {
                rules.forEach { fr ->
                    Spacer(Modifier.height(12.dp))
                    Text("✈️ ${fr.label}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    val a = fr.airline
                    Text("🎒 Cabin: " + (a?.cabin ?: "Check your airline's allowance (usually 7–10 kg in economy)."), fontSize = 13.sp)
                    Text("🧳 Check-in: " + (fr.checked?.let { "$it (from your ticket)" } ?: "depends on your fare and route — see your ticket"), fontSize = 13.sp)
                    a?.powerBank?.let { Text("🔋 $it", fontSize = 13.sp) }
                    if (a != null) TextButton(onClick = { Directions.open(context, a.rulesUrl) }, contentPadding = PaddingValues(0.dp)) {
                        Text("${a.name} baggage rules", fontSize = 13.sp)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(Baggage.GENERAL, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Allowances are for economy and can vary by fare, route and cabin class.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The small "🎒 Cabin" / "🧳 Check-in" tag on a packing item. Tap to change it or see why. */
@Composable
fun BagChip(item: ChecklistItem) {
    val app = LocalApp.current
    var menu by remember { mutableStateOf(false) }
    val advice = remember(item.name) { Baggage.suggest(item.name) }
    val bag = Baggage.bagOf(item)
    val conflict = Baggage.conflict(item)
    val color = if (conflict != null) MaterialTheme.colorScheme.error else bag.tint()
    Box {
        Surface(onClick = { menu = true }, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f),
            modifier = Modifier.semantics { contentDescription = "Bag: ${bag.label}. Change" }) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (conflict != null) "⚠️" else bag.emoji, fontSize = 11.sp)
                Spacer(Modifier.width(3.dp))
                Text(bag.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
        }
        DropdownMenu(menu, { menu = false }, modifier = Modifier.widthIn(max = 300.dp)) {
            Text((if (conflict != null) "⚠️ " else "") + (conflict ?: advice.reason),
                fontSize = 12.sp, color = if (conflict != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider()
            fun set(v: String) { menu = false; app.appScope.launch { app.repo.saveChecklist(item.copy(bag = v)) } }
            DropdownMenuItem(text = { Text("Suggested: ${advice.bag.emoji} ${advice.bag.label}" + if (advice.must) " (required)" else "") },
                onClick = { set("") }, trailingIcon = { if (item.bag.isBlank()) Text("✓") })
            Bag.entries.forEach { b ->
                DropdownMenuItem(text = { Text("${b.emoji} ${b.label}") }, onClick = { set(b.name) },
                    trailingIcon = { if (item.bag == b.name) Text("✓") })
            }
        }
    }
}
