package app.tinolabs.tino

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.core.content.ContextCompat
import app.tinolabs.tino.data.AppDatabase
import app.tinolabs.tino.data.MonthTotal
import app.tinolabs.tino.data.SmsSync
import app.tinolabs.tino.data.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TinoApp() }
    }
}

// ---------- shared design tokens & helpers (per design handoff) ----------

internal val MONEY_IN_COLOR = Color(0xFF8FD694)
internal val MONEY_OUT_COLOR = Color(0xFFF2A9A0)
internal val MONEY_IN_MUTED = Color(0xFF5B8C5E)
internal val MONEY_OUT_MUTED = Color(0xFFA05A52)

internal fun formatMoney(cents: Long, currency: String = "SAR"): String {
    val sign = if (cents < 0) "-" else ""
    val a = abs(cents)
    return String.format(Locale.US, "%s%,d.%02d %s", sign, a / 100, a % 100, currency)
}

/** Amount without the currency suffix — for the hero number. */
internal fun formatAmount(cents: Long): String {
    val sign = if (cents < 0) "-" else "+"
    val a = abs(cents)
    return String.format(Locale.US, "%s%,d.%02d", sign, a / 100, a % 100)
}

private val DAY_HEADER = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH)
private val TIME_ONLY = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
internal val ROW_DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.ENGLISH)
private val MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val MONTH_ABBREV = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

internal fun monthTitle(yearMonth: String): String =
    runCatching { YearMonth.parse(yearMonth).format(MONTH_TITLE) }.getOrDefault(yearMonth)

private fun monthAbbrev(yearMonth: String): String =
    runCatching { YearMonth.parse(yearMonth).format(MONTH_ABBREV) }.getOrDefault(yearMonth)

internal fun localDateTime(millis: Long) =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()

internal fun rowDate(millis: Long): String = localDateTime(millis).format(ROW_DATE)
private fun dayHeader(millis: Long): String = localDateTime(millis).format(DAY_HEADER).uppercase(Locale.ENGLISH)
private fun timeOnly(millis: Long): String = localDateTime(millis).format(TIME_ONLY)

/** SAR cost of a row for aggregations (foreign rows via their resolved cost). */
internal fun costSar(t: TransactionEntity): Long =
    if (t.currency == "SAR") (t.amountCents ?: 0L) + (if (t.direction == "MONEY_OUT") t.feeCents ?: 0L else 0L)
    else t.costSarCents ?: 0L

internal fun friendlyTypeRes(type: String): Int = when (type) {
    "CREDIT_CARD_PURCHASE" -> R.string.type_card_purchase
    "DEBIT_CARD_PURCHASE" -> R.string.type_debit_purchase
    "ATM_WITHDRAWAL" -> R.string.type_atm
    "PAYROLL" -> R.string.type_payroll
    "TRANSFER_IN" -> R.string.type_transfer_in
    "TRANSFER_OUT" -> R.string.type_transfer_out
    "CREDIT_CARD_PAYMENT" -> R.string.type_card_payment
    "CARD_TO_ACCOUNT_DEPOSIT" -> R.string.type_card_deposit
    "DEPOSIT" -> R.string.type_deposit
    "BILL_PAYMENT" -> R.string.type_bill
    "LOAN_PAYMENT" -> R.string.type_loan
    "INSTALLMENT_PLAN" -> R.string.type_installments
    "CASH_ADVANCE" -> R.string.type_cash_advance
    "REFUND" -> R.string.type_refund
    "SELF_TRANSFER" -> R.string.type_self_transfer
    "USER_EXPENSE" -> R.string.type_user_expense
    "USER_INCOME" -> R.string.type_user_income
    "USER_INTERNAL" -> R.string.type_user_internal
    else -> R.string.type_other
}

// ---------- app root ----------

@Composable
fun TinoApp() {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    val tutorial = remember { TutorialState() }
    MaterialTheme(colorScheme = scheme) {
        // safeDrawingPadding: targetSdk 35 draws edge-to-edge by default, so
        // without this the content slides under the status bar / camera cutout.
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                CompositionLocalProvider(LocalTutorial provides tutorial) {
                    PermissionGate()
                }
                TutorialOverlay(tutorial, onDone = {
                    context.getSharedPreferences("tino_prefs", 0)
                        .edit().putBoolean("tutorial_done", true).apply()
                })
            }
        }
    }
}

private val SMS_PERMS = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

/**
 * Play-compliant flow: prominent disclosure FIRST, then the system permission
 * dialog, then bank-sender onboarding. A denial degrades gracefully to
 * manual-entry mode instead of blocking the app.
 */
