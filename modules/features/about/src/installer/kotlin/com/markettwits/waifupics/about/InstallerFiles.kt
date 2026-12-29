package com.markettwits.waifupics.about

import java.io.File
import java.io.InputStream
import java.io.IOException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext


private const val RELEASE_KEY = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAkFjd7b4zRf0TWH/N47h1ubNAsHn3eWkie0Itsn8p3f8H0QJhXiNCVg995HVmRmqfNXgYDx/e8a7sZPuXkS8k/i9ygGLvGNKU6Pw++f2Kl2xQBi/USiFtLbCjxQhzFngFMY0YJL4SvnEm8AzlPGwoL6OTPFk+aPpeNyZd1gBqLfXg8iDLAE1hhSAkXnj8J6l4EGQMcTCwxJHtAfXpAr2XXRhHqXxRD/BSC7L7sgH8s6iqEcCzEJMI5XNJQcV8h1+U+ScfxVwuCzfPO/o92/N5YC5qaQJoLMWUEQyE6Rzgm9AU2ObvBTIwDyPKApbxqNjN1aRibThjD/PbyUE9JMVSVwIDAQAB"

// Verify both network and cached bytes before trusting URLs or checksums.
internal fun authenticatedRelease(raw: String, publicKey: String = RELEASE_KEY): Release {
    val prefix = "{\"signature\":\""
    require(raw.startsWith(prefix) && raw.length <= 5000)
    val end = raw.indexOf("\",", prefix.length)
    require(end == prefix.length + 344)
    val payload = "{" + raw.substring(end + 2)
    val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(publicKey)))
    val verifier = Signature.getInstance("SHA256withRSA")
    verifier.initVerify(key)
    verifier.update(payload.encodeToByteArray())
    require(verifier.verify(Base64.decode(raw.substring(prefix.length, end))))
    return parseRelease(payload)
}

private fun <T> readUrl(address: String, offset: Long = 0, size: Long = 0, read: (InputStream, Long) -> T): T {
    var url = URL(address)
    repeat(5) {
        require(url.protocol == "https" && url.port in listOf(-1, 443) && url.userInfo == null)
        require(url.host in setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            when (connection.responseCode) {
                200 -> return connection.inputStream.use { read(it, 0) }
                206 -> {
                    require(offset > 0 && connection.getHeaderField("Content-Range") == "bytes $offset-${size - 1}/$size")
                    return connection.inputStream.use { read(it, offset) }
                }
                301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                else -> error("Release unavailable")
            }
        } finally {
            connection.disconnect()
        }
    }
    error("Too many redirects")
}

internal fun readFeed(input: InputStream): String {
    val data = ByteArray(5001)
    var count = 0
    while (count < data.size) {
        val n = input.read(data, count, data.size - count)
        if (n < 0) return data.decodeToString(0, count, throwOnInvalidSequence = true)
        count += n
    }
    error("Oversized feed")
}

internal abstract class InstallerFiles(final override val target: Target, private val directory: File) : Installer {
    private fun file(release: Release) = File(directory, release.asset(target).url.substringAfterLast('/'))

    private fun partial(release: Release) = File(directory, release.asset(target).sha256 + ".part")
    final override fun authenticate(raw: String) = authenticatedRelease(raw)

    override suspend fun fetch() = withContext(Dispatchers.IO) {
        readUrl("$RELEASES/latest/download/update.json") { input, _ -> readFeed(input) }
    }

    override suspend fun clean(keep: Release?) = withContext(Dispatchers.IO) {
        val retained = keep?.let(::file)
        val resumable = keep?.takeIf { target != Target.Android }?.let(::partial)
        directory.listFiles()?.forEach {
            if (it != retained && it != resumable && (it.name.startsWith("WaifuPics-v") || it.name.endsWith(".part"))) it.delete()
        }
        Unit
    }

    protected open fun verifyPackage(file: File, release: Release) {}
    protected abstract fun launch(file: File): Launch

    private suspend fun verified(release: Release): File = withContext(Dispatchers.IO) {
        val file = file(release)
        val asset = release.asset(target)
        require(file.isFile && file.length() == asset.size)
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                hash.update(buffer, 0, count)
            }
        }
        require(hash.digest().toHexString() == asset.sha256)
        verifyPackage(file, release)
        file
    }

    override suspend fun ready(release: Release): Boolean = withContext(Dispatchers.IO) {
        if (!file(release).exists()) return@withContext false
        try {
            verified(release)
            true
        } catch (_: Exception) {
            ensureActive()
            file(release).delete()
            false
        }
    }

    // Only the fixed, validated asset URL is ever requested. Do not follow arbitrary redirects.
    protected open fun stream(asset: Asset, offset: Long, consume: (InputStream, Long) -> Unit) =
        readUrl(asset.url, offset, asset.size, consume)

    override suspend fun download(release: Release, wifiOnly: Boolean, progress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val asset = release.asset(target)
            check(directory.mkdirs() || directory.isDirectory)
            val resume = target != Target.Android
            val partial = if (resume) partial(release) else File.createTempFile("download-", ".part", directory)
            val offset = partial.length().takeIf { it in 1 until asset.size } ?: 0L
            var interrupted = false
            val destination = file(release)
            try {
                check(!wifiOnly || wifiAvailable())
                stream(asset, offset) { input, start ->
                    java.io.FileOutputStream(partial, start > 0).use { output ->
                        val buffer = ByteArray(65536)
                        var total = start
                        var percent = -1
                        while (true) {
                            ensureActive()
                            check(!wifiOnly || wifiAvailable())
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= asset.size)
                            output.write(buffer, 0, n)
                            val next = (total * 100 / asset.size).toInt()
                            if (next != percent) {
                                progress(total.toFloat() / asset.size)
                                percent = next
                            }
                        }
                        if (total != asset.size) throw java.io.EOFException("Incomplete installer")
                    }
                }
                ensureActive()
                check(partial.renameTo(destination))
                try {
                    verified(release)
                } catch (failure: Exception) {
                    destination.delete()
                    throw failure
                }
                Unit
            } catch (failure: IOException) {
                interrupted = resume && partial.length() in 1 until asset.size
                throw failure
            } finally {
                if (!interrupted) partial.delete()
            }
        }

    override suspend fun open(release: Release) = launch(verified(release))
}
