@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.markettwits.image_action.api

import org.khronos.webgl.Int8Array
import kotlin.js.JsString
import kotlin.js.Promise

internal actual fun offlineBytes(key: JsString, bytes: Int8Array?): Promise<Int8Array> =
    js("($OFFLINE_BYTES)")(key, bytes)

internal actual fun offlineEntries(clear: Boolean): Promise<JsString> =
    js("($OFFLINE_ENTRIES)")(clear)
