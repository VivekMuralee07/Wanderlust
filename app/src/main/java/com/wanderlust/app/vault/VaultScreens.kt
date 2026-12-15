package com.wanderlust.app.vault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.DocumentType
import com.wanderlust.app.data.TravelDocument
import com.wanderlust.app.ui.Routes
import com.wanderlust.app.ui.components.DateField
import com.wanderlust.app.ui.components.EmptyState
import com.wanderlust.app.ui.components.GlassCard
import com.wanderlust.app.ui.components.SmallLabel
import com.wanderlust.app.ui.editors.ChipPicker
import com.wanderlust.app.ui.editors.EditorScaffold
import com.wanderlust.app.ui.editors.Field
import com.wanderlust.app.ui.theme.Coral
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.Gold
import com.wanderlust.app.ui.theme.Teal
import com.wanderlust.app.ui.theme.Violet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun DocumentAlerts.Level.color() = when (this) {
    DocumentAlerts.Level.OK -> Teal
    DocumentAlerts.Level.WARN -> Gold
    DocumentAlerts.Level.BAD -> Coral
}

/** Masks all but the last 3 characters of a document number. */
fun maskNumber(n: String) = if (n.length <= 3) n else "•".repeat((n.length - 3).coerceAtMost(8)) + n.takeLast(3)

/** The document vault: passports, visas, insurance… with expiry warnings for upcoming trips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(nav: NavHostController) {
    val app = LocalApp.current
    val docs by app.repo.documents.collectAsState(initial = emptyList())
    val trips by app.repo.trips.collectAsState(initial = emptyList())
    val issues = remember(docs, trips) { DocumentAlerts.tripIssues(docs, trips) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Document vault") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { nav.navigate(Routes.document()) }) { Icon(Icons.Default.Add, "Add document") } },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).wrapContentWidth().widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(bottom = 4.dp)) {
                    Icon(Icons.Default.Lock, null, Modifier.padding(top = 2.dp).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("Stored only on this phone. Turn on App lock in Settings to protect it.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f))
                }
            }
            if (docs.isNotEmpty()) item { TripCheckCard(issues) }
            if (docs.isEmpty()) item {
                EmptyState("🛂", "Keep your documents handy", "Add your passport, visas and travel insurance. You’ll be warned before they expire, and if one won’t cover an upcoming trip.")
            }
            items(docs, key = { it.id }) { d -> DocumentCard(d) { nav.navigate(Routes.document(d.id)) } }
        }
    }
}

@Composable
fun TripCheckCard(issues: List<DocumentAlerts.Issue>, modifier: Modifier = Modifier, title: String = "Upcoming trips check") {
    val worst = issues.maxByOrNull { it.level.ordinal }?.level ?: DocumentAlerts.Level.OK
    GlassCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(worst.color()))
                Text("  $title", fontWeight = FontWeight.SemiBold)
            }
            if (issues.isEmpty()) Text("All your documents are valid for your upcoming trips ✅", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DocumentAlerts.grouped(issues).forEach { (level, message) ->
                Text((if (level == DocumentAlerts.Level.BAD) "⛔ " else "⚠️ ") + message, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DocumentCard(d: TravelDocument, onClick: () -> Unit) {
    val type = DocumentType.of(d.type)
    val (level, text) = DocumentAlerts.status(d)
    var reveal by remember { mutableStateOf(false) }
    val app = LocalApp.current
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Violet, Teal))), contentAlignment = Alignment.Center) {
                Text(type.emoji, fontSize = 24.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(DocumentAlerts.label(d), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(d.holder, d.country).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (d.number.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (reveal) d.number else maskNumber(d.number), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    IconButton(onClick = { reveal = !reveal }, modifier = Modifier.size(28.dp)) {
                        Icon(if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (reveal) "Hide number" else "Show number", Modifier.size(16.dp))
                    }
                }
                Text(text, fontSize = 12.sp, color = level.color(), fontWeight = FontWeight.SemiBold)
            }
            if (d.filePath != null) IconButton(onClick = { app.files.open(context, d.filePath, d.mimeType ?: "*/*") }) { Icon(Icons.Default.AttachFile, "Open scan") }
        }
    }
}

@Composable
fun DocumentEditor(nav: NavHostController, id: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(TravelDocument(holder = app.settings.state.value.travelerName)) }
    var loaded by remember { mutableStateOf(id == 0L) }
    LaunchedEffect(id) { if (id != 0L) { app.repo.document(id)?.let { d = it }; loaded = true } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val stored = app.files.import(uri, "documents") ?: return@launch
            d.filePath?.let { if (id == 0L) File(it).delete() }
            d = d.copy(filePath = stored.path, mimeType = stored.mimeType)
        }
    }
    if (!loaded) return
    EditorScaffold(
        title = if (id == 0L) "Add document" else "Edit document",
        onBack = { nav.popBackStack() },
        onSave = { app.appScope.launch { app.repo.saveDocument(d); withContext(Dispatchers.Main) { nav.popBackStack() } } },
        onDelete = if (id != 0L) ({ app.appScope.launch { app.repo.deleteDocument(d); withContext(Dispatchers.Main) { nav.popBackStack() } } }) else null,
    ) {
        SmallLabel("Type")
        ChipPicker(DocumentType.entries, DocumentType.of(d.type), { "${it.emoji} ${it.label}" }) { d = d.copy(type = it.name) }
        Field("Name (optional)", d.title, { d = d.copy(title = it) })
        Field("Holder", d.holder, { d = d.copy(holder = it) }, caps = KeyboardCapitalization.Words)
        Field("Number", d.number, { d = d.copy(number = it) }, caps = KeyboardCapitalization.Characters)
        Field(if (DocumentType.of(d.type) == DocumentType.VISA) "Country it’s for" else "Issuing country", d.country, { d = d.copy(country = it) }, caps = KeyboardCapitalization.Words)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField("Issued", d.issued, { d = d.copy(issued = it) }, Modifier.weight(1f))
            DateField("Expires", d.expires, { d = d.copy(expires = it) }, Modifier.weight(1f))
        }
        Field("Notes", d.notes, { d = d.copy(notes = it) }, singleLine = false, minLines = 2)
        OutlinedButton(onClick = { pick.launch(arrayOf("application/pdf", "image/*")) }) {
            Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(8.dp)); Text(if (d.filePath == null) "Attach a scan or photo" else "Replace the scan")
        }
        d.filePath?.let { path -> TextButton(onClick = { app.files.open(context, path, d.mimeType ?: "*/*") }) { Text("Open attached scan") } }
        Text("Expiry reminders are sent ${if (DocumentType.of(d.type) == DocumentType.PASSPORT) "6, 3 and 1 month" else "2 months and 2 weeks"} before, and when a document won’t cover an upcoming trip.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
