package com.markettwits.waifupics.about

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

@Composable
@Suppress("DEPRECATION")
internal actual fun rememberChannel(): Channel {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        if (context.packageManager.getInstallerPackageName(context.packageName) == "com.android.vending") {
            Channel.External("Open Google Play", "market://details?id=${context.packageName}")
        } else Channel.Direct(AndroidInstaller(context))
    }
}

private class AndroidInstaller(private val context: Context) :
    InstallerFiles(Target.Android, File(context.cacheDir, "updates")) {
    private val manager = context.packageManager
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun wifiAvailable(): Boolean {
        val network = connectivity?.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    @Suppress("DEPRECATION")
    override fun verifyPackage(file: File, release: Release) {
        val modern = Build.VERSION.SDK_INT >= 28
        val flags = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val current = manager.getPackageInfo(context.packageName, flags)
        val candidate = requireNotNull(manager.getPackageArchiveInfo(file.absolutePath, flags))
        fun PackageInfo.code() = if (modern) longVersionCode else versionCode.toLong()
        fun PackageInfo.signers() =
            (if (modern) signingInfo?.apkContentsSigners else signatures).orEmpty().toSet()
        require(candidate.packageName == context.packageName && candidate.versionName == release.version)
        require(candidate.code() == release.versionCode.toLong() && candidate.code() > current.code())
        val trusted = current.signers()
        require(trusted.isNotEmpty() && candidate.signers() == trusted)
    }

    override fun installAllowed() = Build.VERSION.SDK_INT < 26 || manager.canRequestPackageInstalls()

    override fun launch(file: File): Launch {
        if (!installAllowed()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return Launch.Permission
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return Launch.Opened
    }
}

@Composable
internal actual fun ObserveConnection(updates: Updates) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(updates, lifecycle) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val main = Handler(Looper.getMainLooper())
        var disposed = false
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var connected = manager?.activeNetwork != null
            private var wifi = false
            override fun onLost(network: Network) {
                connected = false
                wifi = false
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val unmetered = online && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                val restored = !connected && online
                if (restored || (!wifi && unmetered)) main.post {
                    if (!disposed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        updates.foreground(restored)
                    }
                }
                connected = online
                wifi = unmetered
            }
        }
        val registered = manager != null && runCatching {
            manager.registerDefaultNetworkCallback(callback)
        }.isSuccess
        onDispose {
            disposed = true
            if (registered) {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (_: IllegalArgumentException) {
                    // Android may already have removed this callback.
                }
            }
        }
    }
}
