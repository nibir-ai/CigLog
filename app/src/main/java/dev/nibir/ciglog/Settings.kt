package dev.nibir.ciglog

import androidx.core.content.edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.time.*

@Composable
fun SettingRow(mark: Mark, title: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(role = Role.Button, onClick = action)
        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(mark, 23.dp, palette.primary)
        Spacer(Modifier.width(14.dp))
        Text(title, Modifier.weight(1f), style = type.titleMedium)
        Glyph(Mark.Next, 18.dp, palette.onSurfaceVariant)
    }
}

@Composable
fun SettingsSheet(
    appearance: Int, haptics: Boolean, logs: List<Log>, zone: ZoneId,
    changeAppearance: (Int) -> Unit, changeHaptics: (Boolean) -> Unit, close: () -> Unit,
    notify: (String) -> Unit, openUpdates: () -> Unit, tools: TrackTools
) {
    val context = LocalContext.current
    val app = context.applicationContext as CigLog
    val prefs = remember { app.getSharedPreferences("preferences", android.content.Context.MODE_PRIVATE) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var showInstructions by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            exporting = true
            app.tasks.launch {
                val result = runCatching {
                    requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { out ->
                        out.write("id,local_date,local_time,time_zone,utc_timestamp\r\n")
                        logs.asReversed().forEach { log ->
                            out.write("${log.entry.id},${log.time.toLocalDate()},${log.time.toLocalTime()},$zone,${Instant.ofEpochMilli(log.entry.millis)}\r\n")
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    exporting = false
                    close()
                    notify(if (result.isSuccess) "CSV exported" else "Couldn’t write the file. Try another folder.")
                }
            }
        }
    }
    Sheet(close) {
        Text("Settings", style = type.headlineMedium)
        SettingRow(Mark.Chart, "Stories and privacy") { tools.open(Panel.StorySettings) }
        Section("Plan and support")
        SettingRow(Mark.Heartbeat, if (tools.tracking.plan == null) "Cut down at my pace" else "My plan") { tools.open(Panel.Plan) }
        SettingRow(Mark.Sun, "Quit support") { tools.open(Panel.Help) }
        SettingRow(Mark.Chart, "Pack prices") { tools.open(Panel.Prices) }
        Section("Day and reminders")
        val minute = Reminders.minute(context)
        val status = if (minute >= 0 && Reminders.allowed(context)) tools.time(minute) else "Off"
        SettingRow(Mark.Clock, "Day starts ${tools.time(tools.tracking.clock.start)} · Check-in $status") {
            tools.open(Panel.Preferences)
        }
        Section("Appearance and widgets")
        Spacer(Modifier.height(10.dp))
        ChoiceRow(listOf("System", "Light", "Dark"), appearance, changeAppearance)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(haptics, role = Role.Switch, onValueChange = changeHaptics),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Haptic feedback", Modifier.weight(1f), style = type.titleMedium)
            Switch(haptics, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = orange, checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(sound, role = Role.Switch) {
            sound = it
            prefs.edit { putBoolean("sound", it) }
        }, verticalAlignment = Alignment.CenterVertically) {
            Text("Sound effects", Modifier.weight(1f), style = type.titleMedium)
            Switch(sound, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = orange, checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
        }
        HorizontalDivider(color = palette.outlineVariant)
        fun pin(widget: Class<out CounterWidget>) {
            showInstructions = !requestWidget(context, widget)
        }
        SettingRow(Mark.Widget, "Compact widget · 2 × 1") { pin(CounterWidget::class.java) }
        SettingRow(Mark.Cigarette, "Wide widget · 4 × 2") { pin(WideWidget::class.java) }
        if (showInstructions) {
            Text(PIN_INSTRUCTIONS,
                style = type.bodyMedium, color = palette.onSurfaceVariant)
        }
        HorizontalDivider(color = palette.outlineVariant)
        Section("Data and app updates")
        SettingRow(Mark.Lock, "Backup and restore") { tools.open(Panel.Backup) }
        SettingRow(Mark.History, "What’s new") { tools.open(Panel.WhatsNew) }
        SettingRow(Mark.Update, "App updates  ·  ${BuildConfig.VERSION_NAME}", openUpdates)
        val checked = context.getSharedPreferences("updates", android.content.Context.MODE_PRIVATE)
            .getLong("last_check", 0)
        val last = Instant.ofEpochMilli(checked).atZone(zone)
        Note(if (checked == 0L) "Updates haven’t been checked yet." else
            "Last check · ${last.toLocalDate().shortDate()} at ${tools.time(last.toLocalTime().minutes())}")
        if (exporting) Working("Exporting log…") else SettingRow(Mark.Download, "Export entries only · CSV") { export.launch("CigLog-${LocalDate.now(zone)}.csv") }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Mark.Lock, 19.dp, palette.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text("Your log stays on this device. Save a backup before uninstalling to keep your journal and plan.",
                style = type.bodySmall, color = palette.onSurfaceVariant)
        }
        Spacer(Modifier.height(20.dp))
        Button(close, Modifier.fillMaxWidth().heightIn(min = 54.dp), colors = actionColors()) { Text("Done") }
    }
}

@Composable
private fun Section(label: String) {
    Text(label, Modifier.padding(top = 18.dp, bottom = 4.dp), style = type.titleSmall, color = palette.tertiary)
}
