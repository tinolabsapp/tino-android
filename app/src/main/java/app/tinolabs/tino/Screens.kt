package app.tinolabs.tino

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tinolabs.tino.data.PdfExporter
import app.tinolabs.tino.data.RuleEngine
import app.tinolabs.tino.data.TransactionDao
import app.tinolabs.tino.data.TransactionEntity
import app.tinolabs.tino.data.UserRule
import app.tinolabs.tino.parser.Direction
import app.tinolabs.tino.parser.SmsParser
import app.tinolabs.tino.parser.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- About & privacy (donations via external browser) ----------

/** Featured charities, rotated via normal app updates (rule 5). */
private val CHARITIES = listOf(
    "UNICEF" to "https://help.unicef.org",
    "Médecins Sans Frontières" to "https://www.msf.org/donate",
)
private const val PRIVACY_POLICY_URL = "https://tinolabsapp.github.io/tino-docs/privacy"

@Composable
internal fun AboutScreen(
    unrecognized: List<TransactionEntity>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }
    fun open(url: String) = context.startActivity(
        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader(stringResource(R.string.about), onBack)
        Text(
            stringResource(R.string.about_version, version, version),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.disclosure_body), fontSize = 13.sp, lineHeight = 20.sp)
        TextButton(onClick = { open(PRIVACY_POLICY_URL) }) {
            Text(stringResource(R.string.privacy_policy))
        }
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.report_formats), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.report_hint), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    enabled = unrecognized.isNotEmpty(),
                    onClick = {
                        context.startActivity(
                            app.tinolabs.tino.data.ReportExporter.buildAndShare(context, unrecognized, version))
                    },
                ) { Text(stringResource(R.string.report_formats)) }
            }
        }
        Surface(shape = RoundedCornerShape(20.dp), color = MONEY_IN_COLOR.copy(alpha = 0.12f)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.donate_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.donate_hint), fontSize = 12.sp)
                CHARITIES.forEach { (name, url) ->
                    TextButton(onClick = { open(url) }) { Text(name) }
                }
            }
        }
    }
}

// ---------- sender onboarding (pick your banks) ----------

@Composable
internal fun SenderOnboardingScreen(dao: () -> TransactionDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var senders by remember { mutableStateOf<List<app.tinolabs.tino.data.SmsSync.SenderSample>?>(null) }
    val checked = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(Unit) {
        senders = withContext(Dispatchers.IO) {
            runCatching { app.tinolabs.tino.data.SmsSync.listInboxSenders(context) }
                .getOrDefault(emptyList())
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.onboarding_title), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Text(stringResource(R.string.onboarding_hint), fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(senders ?: emptyList(), key = { it.sender }) { s ->
                val isOn = checked[s.sender] == true
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isOn) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { checked[s.sender] = !isOn },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                        androidx.compose.material3.Checkbox(
                            checked = isOn, onCheckedChange = { checked[s.sender] = it })
                        Column(Modifier.weight(1f)) {
                            Text(s.sender, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                s.sample, fontSize = 12.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.onboarding_messages, s.count),
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Button(
            enabled = checked.any { it.value },
            onClick = {
                scope.launch(Dispatchers.IO + NonCancellable) {
                    val d = dao()
                    checked.filterValues { it }.keys.forEach { sender ->
                        // Existing installs: keep the legacy account labels so
                        // old rows and new rows stay in the same account.
                        val label = when {
                            sender.contains("NBD", true) -> "NBD loan"
                            sender.contains("SNB", true) && !sender.contains("NBD", true) -> "SNB-AlAhli"
                            else -> sender
                        }
                        d.insertSender(app.tinolabs.tino.data.BankSender(sender, label))
                    }
                    app.tinolabs.tino.data.SmsSync.sync(context, fullRescan = true)
                }
            },
        ) { Text(stringResource(R.string.onboarding_save)) }
    }
}

// ---------- manual entry (graceful degradation) ----------

@Composable
internal fun ManualEntryDialog(account: String, dao: () -> TransactionDao, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var isExpense by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_title), fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isExpense, onClick = { isExpense = true },
                        label = { Text(stringResource(R.string.manual_expense)) })
                    FilterChip(selected = !isExpense, onClick = { isExpense = false },
                        label = { Text(stringResource(R.string.manual_income)) })
                }
                androidx.compose.material3.OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.manual_amount)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    singleLine = true,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.manual_name)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            val cents = amount.replace(",", ".").toDoubleOrNull()?.let { (it * 100).toLong() }
            Button(
                enabled = cents != null && cents > 0,
                onClick = {
                    onDismiss()
                    scope.launch(Dispatchers.IO + NonCancellable) {
                        val d = dao()
                        val now = System.currentTimeMillis()
                        val dt = java.time.Instant.ofEpochMilli(now)
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                        d.insertAll(listOf(
                            TransactionEntity(
                                smsId = minOf(d.minSmsId() ?: 0L, 0L) - 1L, // negative: never collides with inbox ids
                                account = account, sender = "manual", body = "Manual: $name",
                                smsDateMillis = now,
                                type = if (isExpense) "USER_EXPENSE" else "USER_INCOME",
                                direction = if (isExpense) "MONEY_OUT" else "MONEY_IN",
                                amountCents = cents, currency = "SAR", feeCents = null,
                                costSarCents = null, accountOrCard = null,
                                counterparty = name.ifBlank { null },
                                txDateMillis = now,
                                yearMonth = String.format(java.util.Locale.ROOT, "%04d-%02d", dt.year, dt.monthValue),
                                balanceAfterCents = null,
                            )
                        ))
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.teach_cancel)) } },
    )
}

