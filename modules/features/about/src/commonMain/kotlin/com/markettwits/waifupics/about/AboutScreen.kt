package com.markettwits.waifupics.about

import androidx.compose.animation.animateContentSize
import kotlin.time.Instant
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.image.DefaultImages

@Composable
fun AboutScreen(paddingValues: PaddingValues, updates: Updates, onReplayGuide: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 600.dp)
            .padding(top = paddingValues.calculateTopPadding()).fillMaxSize().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().animateContentSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                val status = updates.browser?.status
                val phase = updates.phase
                val checking = phase == Phase.Checking || status == "checking" ||
                    (updates.installer != null && phase == Phase.Loading)
                val available = updates.badge
                BrandHeader("WaifuPics", "Version $VERSION  ·  Build $BUILD")
                val message = when {
                    checking -> "Checking for updates…"
                    phase == Phase.CheckFailed || status == "failed" -> "Couldn’t check for updates. Try again later."
                    available && phase == Phase.Downloading -> "Downloading  ·  ${(updates.progress * 100).toInt()}%"
                    status == "available" -> "Ready to restart"
                    available && phase == Phase.Ready -> "Ready to install"
                    available -> "Version ${updates.release?.version} is available"
                    status == "current" || (phase == Phase.Current && updates.release == null) -> "You’re up to date"
                    else -> null
                }
                if (message != null) {
                    Text(message, Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val external = updates.channel as? Channel.External
                val uri = LocalUriHandler.current
                var failed by remember { mutableStateOf(false) }
                Button(onClick = {
                    when {
                        external != null -> failed = runCatching { uri.openUri(external.url) }.isFailure
                        available -> updates.showIfAvailable()
                        updates.browser != null -> updates.browser.check()
                        else -> updates.check()
                    }
                }, modifier = Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 54.dp), enabled = !checking) {
                    if (checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(when {
                        external != null -> Icons.AutoMirrored.Outlined.OpenInNew
                        available -> Icons.Outlined.Download
                        else -> Icons.Default.Refresh
                    }, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(external?.label ?: if (available) "View update" else "Check for updates", textAlign = TextAlign.Center)
                }
                if (updates.installer != null) {
                    val checkedAt = updates.prefs.checkedAt
                    if (checkedAt > 0) {
                        val checked = Instant.fromEpochMilliseconds(checkedAt).toString().take(16).replace('T', ' ')
                        Text("Last checked  ·  $checked UTC", Modifier.padding(horizontal = 16.dp),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { failed = runCatching { uri.openUri(RELEASES) }.isFailure }) {
                        Text("Release history")
                    }
                }
                TextButton(onClick = onReplayGuide, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Replay guide")
                }
                if (failed) Text("Open the store on your device to check for updates.", Modifier.padding(16.dp))
            }
        }
        if (updates.installer?.target == Target.Android) {
            val enabled = updates.prefs.wifi
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().toggleable(enabled, enabled = updates.phase != Phase.Loading,
                    role = Role.Switch, onValueChange = updates::wifi).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-download on Wi-Fi", style = MaterialTheme.typography.titleMedium)
                        Text("On unmetered Wi-Fi only. You choose when to install.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(enabled, onCheckedChange = null)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Link("WaifuPics on GitHub", "Source code and releases", "https://github.com/MarketTwits/WaifuPics",
                RoundedCornerShape(22.dp, 22.dp, 5.dp, 5.dp))
            Link("NekosAPI", "Image library and API", "https://nekosapi.com",
                RoundedCornerShape(5.dp, 5.dp, 22.dp, 22.dp))
        }
    }
}

@Composable
private fun Link(title: String, subtitle: String, url: String, shape: RoundedCornerShape) {
    val handler = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    Surface(onClick = { failed = runCatching { handler.openUri(url) }.isFailure }, shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(if (failed) url else subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun BrandHeader(title: String, subtitle: String, installed: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(
        listOf(colors.primaryContainer, colors.primaryContainer.copy(alpha = 0f))))
        .padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(116.dp).drawBehind {
            val unit = size.height / 116
            val c = center + Offset(0f, 4 * unit)
            val rings = Brush.verticalGradient(
                listOf(accent.copy(alpha = .14f), accent.copy(alpha = 0f)),
                startY = c.y, endY = size.height
            )
            for (r in listOf(53f, 75f, 108f)) {
                drawCircle(rings, r * unit, c, style = Stroke(unit))
            }
            fun star(x: Float, y: Float, radius: Float) {
                val p = c + Offset(x * unit, y * unit)
                val r = radius * unit
                drawPath(Path().apply {
                    moveTo(p.x, p.y - r)
                    quadraticTo(p.x, p.y, p.x + r, p.y)
                    quadraticTo(p.x, p.y, p.x, p.y + r)
                    quadraticTo(p.x, p.y, p.x - r, p.y)
                    quadraticTo(p.x, p.y, p.x, p.y - r)
                }, accent)
            }
            star(-74f, -16f, 10f)
            star(71f, 17f, 7f)
            star(94f, -22f, 12f)
            drawCircle(accent.copy(alpha = .5f), 3 * unit, c + Offset(-105f, 17f) * unit)
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.padding(top = 8.dp).size(84.dp).background(colors.surface, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(DefaultImages.appIcon(), null, Modifier.size(66.dp), tint = accent)
                if (title != "WaifuPics") Icon(if (installed) Icons.Default.Check else Icons.Outlined.Download, null,
                    Modifier.padding(top = 5.dp).size(28.dp), tint = colors.onPrimary)
            }
        }
        Text(title, Modifier.padding(horizontal = 16.dp).semantics { heading() },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        Text(subtitle, Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}
