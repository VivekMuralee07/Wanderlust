package com.wanderlust.app.expenses

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.wanderlust.app.AppContainer
import com.wanderlust.app.LocalApp
import com.wanderlust.app.ai.AiException
import com.wanderlust.app.ai.ReceiptDraft
import com.wanderlust.app.ai.SourceFile
import com.wanderlust.app.data.Expense
import com.wanderlust.app.data.ExpenseCategory
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.ui.components.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Turns AI-read receipts into saved expenses: currency conversion, sensible dates, one receipt file per expense. */
object ExpenseSaver {

    data class Result(val saved: Int, val skipped: Int)

    /** Home-currency amount for [d], or null when no exchange rate is available (offline). */
    suspend fun convert(app: AppContainer, d: ReceiptDraft): Double? {
        val home = app.settings.state.value.homeCurrency
        return app.fx.convert(d.total, currencyOf(d, home), home)
    }

    fun currencyOf(d: ReceiptDraft, home: String) = d.currency.takeIf { it.length == 3 && it.all(Char::isLetter) } ?: home

    /**
     * @param copyAll attach copies and leave the originals alone (used from the editor, which still owns its file)
     */
    suspend fun save(app: AppContainer, tripId: Long, drafts: List<ReceiptDraft>, files: List<SourceFile>, copyAll: Boolean = false): Result {
        val home = app.settings.state.value.homeCurrency
        val trip = app.repo.trip(tripId)
        val fallbackDate = trip?.startDate?.let { s -> LocalDate.now().coerceIn(s, trip.endDate ?: s) } ?: LocalDate.now()
        val used = mutableSetOf<Int>()
        var saved = 0
        var skipped = 0
        drafts.forEach { d ->
            val amountHome = convert(app, d) ?: run { skipped++; return@forEach }
            val path = files.getOrNull(d.sourceFile)?.let { f ->
                if (used.add(d.sourceFile) && !copyAll) f.path
                else File(f.path).let { src -> File(src.parentFile, "${UUID.randomUUID()}.${src.extension}").also { src.copyTo(it) }.absolutePath }
            }
            app.repo.saveExpense(
                Expense(
                    tripId = tripId, title = d.merchant.ifBlank { ExpenseCategory.of(d.category).label },
                    amount = d.total, currency = currencyOf(d, home), amountHome = amountHome, homeCurrency = home,
                    category = d.category, date = d.date ?: fallbackDate, notes = d.notes, receiptPath = path,
                    splitWith = if (trip?.companionList.isNullOrEmpty()) "" else "*",
                )
            )
            saved++
        }
        // files that produced no saved expense are not kept
        if (!copyAll) files.forEachIndexed { i, f -> if (i !in used) File(f.path).delete() }
        return Result(saved, skipped)
    }
}

/**
 * "Import receipts & bills": upload PDFs and/or photos (receipts, invoices, hotel folios, card statements);
 * Claude reads them, splits them into expenses and fills in every field. The user ticks what to keep.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseImportScreen(nav: NavHostController, tripId: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsState()
    val home = settings.homeCurrency
    val files = remember { mutableStateListOf<SourceFile>() }
    var drafts by remember { mutableStateOf<List<ReceiptDraft>?>(null) }
    val converted = remember { mutableStateMapOf<Int, Double?>() }
    val keep = remember { mutableStateMapOf<Int, Boolean>() }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            uris.forEach { u -> app.files.import(u, "attachments")?.let { files += SourceFile(it.path, it.mimeType, it.name) } }
            drafts = null
        }
    }

    fun analyse() {
        if (!settings.aiEnabled) { error = "Add your Anthropic API key in Settings so AI can read your receipts."; return }
        busy = true; error = null; drafts = null
        scope.launch {
            try {
                val trip = app.repo.trip(tripId)
                val found = app.ai.extractExpenses(files.toList(), trip?.destination.orEmpty(), trip?.startDate, trip?.endDate)
                converted.clear(); keep.clear()
                found.forEachIndexed { i, d ->
                    val c = ExpenseSaver.convert(app, d)
                    converted[i] = c
                    keep[i] = c != null
                }
                drafts = found
                if (found.isEmpty()) error = "No expenses were found in those files."
                else if (converted.values.any { it == null }) error = "Some amounts couldn’t be converted to $home (no exchange rate offline). Connect to the internet and read them again."
            } catch (e: AiException) { error = e.message } finally { busy = false }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import receipts & bills") },
                navigationIcon = { IconButton(onClick = { files.forEach { File(it.path).delete() }; nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Upload receipts, invoices, hotel bills or card statements — PDFs or photos, several at once.", fontWeight = FontWeight.SemiBold)
                    Text("AI fills in the shop, amount, currency, date and category for each purchase, converts it to $home, and attaches the original file.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    files.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable { app.files.open(context, f.path, f.mimeType) }) {
                            Icon(if (f.mimeType.startsWith("image/")) Icons.Default.Image else Icons.Default.Description, null, tint = MaterialTheme.colorScheme.secondary)
                            Text("  ${f.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            IconButton(onClick = { files.remove(f); File(f.path).delete(); drafts = null }) { Icon(Icons.Default.Close, "Remove") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }) {
                            Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(6.dp)); Text(if (files.isEmpty()) "Choose PDFs / photos" else "Add more")
                        }
                        Button(onClick = ::analyse, enabled = files.isNotEmpty() && !busy) {
                            Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Read with AI")
                        }
                    }
                }
            }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("  Reading ${files.size} file${if (files.size == 1) "" else "s"}…")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }

            drafts?.takeIf { it.isNotEmpty() }?.let { list ->
                Text("Found ${list.size} expense${if (list.size == 1) "" else "s"} — untick anything you don’t want", style = MaterialTheme.typography.titleMedium)
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                        list.forEachIndexed { i, d ->
                            val c = converted[i]
                            val ccy = ExpenseSaver.currencyOf(d, home)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = c != null) { keep[i] = keep[i] != true }) {
                                Checkbox(checked = keep[i] == true, enabled = c != null, onCheckedChange = { keep[i] = it })
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text("${ExpenseCategory.of(d.category).emoji}  ${d.merchant.ifBlank { ExpenseCategory.of(d.category).label }}",
                                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(d.date?.format(dayFmt) ?: "no date", d.notes.takeIf { it.isNotBlank() }).joinToString(" · "),
                                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    files.getOrNull(d.sourceFile)?.let { Text("📎 ${it.name}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 8.dp)) {
                                    Text(ExchangeRates.format(d.total, ccy), fontWeight = FontWeight.Bold)
                                    if (ccy != home) Text(c?.let { "≈ " + ExchangeRates.format(it, home) } ?: "no rate", fontSize = 11.sp,
                                        color = if (c == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                val selected = list.filterIndexed { i, _ -> keep[i] == true }
                if (selected.isNotEmpty()) Text("Total: " + ExchangeRates.format(list.indices.filter { keep[it] == true }.sumOf { converted[it] ?: 0.0 }, home),
                    fontWeight = FontWeight.SemiBold)
                Button(enabled = selected.isNotEmpty() && !saving, modifier = Modifier.fillMaxWidth(), onClick = {
                    saving = true
                    app.appScope.launch {
                        ExpenseSaver.save(app, tripId, selected, files.toList())
                        withContext(Dispatchers.Main) { nav.popBackStack() }
                    }
                }) { Text(if (saving) "Saving…" else "Save ${selected.size} expense${if (selected.size == 1) "" else "s"}") }
                Text("You can edit any of them afterwards.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
