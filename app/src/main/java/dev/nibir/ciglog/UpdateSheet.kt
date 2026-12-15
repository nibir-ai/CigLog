package dev.nibir.ciglog

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri

@Composable
internal fun UpdateSheet(updates: AppUpdates) {
    val context = LocalContext.current
    val status = updates.status
    val close = { updates.visible = false }
    fun install() {
        val ready = updates.status as? UpdateStatus.Ready ?: return
        if (!ready.file.isFile) return updates.missingFile()
        if (!context.packageManager.canRequestPackageInstalls()) {
            updates.installHint = "Allow installs from CigLog in Android settings, then come back here."
            return
        }
        updates.installHint = null
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", ready.file)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            updates.installHint = "Android couldn’t open the installer. Check your device’s app installation settings."
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { install() }
    fun requestInstall() {
        if (context.packageManager.canRequestPackageInstalls()) return install()
        try {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
        } catch (_: Exception) {
            updates.installHint = "Open Android settings and allow CigLog under Install unknown apps."
        }
    }

    val busy = status == UpdateStatus.Checking || status is UpdateStatus.Downloading
    val title = when (status) {
        UpdateStatus.Idle -> "CigLog ${BuildConfig.VERSION_NAME}"
        UpdateStatus.Checking -> "Checking for updates…"
        UpdateStatus.Current -> "You’re up to date"
        is UpdateStatus.Available -> "CigLog ${status.release.version} is available"
        is UpdateStatus.Downloading -> if (updates.percent == 100) "Verifying update…" else "Downloading ${updates.percent}%"
        is UpdateStatus.Ready -> "Ready to install"
        is UpdateStatus.Failed -> "Update paused"
    }
    val detail = when (status) {
        UpdateStatus.Idle -> "Get new versions directly from GitHub. Your journal stays on this device."
        UpdateStatus.Checking -> "Looking for the latest release on GitHub."
        UpdateStatus.Current -> "CigLog ${BuildConfig.VERSION_NAME} is installed."
        is UpdateStatus.Available -> "Installed ${BuildConfig.VERSION_NAME}   →   ${status.release.version}   ·   ${(status.release.bytes / 1048576.0).oneDecimal()} MB"
        is UpdateStatus.Downloading -> "CigLog ${status.release.version}   ·   ${(status.release.bytes / 1048576.0).oneDecimal()} MB"
        is UpdateStatus.Ready -> updates.installHint ?: "CigLog ${status.release.version} verified. Android may ask you to allow installs from CigLog before you confirm the update."
        is UpdateStatus.Failed -> status.message
    }
    Sheet(close) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("App updates", Modifier.weight(1f), style = type.titleLarge)
            MarkButton(Mark.Close, "Close updates", true, close)
        }
        Spacer(Modifier.height(12.dp))
        UpdateIcon(status, updates.percent, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(18.dp))
        Text(title, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            style = type.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(detail, Modifier.fillMaxWidth(), style = type.bodyMedium, textAlign = TextAlign.Center,
            color = palette.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        val highlights = when(status) {
            is UpdateStatus.Available -> status.release.highlights
            is UpdateStatus.Ready -> status.release.highlights
            else -> emptyList()
        }
        if (highlights.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(palette.surfaceContainer, panel).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("What’s new", style = type.titleMedium)
                highlights.forEachIndexed { i,line ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).background(palette.primary.copy(.12f), CircleShape),
                            contentAlignment=Alignment.Center) {
                            Text("0${i+1}",style=type.labelMedium,color=palette.primary)
                        }
                        Text(line,Modifier.weight(1f).padding(start=12.dp),style=type.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        if (!busy) {
            Button(onClick = {
                when (status) {
                    is UpdateStatus.Available -> updates.download(status.release)
                    is UpdateStatus.Ready -> requestInstall()
                    else -> updates.check()
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 55.dp), colors = actionColors()) {
                Glyph(if (status is UpdateStatus.Available) Mark.Download else Mark.Update, 20.dp)
                Spacer(Modifier.width(10.dp))
                Text(when (status) {
                    is UpdateStatus.Ready -> "Install update"
                    is UpdateStatus.Available -> "Download update"
                    is UpdateStatus.Failed -> "Try again"
                    UpdateStatus.Current -> "Check again"
                    else -> "Check for updates"
                }, style = type.titleSmall)
            }
            Spacer(Modifier.height(18.dp))
        }
        HorizontalDivider(color = palette.outlineVariant)
        Row(Modifier.fillMaxWidth().toggleable(updates.automatic, role = Role.Switch, onValueChange = updates::toggleAutomatic)
            .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Check automatically", style = type.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("Check GitHub when you open CigLog, at most once a day. You choose when to download.",
                    style = type.bodySmall, color = palette.onSurfaceVariant)
            }
            Switch(updates.automatic, null, colors = SwitchDefaults.colors(checkedTrackColor = orange,
                checkedThumbColor = Color.Black))
        }
    }
}

@Composable
private fun UpdateIcon(status: UpdateStatus, percent: Int, modifier: Modifier) {
    val ring by animateFloatAsState(if (status is UpdateStatus.Downloading) percent / 100f else 1f,
        label = "Download progress")
    val accent = palette.tertiary
    Box(modifier.size(134.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(orange.copy(.38f), Color.Transparent)))
            repeat(40) { tick ->
                rotate(tick * 9f) {
                    drawLine(accent.copy(.45f), Offset(center.x, 1.dp.toPx()), Offset(center.x, 5.dp.toPx()),
                        1.3.dp.toPx(), StrokeCap.Round)
                }
            }
            drawCircle(Color(0xff241915), size.minDimension / 2 - 12.dp.toPx())
        }
        val track = accent.copy(.14f)
        if (status == UpdateStatus.Checking || status is UpdateStatus.Downloading && percent == 100) {
            CircularProgressIndicator(Modifier.size(114.dp), color = accent, trackColor = track)
        } else {
            CircularProgressIndicator(progress = { ring }, modifier = Modifier.size(114.dp),
                color = orange, trackColor = track, strokeWidth = 4.dp)
        }
        Image(painterResource(R.drawable.cat), null, Modifier.size(88.dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(34.dp)
            .background(orange, CircleShape).border(2.dp, palette.surface, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(when (status) {
                UpdateStatus.Current, is UpdateStatus.Ready -> Mark.Check
                is UpdateStatus.Available, is UpdateStatus.Downloading -> Mark.Download
                else -> Mark.Update
            }, 19.dp, Color.Black, 2.5f)
        }
    }
}
