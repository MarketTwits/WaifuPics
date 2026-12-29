package com.markettwits.waifupics.gallery

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal actual val galleryIoDispatcher: CoroutineDispatcher = Dispatchers.IO