// The four teach choices shared by TeachDialog and BulkClassify.
private val TEACH_OPTIONS = listOf(
    Triple(R.string.teach_expense, "USER_EXPENSE", "MONEY_OUT"),
    Triple(R.string.teach_income, "USER_INCOME", "MONEY_IN"),
    Triple(R.string.teach_internal, "USER_INTERNAL", "INTERNAL"),
    Triple(R.string.teach_ignore, "IGNORED", "UNKNOWN"),
)

@Composable
private fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.back))
        }
        Text(
            title, fontSize = 18.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

// ---------- Unknown messages (design 3a) + PDF export ----------

@Composable
internal fun UnknownScreen(
    messages: List<TransactionEntity>,
    rules: List<UserRule>,
    dao: () -> TransactionDao,
    onBack: () -> Unit,
    onBulk: () -> Unit,
    onFullRescan: () -> Unit,
    onStatus: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var teaching by remember { mutableStateOf<TransactionEntity?>(null) }
    var exportNote by remember { mutableStateOf("") }

    teaching?.let { msg ->
        TeachDialog(
            message = msg,
            onDismiss = { teaching = null },
            onSave = { type, direction ->
                teaching = null
                scope.launch {
                    val applied = withContext(Dispatchers.IO + NonCancellable) {
                        val d = dao()
                        d.insertRule(UserRule(firstLine = RuleEngine.firstLineOf(msg.body), type = type, direction = direction))
                        RuleEngine.reclassifyUnrecognized(d)
                    }
                    onStatus(context.getString(R.string.teach_applied, applied))
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(stringResource(R.string.unknown_title), onBack) {
            TextButton(onClick = onFullRescan) { Text(stringResource(R.string.full_rescan)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBulk, enabled = messages.isNotEmpty()) {
                Text(stringResource(R.string.bulk_classify))
            }
            TextButton(
                enabled = messages.isNotEmpty(),
                onClick = {
                    scope.launch {
                        exportNote = withContext(Dispatchers.IO + NonCancellable) {
                            runCatching { PdfExporter.exportUnknown(context, messages) }
                                .fold({ context.getString(R.string.exported_to, it) }, { "PDF error: ${it.message}" })
                        }
                    }
                },
            ) { Text(stringResource(R.string.export_pdf)) }
        }
        Text(stringResource(R.string.unknown_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (exportNote.isNotEmpty()) {
            Text(exportNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages, key = { it.smsId }) { m ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.clickable { teaching = m },
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rowDate(m.txDateMillis), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(m.body, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            if (messages.isEmpty()) item { Text(stringResource(R.string.none_unknown)) }
            if (rules.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text(stringResource(R.string.my_rules), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        rules.forEach { r ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${r.firstLine}  →  ${r.type}",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = {
                                    scope.launch(Dispatchers.IO + NonCancellable) { dao().deleteRule(r.id) }
                                }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeachDialog(
    message: TransactionEntity,
    onDismiss: () -> Unit,
    onSave: (type: String, direction: String) -> Unit,
) {
    val preview = remember(message.smsId) {
        SmsParser.parseWithHint(message.body, TxType.UNRECOGNIZED, Direction.UNKNOWN)
    }
    var chosen by remember(message.smsId) { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.teach_title), fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(
                        message.body, fontSize = 12.sp, lineHeight = 17.sp,
                        maxLines = 5, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                preview.amountCents?.let {
                    Text(
                        stringResource(R.string.teach_detected, formatMoney(it, preview.currency)),
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MONEY_IN_COLOR,
                    )
                }
                TEACH_OPTIONS.forEachIndexed { i, (res, _, _) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (chosen == i) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { chosen = i },
                    ) {
                        RadioButton(selected = chosen == i, onClick = { chosen = i })
                        Text(stringResource(res), fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(TEACH_OPTIONS[chosen].second, TEACH_OPTIONS[chosen].third) }) {
                Text(stringResource(R.string.teach_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.teach_cancel)) }
        },
    )
}

// ---------- Bulk classify (design 3c) ----------

@Composable
internal fun BulkClassifyScreen(
    messages: List<TransactionEntity>,
    dao: () -> TransactionDao,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var index by rememberSaveable { mutableIntStateOf(0) }
    var autoClassified by rememberSaveable { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Int?>(null) }

    val current = messages.getOrNull(index.coerceAtMost((messages.size - 1).coerceAtLeast(0)))

    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader(stringResource(R.string.bulk_classify), onBack)

        // progress block
        Row {
            Text(
                stringResource(R.string.bulk_progress, messages.size),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (autoClassified > 0) Text(
                stringResource(R.string.bulk_reclassified, autoClassified),
                fontSize = 12.sp, color = MONEY_IN_COLOR,
            )
        }

        if (current == null) {
            Text(stringResource(R.string.all_done), fontSize = 14.sp)
            return@Column
        }

        val preview = remember(current.smsId) {
            SmsParser.parseWithHint(current.body, TxType.UNRECOGNIZED, Direction.UNKNOWN)
        }
        val matching = remember(messages, current.smsId) {
            messages.count { RuleEngine.firstLineOf(it.body) == RuleEngine.firstLineOf(current.body) }
        }

        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(
                        R.string.bulk_message_meta,
                        rowDate(current.txDateMillis), current.sender,
                    ),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.background) {
                    Text(current.body, fontSize = 13.5.sp, lineHeight = 21.sp, modifier = Modifier.padding(14.dp))
                }
                Row {
                    preview.amountCents?.let {
                        Text(
                            stringResource(R.string.teach_detected, formatMoney(it, preview.currency)),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MONEY_IN_COLOR,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (matching > 1) Text(
                        stringResource(R.string.matches_similar, matching),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // quick chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TEACH_OPTIONS.forEachIndexed { i, (res, _, _) ->
                        FilterChip(
                            selected = chosen == i, onClick = { chosen = i },
                            label = { Text(stringResource(res).substringBefore(" ("), fontSize = 12.sp, maxLines = 1) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
                Text(
                    stringResource(R.string.choice_becomes_rule),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { index++; chosen = null }) { Text(stringResource(R.string.skip)) }
                    Button(
                        enabled = chosen != null,
                        onClick = {
                            val (_, type, dir) = TEACH_OPTIONS[chosen!!]
                            val firstLine = RuleEngine.firstLineOf(current.body)
                            chosen = null
                            scope.launch {
                                val applied = withContext(Dispatchers.IO + NonCancellable) {
                                    val d = dao()
                                    d.insertRule(UserRule(firstLine = firstLine, type = type, direction = dir))
                                    RuleEngine.reclassifyUnrecognized(d)
                                }
                                autoClassified += applied
                                // the flow shrinks by itself; keep index in range
                                if (index >= messages.size - applied) index = 0
                            }
                        },
                    ) { Text(stringResource(R.string.save_next)) }
                }
            }
        }

        // up next
        val upNext = messages.drop(index + 1).take(3)
        if (upNext.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.up_next), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    upNext.forEach {
                        Text(
                            RuleEngine.firstLineOf(it.body), fontSize = 12.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ---------- Insights (design 2b, categories = message types + rules) ----------

private val CATEGORY_COLORS = listOf(
    Color(0xFFF2A9A0), Color(0xFF8FD694), Color(0xFFD0BCFF), Color(0xFFCFC4DD), Color(0xFF9A94A5),
)

@Composable
internal fun InsightsScreen(
    account: String,
    yearMonth: String,
    transactions: List<TransactionEntity>,
    onBack: () -> Unit,
) {
    val outRows = remember(transactions) { transactions.filter { it.direction == "MONEY_OUT" } }

    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenHeader(stringResource(R.string.insights_title, monthTitle(yearMonth)), onBack) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(account, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }

        // Where the money went — grouped by message type (deterministic).
        val byType = outRows.groupBy { it.type }
            .map { (type, rows) -> type to rows.sumOf { costSar(it) } }
            .sortedByDescending { it.second }
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.where_money_went), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                val maxCat = byType.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
                byType.forEachIndexed { i, (type, sum) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row {
                            Text(stringResource(friendlyTypeRes(type)), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(formatMoney(sum), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            Modifier.fillMaxWidth().height(10.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(5.dp)),
                        ) {
                            Box(
                                Modifier.fillMaxWidth((sum.toFloat() / maxCat).coerceIn(0.03f, 1f))
                                    .height(10.dp)
                                    .background(CATEGORY_COLORS[i % CATEGORY_COLORS.size], RoundedCornerShape(5.dp)),
                            )
                        }
                    }
                }
                if (byType.isEmpty()) Text(stringResource(R.string.no_transactions, monthTitle(yearMonth)), fontSize = 12.sp)
                Text(
                    stringResource(R.string.insights_footer),
                    fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Top merchants
        val merchants = remember(outRows) {
            outRows.filter { it.counterparty != null }
                .groupBy { it.counterparty!! }
                .map { (name, rows) -> Triple(name, rows.size, rows.sumOf { costSar(it) }) }
                .sortedByDescending { it.third }.take(5)
        }
        if (merchants.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.top_merchants), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    merchants.forEachIndexed { i, (name, visits, sum) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.visits, name, visits),
                                fontSize = 14.sp, modifier = Modifier.weight(1f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(formatMoney(sum), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (i < merchants.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                }
            }
        }

        // Highlight card: card share + biggest single day
        val totalOut = outRows.sumOf { costSar(it) }
        if (totalOut > 0) {
            val byCard = outRows.filter { it.accountOrCard != null }
                .groupBy { it.accountOrCard!! }
                .map { (card, rows) -> card to rows.sumOf { costSar(it) } }
                .maxByOrNull { it.second }
            val byDay = outRows.groupBy {
                Instant.ofEpochMilli(it.txDateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            }.map { (day, rows) -> day to rows.sumOf { costSar(it) } }.maxByOrNull { it.second }
            if (byCard != null && byDay != null) {
                Surface(shape = RoundedCornerShape(28.dp), color = MONEY_IN_COLOR.copy(alpha = 0.12f)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${(byCard.second * 100 / totalOut)}%",
                            fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = MONEY_IN_COLOR,
                        )
                        Text(
                            stringResource(
                                R.string.highlight_share,
                                (byCard.second * 100 / totalOut).toInt(),
                                monthTitle(yearMonth),
                                byCard.first,
                                byDay.first.format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)),
                                formatMoney(byDay.second),
                            ),
                            fontSize = 12.5.sp,
                        )
                    }
                }
            }
        }
    }
}
