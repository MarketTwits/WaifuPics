package com.markettwits.waifupics.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Desktop
import java.io.File

internal fun desktopTarget(os: String, arch: String): Target? {
    val intel = arch.lowercase() in setOf("x86_64", "amd64", "x64")
    return when {
        os.startsWith("Mac", true) && arch.lowercase() in setOf("aarch64", "arm64") -> Target.MacArm
        os.startsWith("Mac", true) && intel -> Target.MacIntel
        os.startsWith("Windows", true) && intel -> Target.Windows
        else -> null
    }
}

@Composable
internal actual fun rememberChannel(): Channel = remember {
    val target = desktopTarget(System.getProperty("os.name"), System.getProperty("os.arch"))
    if (target == null) Channel.External("View releases", RELEASES)
    else Channel.Direct(object : InstallerFiles(target,
        File(System.getProperty("user.home"), ".com.markettwits.waifupics/updates")) {
        override fun launch(file: File): Launch {
            Desktop.getDesktop().open(file)
            return Launch.Opened
        }
    })
}

@Composable
internal actual fun ObserveConnection(updates: Updates) = Unit
