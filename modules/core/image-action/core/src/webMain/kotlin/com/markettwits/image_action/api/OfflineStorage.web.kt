@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.markettwits.image_action.api

import org.khronos.webgl.Int8Array
import kotlin.js.JsString
import kotlin.js.Promise

import kotlinx.coroutines.await
import okio.Buffer
import okio.BufferedSource
import org.khronos.webgl.get
import org.khronos.webgl.set
import kotlin.js.toJsString

internal actual fun platformOfflineStorage(): OfflineStorage = BrowserOfflineStorage

private object BrowserOfflineStorage : OfflineStorage {
    override suspend fun entries(): Map<String, Long> {
        val listing = offlineEntries(false).await<JsString>().toString()
        return listing.lines().filter { it.isNotEmpty() }.associate {
            it.substringBefore(':') to it.substringAfter(':').toLong()
        }
    }

    override suspend fun open(key: String): BufferedSource? {
        val array = offlineBytes(key.toJsString(), null).await<Int8Array>()
        return if (array.length == 0) null else Buffer().write(ByteArray(array.length) { array[it] })
    }

    override suspend fun save(key: String, bytes: ByteArray) {
        val array = Int8Array(bytes.size)
        for (i in bytes.indices) array[i] = bytes[i]
        offlineBytes(key.toJsString(), array).await<Int8Array>()
    }

    override suspend fun clear() { offlineEntries(true).await<JsString>() }
}

internal expect fun offlineBytes(key: JsString, bytes: Int8Array?): Promise<Int8Array>
internal expect fun offlineEntries(clear: Boolean): Promise<JsString>

internal const val OFFLINE_BYTES = """
function(key, bytes) {
    return caches.open("waifupics-offline-v1").then(function(cache) {
        var path = "/waifupics-offline/" + key;
        if (bytes != null) {
            var response = new Response(bytes, {headers: {"X-Size": String(bytes.length)}});
            return cache.put(path, response).then(function() { return bytes; });
        }
        return cache.match(path).then(function(result) {
            return result ? result.arrayBuffer().then(function(b) { return new Int8Array(b); }) : new Int8Array(0);
        });
    });
}
"""

internal const val OFFLINE_ENTRIES = """
function(clear) {
    var name = "waifupics-offline-v1";
    if (clear) return caches.delete(name).then(function() { return ""; });
    return caches.open(name).then(function(cache) {
        return cache.keys().then(function(keys) {
            return Promise.all(keys.map(function(request) {
                return cache.match(request).then(function(response) {
                    return request.url.split("/").pop() + ":" + response.headers.get("X-Size");
                });
            }));
        }).then(function(entries) { return entries.join("\n"); });
    });
}
"""
