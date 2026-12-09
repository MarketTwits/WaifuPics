package com.markettwits.image_action.impl

import org.w3c.files.File
import kotlin.js.JsArray
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@Suppress("UNUSED_PARAMETER")
internal actual fun shareFilesWithBrowser(files: JsArray<File>): Promise<JsBoolean> =
    js("($SHARE_FILES_FUNCTION)(files)")

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@Suppress("UNUSED_PARAMETER")
internal actual fun copyOrShareLinkWithBrowser(url: JsString): Promise<JsBoolean> =
    js("($SHARE_LINK_FUNCTION)(url)")
