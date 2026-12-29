package com.markettwits.image_action.impl

import org.w3c.files.File
import kotlin.js.JsArray
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@JsFun(SHARE_FILES_FUNCTION)
internal actual external fun shareFilesWithBrowser(files: JsArray<File>): Promise<JsBoolean>

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@JsFun(SHARE_LINK_FUNCTION)
internal actual external fun copyOrShareLinkWithBrowser(url: JsString): Promise<JsBoolean>

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
@JsFun(COPY_IMAGE_FUNCTION)
internal actual external fun copyImageWithBrowser(file: File): Promise<JsBoolean>
