package com.markettwits.waifupics.cache.kstore

import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.file.FileCodec
import kotlinx.io.files.Path
import io.github.xxfast.kstore.file.storeOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

actual inline fun <reified T : @Serializable Any> listStoreOfWrapper(
    path: String,
    fileName: String,
    default: List<T>,
    enableCache: Boolean,
    json: Json,
    legacyPath: String?
): KStore<List<T>> {
    val fullPath = persistentFile(path, fileName, legacyPath)
    val mirror = Path("$fullPath.recovery")
    return KStore(default, enableCache, RecoverableListCodec(
        FileCodec<List<T>>(fullPath, json = json), FileCodec<List<T>>(mirror, json = json),
        copyPrimary = { mirrorFile(fullPath, mirror) },
        restorePrimary = { mirrorFile(mirror, fullPath) }
    ) { mirrorMatches(fullPath, mirror) })
}

actual inline fun <reified T : @Serializable Any> storeOfWrapper(
    path: String,
    fileName: String,
    default: T?,
    enableCache: Boolean,
    json: Json,
    legacyPath: String?
): KStore<T> {
    val fullPath = persistentFile(path, fileName, legacyPath)
    return storeOf(fullPath, default, enableCache, json)
}