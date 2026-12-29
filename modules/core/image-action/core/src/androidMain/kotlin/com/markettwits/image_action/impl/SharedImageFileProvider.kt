package com.markettwits.image_action.impl

import androidx.core.content.FileProvider

/** Separate component so Android can grant access through the sharing authority. */
class SharedImageFileProvider : FileProvider()