@Composable
private fun PermissionGate() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            SMS_PERMS.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    var disclosureAccepted by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants -> granted = grants.values.all { it } }

    when {
        granted -> BankGate()
        !disclosureAccepted -> DisclosureScreen {
            disclosureAccepted = true
            launcher.launch(SMS_PERMS)
        }
        else -> Dashboard(smsGranted = false) // manual mode, quiet banner
    }
}

@Composable
private fun DisclosureScreen(onContinue: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.disclosure_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.disclosure_body), fontSize = 14.sp, lineHeight = 21.sp)
        Button(onClick = onContinue) { Text(stringResource(R.string.disclosure_continue)) }
    }
}

/** After permission: pick bank senders once, then the dashboard. */
@Composable
private fun BankGate() {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).dao() }
    val senders by remember(dao) { dao.senders() }.collectAsState(initial = null)
    when {
        senders == null -> Unit // loading
        senders!!.isEmpty() -> SenderOnboardingScreen(dao = { dao })
        else -> Dashboard(smsGranted = true)
    }
}

// ---------- dashboard ----------

@Composable
private fun Dashboard(smsGranted: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.get(context).dao() }

    val accounts by remember(dao) { dao.accounts() }.collectAsState(initial = emptyList())
    var selectedAccount by rememberSaveable { mutableStateOf<String?>(null) }
    val account = selectedAccount ?: accounts.firstOrNull() ?: "Personal"
    var manualEntry by remember { mutableStateOf(false) }

    val months by remember(account) { dao.monthTotals(account) }.collectAsState(initial = emptyList())
    val unrecognized by remember(account) { dao.unrecognized(account) }.collectAsState(initial = emptyList())
    val withBalance by remember(account) { dao.recentWithBalance(account) }.collectAsState(initial = emptyList())
    val userRules by remember(dao) { dao.userRules() }.collectAsState(initial = emptyList())

    var selectedMonth by rememberSaveable { mutableStateOf<String?>(null) }
    val currentYm = remember {
        val today = LocalDate.now()
        String.format(Locale.ROOT, "%04d-%02d", today.year, today.monthValue)
    }
    val yearMonth = selectedMonth ?: months.firstOrNull()?.yearMonth ?: currentYm

    val transactions by remember(account, yearMonth) { dao.transactionsIn(account, yearMonth) }
        .collectAsState(initial = null)

    var syncStatus by remember { mutableStateOf("") }
    var screen by rememberSaveable { mutableStateOf("dash") }
    val tutorial = LocalTutorial.current

    // First run: start the spotlight tutorial automatically (senior-friendly).
    LaunchedEffect(Unit) {
        val done = context.getSharedPreferences("tino_prefs", 0)
            .getBoolean("tutorial_done", false)
        if (!done && tutorial != null && tutorial.step < 0) tutorial.step = 0
    }

    // System back walks BACK inside the app instead of closing it:
    // bulk -> unknown -> dash; insights/about -> dash. On dash, back exits.
    BackHandler(enabled = screen != "dash") {
        screen = if (screen == "bulk") "unknown" else "dash"
    }

    fun syncNow(fullRescan: Boolean = false) {
        scope.launch {
            syncStatus = withContext(Dispatchers.IO) { SmsSync.sync(context, fullRescan) }
        }
    }
    LaunchedEffect(Unit) { syncNow() }

    val latestBalances = remember(withBalance) { withBalance.distinctBy { it.accountOrCard }.take(3) }
    val txList = transactions

    if (manualEntry) {
        ManualEntryDialog(
            account = account,
            dao = { dao },
            onDismiss = { manualEntry = false },
        )
    }

    when (screen) {
        "unknown" -> {
            UnknownScreen(
                messages = unrecognized,
                rules = userRules,
                dao = { dao },
                onBack = { screen = "dash" },
                onBulk = { screen = "bulk" },
                onFullRescan = { syncNow(fullRescan = true) },
                onStatus = { syncStatus = it },
            )
            return
        }
        "bulk" -> {
            BulkClassifyScreen(
                messages = unrecognized,
                dao = { dao },
                onBack = { screen = "unknown" },
            )
            return
        }
        "about" -> {
            AboutScreen(unrecognized = unrecognized, onBack = { screen = "dash" })
            return
        }
        "insights" -> {
            InsightsScreen(
                account = account,
                yearMonth = yearMonth,
                transactions = txList ?: emptyList(),
                onBack = { screen = "dash" },
            )
            return
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 600.dp
        if (twoPane) {
            Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    Modifier.weight(0.45f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeaderRow(unrecognized.size, onUnknown = { screen = "unknown" }, onSync = { syncNow() }, onAdd = { manualEntry = true }, onInsights = { screen = "insights" }, onTutorial = { tutorial?.step = 0 }, onAbout = { screen = "about" })
                    if (!smsGranted) ManualBanner()
                    ChipsRow(account, accounts,
                        onAccount = { selectedAccount = it; selectedMonth = null })
                    SummaryCard(
                        months.firstOrNull { it.yearMonth == yearMonth }, yearMonth, months,
                        latestBalances, heroSize = 34, syncStatus,
                        onSelect = { selectedMonth = it },
                    )
                    MonthStrip(months, yearMonth, onSelect = { selectedMonth = it })
                }
                Surface(
                    Modifier.weight(0.55f),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    GroupedTransactionList(txList, yearMonth, Modifier.padding(horizontal = 18.dp, vertical = 20.dp))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HeaderRow(unrecognized.size, onUnknown = { screen = "unknown" }, onSync = { syncNow() }, onAdd = { manualEntry = true }, onInsights = { screen = "insights" }, onTutorial = { tutorial?.step = 0 }, onAbout = { screen = "about" })
                    if (!smsGranted) ManualBanner()
                ChipsRow(account, accounts,
                    onAccount = { selectedAccount = it; selectedMonth = null })
                GroupedTransactionList(
                    txList, yearMonth, Modifier.weight(1f),
                    headerContent = {
                        SummaryCard(
                            months.firstOrNull { it.yearMonth == yearMonth }, yearMonth, months,
                            latestBalances, heroSize = 42, syncStatus,
                            onSelect = { selectedMonth = it },
                        )
                        Spacer(Modifier.height(16.dp))
                        MonthStrip(months, yearMonth, onSelect = { selectedMonth = it })
                        Spacer(Modifier.height(4.dp))
                    },
                )
            }
        }
    }
}

