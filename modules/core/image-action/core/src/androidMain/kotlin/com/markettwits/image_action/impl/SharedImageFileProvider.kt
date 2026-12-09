package com.markettwits.image_action.impl

import android.net.Uri
import androidx.core.content.FileProvider

/** Match the MIME type reported to recipients with the file attachment share intent. */
class SharedImageFileProvider : FileProvider() {
    override fun getType(uri: Uri): String? =
        if (uri.pathSegments.firstOrNull() == "shared_files") {
            AttachmentMimeType
        } else {
            super.getType(uri)
        }
}

internal const val AttachmentMimeType = "application/octet-stream"
