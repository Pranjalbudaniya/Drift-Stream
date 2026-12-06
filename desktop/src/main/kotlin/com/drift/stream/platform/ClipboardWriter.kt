package com.drift.stream.platform

import java.awt.GraphicsEnvironment
import java.awt.HeadlessException
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

interface ClipboardWriter {
    fun copy(text: String): Boolean
}

class JdkClipboardWriter internal constructor(
    private val isHeadless: () -> Boolean,
    private val toolkitProvider: () -> Toolkit,
) : ClipboardWriter {
    constructor() : this(
        isHeadless = { GraphicsEnvironment.isHeadless() },
        toolkitProvider = { Toolkit.getDefaultToolkit() },
    )

    override fun copy(text: String): Boolean {
        if (isHeadless()) return false
        return try {
            val selection = StringSelection(text)
            toolkitProvider().systemClipboard.setContents(selection, null)
            true
        } catch (_: HeadlessException) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