@Composable
private fun ManualBanner() {
    val context = LocalContext.current
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.manual_banner),
                fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                )
            }) { Text(stringResource(R.string.grant_permission), fontSize = 12.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun HeaderRow(
    unknownCount: Int,
    onUnknown: () -> Unit,
    onSync: () -> Unit,
    onAdd: () -> Unit,
    onInsights: () -> Unit,
    onTutorial: () -> Unit,
    onAbout: () -> Unit,
) {
    val tut = LocalTutorial.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.app_name),
            fontSize = 20.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // Compact unknown-count badge (tap = Unknown screen).
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            onClick = onUnknown,
            modifier = Modifier.size(40.dp).tutorialTarget(tut, "unknown"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    if (unknownCount > 99) "99+" else "$unknownCount",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1, softWrap = false,
                )
            }
        }
        Surface(
            shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.tutorialTarget(tut, "insights"),
        ) {
            IconButton(onClick = onInsights, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Insights, contentDescription = stringResource(R.string.insights))
            }
        }
        Box {
            var menuOpen by remember { mutableStateOf(false) }
            Surface(
                shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.tutorialTarget(tut, "menu"),
            ) {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.menu))
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.manual_add)) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    onClick = { menuOpen = false; onAdd() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_tutorial)) },
                    onClick = { menuOpen = false; onTutorial() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.about)) },
                    onClick = { menuOpen = false; onAbout() },
                )
            }
        }
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            IconButton(onClick = onSync, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.sync))
            }
        }
    }
}

@Composable
private fun ChipsRow(
    account: String,
    accounts: List<String>,
    onAccount: (String) -> Unit,
) {
    if (accounts.size <= 1) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { a ->
            FilterChip(
                selected = a == account, onClick = { onAccount(a) },
                label = { Text(a, maxLines = 1) }, shape = RoundedCornerShape(50),
            )
        }
    }
}

