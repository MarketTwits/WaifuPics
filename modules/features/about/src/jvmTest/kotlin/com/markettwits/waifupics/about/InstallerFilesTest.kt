package com.markettwits.waifupics.about

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class InstallerFilesTest {
    @Test
    fun signatureCoversExactPayloadAndRequiresTrustedKey() {
        val pair = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val data = kotlinx.serialization.json.Json.encodeToString(fixture())
        val key = java.util.Base64.getEncoder().encodeToString(pair.public.encoded)
        val signature = java.security.Signature.getInstance("SHA256withRSA").run {
            initSign(pair.private)
            update(data.toByteArray())
            java.util.Base64.getEncoder().encodeToString(sign())
        }
        val raw = """{"signature":"$signature",${data.drop(1)}"""
        assertEquals(fixture(), authenticatedRelease(raw, key))
        assertFails { authenticatedRelease(raw) }
        assertFails { authenticatedRelease(data, key) }
        assertFails { authenticatedRelease(raw.replace("99.0.0", "99.0.1"), key) }
    }

    @Test
    fun interruptedDesktopStreamResumesWithTheSameDigest() = runBlocking {
        val directory = createTempDirectory().toFile()
        val bytes = ByteArray(150000) { it.toByte() }
        val release = fixture(size = bytes.size.toLong(),
            digest = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString())
        val offsets = mutableListOf<Long>()
        val files = object : InstallerFiles(Target.MacArm, directory) {
            override fun stream(asset: Asset, offset: Long, consume: (InputStream, Long) -> Unit) {
                offsets.add(offset)
                val n = if (offset == 0L) 41000 else bytes.size - offset.toInt()
                bytes.inputStream(offset.toInt(), n).use { consume(it, offset) }
            }
            override fun launch(file: File) = Launch.Opened
        }
        try {
            assertFails { files.download(release, false) {} }
            files.clean(release)
            files.download(release, false) {}
            assertEquals(listOf(0L, 41000L), offsets)
            assertTrue(files.ready(release))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun architecturesAndManifestLimits() {
        assertEquals(Target.MacArm, desktopTarget("Mac OS X", "aarch64"))
        assertEquals(Target.MacIntel, desktopTarget("Mac OS X", "x86_64"))
        assertEquals(Target.Windows, desktopTarget("Windows 11", "amd64"))
        assertNull(desktopTarget("Windows 11", "arm64"))
        assertNull(desktopTarget("Linux", "amd64"))
        assertEquals(5000, readFeed(ByteArray(5000).inputStream()).length)
        assertFails { readFeed(ByteArray(5001).inputStream()) }
    }

    @Test
    fun partialCorruptAndReplacedFilesNeverLaunch() = runBlocking {
        val directory = createTempDirectory().toFile()
        val good = ByteArray(150000) { it.toByte() }
        var source = good
        var opened = 0
        val release = fixture(size = good.size.toLong(),
            digest = MessageDigest.getInstance("SHA-256").digest(good).toHexString())
        val files = object : InstallerFiles(Target.Windows, directory) {
            override fun stream(asset: Asset, offset: Long, consume: (InputStream, Long) -> Unit) =
                source.inputStream().use { consume(it, 0) }
            override fun launch(file: File): Launch { opened++; return Launch.Opened }
        }
        try {
            for (bad in listOf(good.copyOf(100), good + 1.toByte(), ByteArray(good.size))) {
                source = bad
                assertFails { files.download(release, false) {} }
                if (source.size < good.size) assertEquals(source.size.toLong(), directory.listFiles()!!.single().length())
                else assertTrue(directory.listFiles()!!.isEmpty())
            }
            source = good
            assertFails { files.download(release, true) {} }
            val progress = mutableListOf<Float>()
            files.download(release, false) { progress.add(it) }
            assertEquals(1f, progress.last())
            assertTrue(files.ready(release))
            files.open(release)
            directory.listFiles()!!.single().writeBytes(ByteArray(good.size))
            assertFails { files.open(release) }
            assertEquals(1, opened)
            files.clean(null)
            assertTrue(directory.listFiles()!!.isEmpty())
        } finally {
            directory.deleteRecursively()
        }
        Unit
    }
}
