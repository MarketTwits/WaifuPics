package com.markettwits.waifupics.cache.kstore

import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.storage.storeOf
import io.github.xxfast.kstore.storage.StorageCodec
import io.github.xxfast.kstore.storage.localStorage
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
    val mirror = "$fileName.recovery"
    return KStore(default, enableCache, RecoverableListCodec(
        StorageCodec<List<T>>(fileName, json), StorageCodec<List<T>>(mirror, json),
        copyPrimary = { localStorage.setItem(mirror, checkNotNull(localStorage.getItem(fileName))) },
        restorePrimary = { localStorage.setItem(fileName, checkNotNull(localStorage.getItem(mirror))) }
    ) { localStorage.getItem(mirror) == localStorage.getItem(fileName) })
}

actual inline fun <reified T : @Serializable Any> storeOfWrapper(
    path: String,
    fileName: String,
    default: T?,
    enableCache: Boolean,
    json: Json,
    legacyPath: String?
): KStore<T> {
    return storeOf(fileName, default)
}