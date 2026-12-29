package com.markettwits.waifupics.about

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateDialogs(updates: Updates, allowPrompt: Boolean, onRestart: () -> Unit) {
    val welcome = updates.welcome
    val browser = updates.browser
    var announced by remember { mutableStateOf(false) }
    LaunchedEffect(browser?.status, allowPrompt) {
        if (browser?.status == "available" && allowPrompt && !announced) {
            announced = true
            updates.sheet = true
        }
    }
    if (!updates.sheet && welcome == null) return
    val release = welcome ?: updates.release
    val title = when {
        welcome != null -> "What’s new"
        updates.phase in listOf(Phase.Ready, Phase.Permission, Phase.Opening) -> "Ready to install"
        else -> "Update available"
    }
    WaifuSheet(title, onDismissRequest = {
        updates.welcome = null
        updates.sheet = false
    }) { dismiss ->
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (browser != null) {
                val busy = browser.status == "restarting"
                Box(Modifier.clip(RoundedCornerShape(24.dp))) {
                    BrandHeader("WaifuPics", "A new version is ready. Restart to use it.")
                }
                if (browser.status == "failed") Text("Couldn’t restart. Check for updates again.")
                Button(onClick = { onRestart(); browser.restart() }, enabled = !busy, modifier = actionSize) {
                    Text(if (busy) "Restarting…" else "Restart now")
                }
                TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) { Text("Later") }
            } else if (release != null && updates.installer != null) {
                val target = updates.installer.target
                val size = megabytes(release.asset(target).size)
                Box(Modifier.clip(RoundedCornerShape(24.dp))) {
                    BrandHeader("WaifuPics ${release.version}",
                        if (welcome != null) "Update installed" else "$VERSION  →  ${release.version}    ·    $size",
                        installed = welcome != null || updates.phase == Phase.Ready)
                }
                if (release.changelog.isNotEmpty()) {
                    if (welcome == null) Text("What’s new", style = MaterialTheme.typography.titleMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        release.changelog.forEach { note ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.padding(top = 8.dp).size(7.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                                Text(note, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                if (welcome != null) {
                    Button(onClick = dismiss, modifier = actionSize) { Text("Got it") }
                } else InstallActions(updates, target, release.asset(target).size)
            }
        }
    }
}

private val actionSize = Modifier.fillMaxWidth().heightIn(min = 54.dp)

internal fun megabytes(bytes: Long): String {
    val hundredths = (bytes + 5000) / 10000
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} MB"
}

@Composable
private fun InstallActions(updates: Updates, target: Target, size: Long) {
    val phase = updates.phase
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (phase == Phase.Downloading) {
            val value = updates.progress
            val animated by animateFloatAsState(value)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.primaryContainer)
                .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (value == 1f) "Verifying update…" else "${(value * 100).toInt()}%   ·   ${megabytes(size)}",
                        style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                    LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
                }
                IconButton(onClick = updates::cancel) {
                    Icon(Icons.Default.Close, "Cancel download", tint = colors.onPrimaryContainer)
                }
            }
            return@Column
        }
        val ready = phase in listOf(Phase.Ready, Phase.Permission, Phase.OpenFailed, Phase.Opening)
        val info = when {
            phase == Phase.Permission -> "Allow installs from WaifuPics to continue. Android will ask you to confirm."
            phase == Phase.Failed -> "Couldn’t download or verify the update. Please try again."
            phase == Phase.OpenFailed -> "Couldn’t open the installer. Please try again."
            ready && target == Target.Windows -> "This installer is not code-signed. Open it only if you trust this release."
            ready && target != Target.Android -> "This app is not notarized. Open the disk image and drag WaifuPics to Applications."
            else -> null
        }
        if (info != null) Text(info, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Button(onClick = { if (ready) updates.open() else updates.download() },
            modifier = actionSize, enabled = phase != Phase.Opening && phase != Phase.Checking) {
            Icon(if (ready) Icons.Default.Check else Icons.Outlined.Download, null, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(when {
                phase == Phase.Opening -> "Verifying…"
                phase == Phase.Failed -> "Try again"
                ready -> target.action
                else -> "Download update"
            }, textAlign = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { updates.defer(true) }, modifier = Modifier.weight(1f)) {
                Text("Skip version", color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            TextButton(onClick = { updates.defer(false) }, modifier = Modifier.weight(1f)) {
                Text("Remind in 3 days", textAlign = TextAlign.Center)
            }
        }
    }
}