@Composable
private fun SummaryCard(
    month: MonthTotal?,
    yearMonth: String,
    months: List<MonthTotal>,
    latestBalances: List<TransactionEntity>,
    heroSize: Int,
    syncStatus: String,
    onSelect: (String) -> Unit,
) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // month selector with chevrons
            val index = months.indexOfFirst { it.yearMonth == yearMonth }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = index >= 0 && index < months.lastIndex,
                    onClick = {
                        val i = months.indexOfFirst { it.yearMonth == yearMonth }
                        if (i >= 0 && i < months.lastIndex) onSelect(months[i + 1].yearMonth)
                    },
                ) { Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "<") }
                Text(
                    monthTitle(yearMonth),
                    fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = index > 0,
                    onClick = {
                        val i = months.indexOfFirst { it.yearMonth == yearMonth }
                        if (i > 0) onSelect(months[i - 1].yearMonth)
                    },
                ) { Icon(Icons.Filled.KeyboardArrowRight, contentDescription = ">") }
            }
            // hero net
            val inCents = month?.inCents ?: 0L
            val outCents = month?.outCents ?: 0L
            val net = inCents - outCents
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    formatAmount(net),
                    fontSize = heroSize.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-1).sp,
                    color = if (net >= 0) MONEY_IN_COLOR else MONEY_OUT_COLOR,
                    modifier = Modifier.tutorialTarget(LocalTutorial.current, "hero"),
                )
                Text(
                    stringResource(R.string.net_caption),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // in / out tiles
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.tutorialTarget(LocalTutorial.current, "tiles"),
            ) {
                MoneyTile(stringResource(R.string.money_in), inCents, MONEY_IN_COLOR, Modifier.weight(1f))
                MoneyTile(stringResource(R.string.money_out), -outCents, MONEY_OUT_COLOR, Modifier.weight(1f))
            }
            if ((month?.unresolvedForeign ?: 0) > 0) {
                Text(
                    stringResource(R.string.foreign_unconverted, month!!.unresolvedForeign),
                    fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary,
                )
            }
            if (latestBalances.isNotEmpty()) {
                val loanLabel = stringResource(R.string.outstanding_loan)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        latestBalances.joinToString("   ") { t ->
                            val label = if (t.type == "LOAN_PAYMENT") loanLabel
                            else "•${t.accountOrCard ?: "?"}"
                            "$label ${formatAmount(t.balanceAfterCents ?: 0L).removePrefix("+")}"
                        },
                        fontSize = 12.sp, modifier = Modifier.weight(1f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.remaining_limits),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (syncStatus.isNotEmpty()) {
                Text(syncStatus, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MoneyTile(label: String, cents: Long, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label.uppercase(Locale.ENGLISH), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(formatAmount(cents), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

/** Horizontal strip of compact month tiles with two mini vertical bars each. */
@Composable
private fun MonthStrip(months: List<MonthTotal>, selected: String, onSelect: (String) -> Unit) {
    if (months.isEmpty()) return
    // Only the last 12 months: older history stays reachable via the < chevron.
    val shown = months.take(12)
    val maxValue = shown.maxOf { maxOf(it.inCents, it.outCents) }.coerceAtLeast(1)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.tutorialTarget(LocalTutorial.current, "months"),
    ) {
        items(shown.reversed(), key = { it.yearMonth }) { m ->
            val isSel = m.yearMonth == selected
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSel) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                onClick = { onSelect(m.yearMonth) },
            ) {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        monthAbbrev(m.yearMonth), fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    )
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        MiniBar(m.inCents, maxValue, if (isSel) MONEY_IN_COLOR else MONEY_IN_MUTED)
                        MiniBar(m.outCents, maxValue, if (isSel) MONEY_OUT_COLOR else MONEY_OUT_MUTED)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBar(value: Long, maxValue: Long, color: Color) {
    val h = (22f * value / maxValue).coerceIn(if (value > 0) 3f else 0f, 22f)
    Box(Modifier.height(22.dp).width(6.dp), contentAlignment = Alignment.BottomCenter) {
        if (value > 0) Box(Modifier.height(h.dp).width(6.dp).background(color, RoundedCornerShape(3.dp)))
    }
}

/** Day-grouped, icon-less transaction list (design 2a §5). */
@Composable
internal fun GroupedTransactionList(
    transactions: List<TransactionEntity>?,
    yearMonth: String,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val groups = remember(transactions) {
        transactions.orEmpty().groupBy { dayHeader(it.txDateMillis) }
    }
    LazyColumn(modifier.tutorialTarget(LocalTutorial.current, "list")) {
        headerContent?.let { item(key = "header") { it() } }
        groups.forEach { (day, rows) ->
            item(key = "day-$day") {
                Text(
                    day, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
            }
            items(rows, key = { it.smsId }) { t ->
                TransactionRow(t)
                if (t !== rows.last()) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
            }
        }
        if (transactions != null && transactions.isEmpty()) {
            item { Text(stringResource(R.string.no_transactions, monthTitle(yearMonth))) }
        }
    }
}

@Composable
private fun TransactionRow(t: TransactionEntity) {
    val (sign, color) = when (t.direction) {
        "MONEY_IN" -> "+" to MONEY_IN_COLOR
        "MONEY_OUT" -> "-" to MONEY_OUT_COLOR
        else -> "↔ " to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val foreign = t.currency != "SAR"
    val total = (t.amountCents ?: 0L) +
        (if (t.direction == "MONEY_OUT" && !foreign) t.feeCents ?: 0L else 0L)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 9.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                t.counterparty ?: stringResource(friendlyTypeRes(t.type)),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(timeOnly(t.txDateMillis))
                    append(" · ")
                    append(stringResource(friendlyTypeRes(t.type)))
                    t.accountOrCard?.let { append(" · •$it") }
                    if (!foreign) t.feeCents?.takeIf { it > 0 }?.let {
                        append(" · ").append(stringResource(R.string.fee_caption, formatMoney(it)))
                    }
                },
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (foreign) sign + formatMoney(total, t.currency)
                else sign + formatAmount(total).removePrefix("+").removePrefix("-"),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color,
            )
            if (foreign && t.costSarCents != null) {
                Text(
                    "≈ $sign" + formatMoney(t.costSarCents),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
