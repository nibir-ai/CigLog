package dev.nibir.ciglog

import android.Manifest
import android.content.Context
import androidx.core.content.edit
import java.math.RoundingMode
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import java.time.*
import java.util.Locale

@Composable
fun TrackingPreferences(tools: TrackTools) {
    val context = LocalContext.current
    var boundary by rememberSaveable { mutableIntStateOf(tools.tracking.clock.start) }
    var reminder by rememberSaveable { mutableIntStateOf(Reminders.minute(context)) }
    var enabled by rememberSaveable { mutableStateOf(reminder >= 0) }
    var allowed by remember { mutableStateOf(Reminders.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Reminders.allowed(context) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it && Reminders.allowed(context)
    }
    Text("Day and reminders", style = type.headlineMedium)
    TimeRow("Day starts", boundary, tools) { boundary = it }
    val tracking = tools.tracking
    val zone = tracking.clock.zone
    val example = minuteTime(boundary).minusMinutes(1).minutes()
    Note("A log at ${tools.time(example)} belongs to the day that started at ${tools.time(boundary)}. This also updates History, widgets and reviews.")
    if (boundary != tracking.clock.start) {
        val affected = remember(tracking, boundary) {
            tracking.reopenedBy(boundary, System.currentTimeMillis())
        }
        Note("Existing confirmations to review again · ${affected.size}")
    }
    HorizontalDivider(color = palette.outlineVariant)
    Option("Daily check-in", enabled) {
        enabled = it
        if (it && !allowed && Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (enabled) {
        TimeRow("Around", reminder.takeIf { it >= 0 } ?: 1200, tools) { reminder = it }
        if (allowed) {
            val next = nextReminder(Instant.now(), zone, reminder.takeIf { it >= 0 } ?: 1200).atZone(zone)
            Note("Next check-in · ${next.toLocalDate().shortDate()} around ${tools.time(next.toLocalTime().minutes())}. Android may deliver it later.")
        }
        Note("One quiet reminder with no counts or smoking references.")
        if (!allowed) {
            Note("Notifications are disabled. You can still save your day start. Check-ins will stay off.")
            TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Notification settings") }
        }
    }
    PrimaryAction("Save preferences") {
        tools.journal.perform({ setBoundary(boundary) }) { saved ->
            val scheduled = saved && runCatching {
                Reminders.set(context, if (enabled && allowed) reminder.takeIf { it >= 0 } ?: 1200 else -1)
            }.isSuccess
            if (scheduled) tools.open(null)
            tools.notify(when {
                !scheduled -> "Couldn’t save all preferences. Try again."
                enabled && !allowed -> "Day saved · Check-ins remain off"
                else -> "Preferences saved"
            })
        }
    }
}

@Composable
fun PriceSheet(tools: TrackTools) {
    val prices = tools.tracking.data.prices
    val today = tools.tracking.today
    var from by rememberSaveable { mutableStateOf(today) }
    var editing by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val original = prices.find { it.from == editing }
    val conflict = prices.any { it.from == from && it != original }
    var price by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf((prices.firstOrNull()?.size ?: 10).toString()) }
    var code by rememberSaveable { mutableStateOf(prices.firstOrNull()?.currency ?: "INR") }
    Text("Pack prices", style = type.headlineMedium)
    Note("Prices apply from the selected day until the next change. Your actual pack size only affects cost. The illustrated counter still uses ten.")
    DateRow("Effective from", from) { from = it }
    OutlinedTextField(price, { if (it.matches(Regex("[0-9]{0,8}([.,][0-9]{0,4})?"))) price = it },
        Modifier.fillMaxWidth(), label = { Text("Price per pack") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(size, { if (it.length <= 4 && it.all(Char::isDigit)) size = it }, Modifier.weight(1f),
            label = { Text("Pack size") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(code, { code = it.take(3).uppercase(Locale.ROOT) }, Modifier.weight(1f),
            label = { Text("Currency") }, singleLine = true)
    }
    val valid = runCatching { Price(from, price.replace(',', '.').toBigDecimal(), code, size.toInt()) }.getOrNull()
    if (valid == null) Note("Enter a positive price, 1–1,000 cigarettes and a currency such as INR, USD or EUR.")
    else Note("Estimated ${valid.currency} ${CostLine(valid, 1).estimated.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()} per cigarette")
    if (conflict) Note("A price already starts on this day. Edit that price below or choose another date.")
    if (original != null) Note("Editing the price from ${original.from.shortDate()}")
    PrimaryAction(if (original != null) "Update price" else "Save price", valid != null && !conflict) {
        tools.save("Pack price saved") { savePrice(requireNotNull(valid), original) }
    }
    prices.forEach { item ->
        HorizontalDivider(color = palette.outlineVariant)
        Text(item.from.shortDate(), Modifier.padding(top = 10.dp), style = type.titleMedium)
        Note("${item.currency} ${item.amount.toPlainString()} for ${item.size}")
        Row {
            TextButton({
                editing = item.from
                from = item.from
                price = item.amount.toPlainString()
                code = item.currency
                size = item.size.toString()
            }) { Text("Edit") }
            TextButton({ tools.save("Price removed", undo = { savePrice(item) }) { removePrice(item) } }) { Text("Remove") }
        }
    }
}

@Composable
fun BackupSheet(tools: TrackTools) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<JournalState?>(null) }
    var before by remember { mutableStateOf<JournalState?>(null) }
    var message by remember { mutableStateOf("") }
    val current = tools.tracking.data
    val prefs = remember { context.getSharedPreferences("preferences", Context.MODE_PRIVATE) }
    var last by remember { mutableLongStateOf(prefs.getLong("backup_at", 0)) }
    val zone = tools.tracking.clock.zone
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            working = true
            scope.launch {
                message = try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).buffered().use {
                            JournalBackup.write(current, it)
                        }
                    }
                    last = System.currentTimeMillis()
                    prefs.edit { putLong("backup_at", last) }
                    "Backup saved"
                } catch (_: Exception) { "Couldn’t save this backup. Try a different location." }
                working = false
            }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            working = true
            before = current
            message = ""
            scope.launch {
                preview = try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openInputStream(uri)).buffered().use(JournalBackup::read)
                    }
                } catch (_: Exception) {
                    message = "This file is damaged or unsupported. Your journal is unchanged."
                    null
                }
                working = false
            }
        }
    }
    Text("Backup and restore", style = type.headlineMedium)
    Note("Includes entries, tags, plans, day settings, confirmations, pauses, experiments and prices. Device reminders and app preferences stay here.")
    Note("Backups are unencrypted. Choose a private location on this device.")
    if (last > 0) {
        val at = Instant.ofEpochMilli(last).atZone(zone)
        Note("Last successful backup · ${at.toLocalDate().shortDate()} at ${tools.time(at.toLocalTime().minutes())}")
    } else Note("No backup saved on this device yet.")
    if (working) Working("Working…") else {
        PrimaryAction(if (preview == null) "Save a backup" else "Back up current journal") {
            save.launch("CigLog-${tools.tracking.today}.ciglog")
        }
        OutlinedButton({ load.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Preview a backup") }
        preview?.let { data ->
            Text("Restore preview", Modifier.padding(top = 18.dp), style = type.titleLarge)
            remember(data, zone) { data.recordRange(zone) }?.let { dates ->
                Note("${dates.start.shortDate()} – ${dates.endInclusive.shortDate()}")
            }
            Note("${data.entries.size} entries · ${data.plans.size} plan records · ${data.pauses.size} pauses · ${data.checks.size} day checks · ${data.prices.size} prices · ${data.experiments.size} experiments")
            when {
                current != before -> Note("Your journal changed. Open the backup again to refresh this preview.")
                data == current -> Note("This backup matches your journal. Nothing to restore.")
                else -> {
                    Text("Replacing will remove your current ${current.entries.size} entries and all current tracking records. Save a backup first if you need them.",
                        color = palette.error, style = type.bodyMedium)
                    Button({
                        working = true
                        tools.journal.perform({ replace(data, current) }) { success ->
                            working = false
                            preview = null
                            message = if (success) "Journal restored" else "Restore cancelled. Your journal is unchanged."
                        }
                    }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = palette.error)) {
                        Text("Replace journal with backup")
                    }
                    TextButton({ preview = null }) { Text("Cancel restore") }
                }
            }
        }
    }
    if (message.isNotEmpty()) Text(message, style = type.titleSmall)
}
