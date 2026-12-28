@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.markettwits.image_action.api

import org.khronos.webgl.Int8Array
import kotlin.js.JsString
import kotlin.js.Promise

@JsFun(OFFLINE_BYTES)
internal actual external fun offlineBytes(key: JsString, bytes: Int8Array?): Promise<Int8Array>

@JsFun(OFFLINE_ENTRIES)
internal actual external fun offlineEntries(clear: Boolean): Promise<JsString>
