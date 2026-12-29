package com.markettwits.waifupics.app

import java.awt.Rectangle
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.util.concurrent.CompletableFuture
import kotlin.test.*

class DesktopTest {
    @Test fun windowAlwaysHasAnAccessibleTitleBar() {
        val screens = listOf(Rectangle(-1440, 24, 1440, 900), Rectangle(0, 32, 1120, 740))
        val bounds = Rectangle(-1160, 80, 980, 710)
        assertEquals(bounds, restoreBounds(bounds, screens))
        assertNull(restoreBounds(bounds, screens.drop(1)))
        assertEquals(screens.last(), restoreBounds(Rectangle(0, -180, 1300, 1100), screens))
    }

    @Test fun finderGetsOriginalFileList() {
        val file = File("fixture.gif")
        val drag = FileTransfer(CompletableFuture.completedFuture(file))
        assertEquals(listOf(file), drag.getTransferData(DataFlavor.javaFileListFlavor))
        assertFailsWith<UnsupportedFlavorException> { drag.getTransferData(DataFlavor.stringFlavor) }
    }
}
