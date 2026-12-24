package org.uijl.lockchess.overlay

import android.app.Instrumentation
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.app.UiAutomation
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.uijl.lockchess.ui.MainActivity

/**
 * Exercises the real accessibility window without suppressing the service under test.
 * All taps and swipes are injected as MotionEvents; no view method is called directly.
 */
@RunWith(AndroidJUnit4::class)
class LockChessOverlayInstrumentedTest {
    private lateinit var instrumentation: Instrumentation
    private lateinit var automation: UiAutomation
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var outputDir: File
    private var displayWidth = 720
    private var displayHeight = 1600
    private val actionResults = StringBuilder()

    @Test
    fun lockedOverlayAcceptsRealTouchInput() {
        instrumentation = InstrumentationRegistry.getInstrumentation()
        outputDir = File(instrumentation.targetContext.filesDir, "lock-screen")
        if (outputDir.exists()) {
            check(outputDir.deleteRecursively()) { "Could not clear ${outputDir.absolutePath}" }
        }
        check(outputDir.mkdirs()) { "Could not create ${outputDir.absolutePath}" }
        try {
            automation = instrumentation.getUiAutomation(
                UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
            )
            val serviceInfo = automation.serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            }
            automation.serviceInfo = serviceInfo
            keyguardManager = instrumentation.targetContext.getSystemService(KeyguardManager::class.java)
            readDisplaySize()
            rebindAccessibilityServiceAfterInstrumentationStart()

            val launch = Intent(instrumentation.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            instrumentation.targetContext.startActivity(launch)
            waitVisibleText("LockChess")
            assertNoOverlay()
            clickText("Zonder klok")
            scrollToTop()
            waitVisibleText("Nieuw spel gestart")
            waitVisibleText("Nog niet vergrendeld. Tik op Vergrendel.")
            record("ACTION: honest idle status visible before locking")
            assertPiece(6, 4, true, "initial e2")
            assertPiece(4, 4, false, "initial e4")
            capture("00-before-lock")
            record("ACTION: fresh game and initial board verified without an overlay")

            clickText("Vergrendel")
            waitUntil("secure keyguard and titled accessibility overlay", 20_000L) {
                keyguardManager.isKeyguardLocked && findOverlayWindow() != null
            }
            assertTrue("The emulator keyguard must be secure", keyguardManager.isKeyguardSecure)
            waitVisibleText("Vergrendeld bevestigd; je vergrendeling blijft actief.")
            record("ACTION: honest secure-lock confirmation visible in the overlay")
            waitVisibleText("LockChess")
            scrollToTop()
            assertPiece(6, 4, true, "e2 in the first locked rendering")
            assertPiece(4, 4, false, "e4 in the first locked rendering")
            capture("01-just-locked")
            Thread.sleep(5_000L)
            assertTrue("Keyguard did not remain locked for five seconds", keyguardManager.isKeyguardLocked)
            capture("02-after-5s")
            record("ACTION: overlay visible immediately and after five seconds")

            scrollToTop()
            waitVisibleText("LockChess")
            assertPiece(6, 4, true, "e2 before the locked move")
            assertPiece(4, 4, false, "e4 before the locked move")
            tapCell(6, 4)
            tapCell(4, 4)
            scrollToTop()
            waitVisibleText("Zet gespeeld: e4")
            waitSan("e4")
            assertPiece(3, 3, true, "e4 after automatic black flip")
            assertPiece(1, 3, false, "old e2 after automatic black flip")
            capture("04-after-locked-move")
            record("ACTION: legal e4 touch move and SAN verified above the locked keyguard")
            record("ACTION COMPLETE")
        } catch (error: Throwable) {
            record("ACTION FAILED: ${error.message}")
            File(outputDir, "failure.txt").writeText(error.stackTraceToString(), Charsets.UTF_8)
            try {
                capture("99-failure")
            } catch (captureError: Throwable) {
                File(outputDir, "99-capture-error.txt").writeText(
                    captureError.stackTraceToString(), Charsets.UTF_8
                )
            }
            throw error
        } finally {
            val names = outputDir.listFiles()
                ?.map { it.name }
                ?.filter { it != "manifest.txt" }
                ?.sorted()
                .orEmpty()
            File(outputDir, "manifest.txt").writeText(
                names.joinToString(separator = "\n", postfix = if (names.isEmpty()) "" else "\n"),
                Charsets.UTF_8
            )
        }
    }

    private fun rebindAccessibilityServiceAfterInstrumentationStart() {
        // `am instrument` force-stops the target package before this test runs.
        // That also unbinds its enabled accessibility service. Reapply the existing
        // secure setting now, without changing the production service or its preferences.
        val original = shell("settings get secure enabled_accessibility_services").trim()
        check(original != "null" && original.matches(Regex("[A-Za-z0-9_./:-]+"))) {
            "Unexpected enabled_accessibility_services value"
        }
        check(original.split(":").any { it == SERVICE || it == SERVICE_SHORT }) {
            "LockChess is absent from enabled_accessibility_services"
        }
        val evidence = StringBuilder()
            .append("before=").append(original).append('\n')
            .append("command: settings put secure enabled_accessibility_services ''\n")
        shell("settings put secure enabled_accessibility_services ''")
        Thread.sleep(750L)
        evidence.append("command: settings put secure enabled_accessibility_services ")
            .append(original).append('\n')
        shell("settings put secure enabled_accessibility_services $original")
        var lastDump = ""
        try {
            waitUntil("LockChess accessibility service rebind", 20_000L) {
                lastDump = shell("dumpsys accessibility")
                lastDump.contains("Bound services:{Service[label=LockChess-overlay")
            }
        } finally {
            evidence.append("last dumpsys accessibility:\n").append(lastDump)
            File(outputDir, "accessibility-rebind.txt").writeText(
                evidence.toString(), Charsets.UTF_8
            )
        }
    }

    private fun record(value: String) {
        actionResults.append(value).append('\n')
        File(outputDir, "instrumentation-results.txt").writeText(
            actionResults.toString(), Charsets.UTF_8
        )
    }

    private fun readDisplaySize() {
        val output = shell("wm size")
        val matches = Regex("(\\d+)x(\\d+)").findAll(output).toList()
        check(matches.isNotEmpty()) { "Could not parse wm size: $output" }
        displayWidth = matches.last().groupValues[1].toInt()
        displayHeight = matches.last().groupValues[2].toInt()
    }

    private fun shell(command: String): String {
        val descriptor = automation.executeShellCommand(command)
        return descriptor.use {
            FileInputStream(it.fileDescriptor).bufferedReader().use { reader -> reader.readText() }
        }
    }

    private fun screenshot(label: String) {
        val descriptor = automation.executeShellCommand("screencap -p")
        val bytes = descriptor.use { FileInputStream(it.fileDescriptor).use { input -> input.readBytes() } }
        val pngSignature = byteArrayOf(
            0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
        )
        check(bytes.size > 1_000 && bytes.copyOfRange(0, 8).contentEquals(pngSignature)) {
            "screencap did not return a PNG for $label"
        }
        File(outputDir, "$label.png").writeBytes(bytes)
    }

    private fun capture(label: String) {
        val commands = linkedMapOf(
            "power" to "dumpsys power",
            "display" to "dumpsys display",
            "window" to "dumpsys window",
            "window-policy" to "dumpsys window policy",
            "activities" to "dumpsys activity activities",
            "accessibility" to "dumpsys accessibility",
            "surfaceflinger" to "dumpsys SurfaceFlinger --list"
        )
        for ((name, command) in commands) {
            File(outputDir, "$label-$name.txt").writeText(shell(command), Charsets.UTF_8)
        }
        screenshot(label)
        dumpInteractiveWindows(label)
    }

    private fun dumpInteractiveWindows(label: String) {
        val windows = automation.windows
        val windowLines = StringBuilder()
        val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<hierarchy rotation=\"0\">\n")
        windows.forEachIndexed { index, window ->
            val root = window.root
            val nodes = root?.let(::flatten).orEmpty()
            val packageName = nodes.firstNotNullOfOrNull { it.packageName?.toString() } ?: ""
            val title = window.title?.toString() ?: ""
            windowLines.append(
                "window[$index] id=${window.id} type=${window.type} layer=${window.layer} " +
                    "title=${quote(title)} package=${quote(packageName)} root=${root != null} nodes=${nodes.size}\n"
            )
            xml.append(
                "<window index=\"$index\" id=\"${window.id}\" type=\"${window.type}\" " +
                    "layer=\"${window.layer}\" title=\"${xmlEscape(title)}\" package=\"${xmlEscape(packageName)}\">\n"
            )
            root?.let { dumpNode(it, xml, 0) }
            xml.append("</window>\n")
        }
        xml.append("</hierarchy>\n")
        File(outputDir, "$label-windows.txt").writeText(windowLines.toString(), Charsets.UTF_8)
        File(outputDir, "$label.xml").writeText(xml.toString(), Charsets.UTF_8)
    }

    private fun dumpNode(node: AccessibilityNodeInfo, xml: StringBuilder, index: Int) {
        val bounds = bounds(node)
        xml.append("<node index=\"$index\"")
            .append(" text=\"${xmlEscape(node.text?.toString().orEmpty())}\"")
            .append(" resource-id=\"${xmlEscape(node.viewIdResourceName.orEmpty())}\"")
            .append(" class=\"${xmlEscape(node.className?.toString().orEmpty())}\"")
            .append(" package=\"${xmlEscape(node.packageName?.toString().orEmpty())}\"")
            .append(" content-desc=\"${xmlEscape(node.contentDescription?.toString().orEmpty())}\"")
            .append(" clickable=\"${node.isClickable}\"")
            .append(" enabled=\"${node.isEnabled}\"")
            .append(" focusable=\"${node.isFocusable}\"")
            .append(" scrollable=\"${node.isScrollable}\"")
            .append(" visible=\"${node.isVisibleToUser}\"")
            .append(
                " bounds=\"[${bounds.left},${bounds.top}][${bounds.right},${bounds.bottom}]\""
            )
        if (node.childCount == 0) {
            xml.append("/>\n")
            return
        }
        xml.append(">\n")
        for (childIndex in 0 until node.childCount) {
            node.getChild(childIndex)?.let { dumpNode(it, xml, childIndex) }
        }
        xml.append("</node>\n")
    }

    private fun flatten(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun visit(node: AccessibilityNodeInfo) {
            result.add(node)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(::visit)
            }
        }
        visit(root)
        return result
    }

    private fun windowBelongsToApp(window: AccessibilityWindowInfo): Boolean {
        val root = window.root ?: return false
        return flatten(root).any { it.packageName?.toString() == PACKAGE }
    }

    private fun overlayWindows(): List<AccessibilityWindowInfo> = automation.windows.filter { window ->
        window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY && windowBelongsToApp(window)
    }

    private fun findOverlayWindow(): AccessibilityWindowInfo? = overlayWindows().firstOrNull { window ->
        window.title?.toString() == OVERLAY_TITLE && window.root != null
    }

    private fun assertNoOverlay() {
        check(overlayWindows().isEmpty()) { "An accessibility overlay existed before the explicit lock action" }
    }

    private fun appRoot(overlayOnly: Boolean = false): AccessibilityNodeInfo {
        if (overlayOnly || findOverlayWindow() != null) {
            return findOverlayWindow()?.root
                ?: throw AssertionError("The titled LockChess accessibility overlay has no root node")
        }
        val activity = automation.windows.firstOrNull { window ->
            window.type == AccessibilityWindowInfo.TYPE_APPLICATION && windowBelongsToApp(window)
        }
        return activity?.root
            ?: throw AssertionError("No interactive LockChess Activity or overlay root was found")
    }

    private fun waitUntil(description: String, timeoutMillis: Long = 15_000L, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                if (condition()) return
            } catch (error: RuntimeException) {
                lastError = error
            } catch (error: AssertionError) {
                lastError = error
            }
            Thread.sleep(200L)
        }
        throw AssertionError("Timed out waiting for $description${lastError?.let { ": ${it.message}" } ?: ""}")
    }

    private fun waitVisibleText(text: String) {
        waitUntil("visible text ${quote(text)}") {
            flatten(appRoot()).any { node ->
                val matches = node.text?.toString() == text || node.contentDescription?.toString() == text
                matches && node.isVisibleToUser && visibleBounds(node) != null
            }
        }
    }

    private fun waitSan(move: String) {
        val movePattern = Regex("(?<![A-Za-z0-9])" + Regex.escape(move) + "(?![A-Za-z0-9])")
        waitUntil("visible SAN $move") {
            flatten(appRoot(overlayOnly = true)).any { node ->
                val value = node.text?.toString().orEmpty()
                Regex("^\\d+\\.").containsMatchIn(value) && movePattern.containsMatchIn(value) &&
                    node.isVisibleToUser && visibleBounds(node) != null
            }
        }
    }

    private fun clickText(text: String) {
        scrollToTop()
        repeat(12) {
            val matches = flatten(appRoot()).filter { node ->
                node.text?.toString() == text || node.contentDescription?.toString() == text
            }
            for (node in matches) {
                var current: AccessibilityNodeInfo? = node
                while (current != null) {
                    if (current.isClickable && current.isEnabled && current.isVisibleToUser) {
                        val visible = visibleBounds(current)
                        if (visible != null && visible.width >= 24 && visible.height >= 24) {
                            tap(visible.centerX(), visible.centerY())
                            Thread.sleep(800L)
                            return
                        }
                    }
                    current = current.parent
                }
            }
            swipeUp()
        }
        dumpInteractiveWindows("click-failure")
        throw AssertionError("Could not click visible control: $text")
    }

    private fun scrollToTop() {
        repeat(4) { swipeDown() }
    }

    private fun swipeUp() {
        swipe(displayWidth / 2, (displayHeight * 0.78).toInt(), displayWidth / 2, (displayHeight * 0.25).toInt())
    }

    private fun swipeDown() {
        swipe(displayWidth / 2, (displayHeight * 0.25).toInt(), displayWidth / 2, (displayHeight * 0.78).toInt())
    }

    private fun swipe(startX: Int, startY: Int, endX: Int, endY: Int) {
        val downTime = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, startX.toFloat(), startY.toFloat(), 0))
        for (step in 1..8) {
            val eventTime = downTime + step * 20L
            val fraction = step / 8f
            val x = startX + (endX - startX) * fraction
            val y = startY + (endY - startY) * fraction
            inject(MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_MOVE, x, y, 0))
            Thread.sleep(16L)
        }
        val upTime = downTime + 180L
        inject(MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, endX.toFloat(), endY.toFloat(), 0))
        Thread.sleep(250L)
    }

    private fun tap(x: Int, y: Int) {
        check(x in 0 until displayWidth && y in 0 until displayHeight) {
            "Tap outside display: ($x,$y) for ${displayWidth}x$displayHeight"
        }
        val downTime = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x.toFloat(), y.toFloat(), 0))
        Thread.sleep(60L)
        inject(MotionEvent.obtain(downTime, downTime + 60L, MotionEvent.ACTION_UP, x.toFloat(), y.toFloat(), 0))
        Thread.sleep(120L)
    }

    private fun inject(event: MotionEvent) {
        try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            check(automation.injectInputEvent(event, true)) { "System rejected an injected MotionEvent" }
        } finally {
            event.recycle()
        }
    }

    private fun tapCell(row: Int, column: Int) {
        var grid = boardGrid(flatten(appRoot(overlayOnly = true)))
        var cell = grid[row * 8 + column]
        if (cell.centerX() !in 0 until displayWidth || cell.centerY() !in 0 until displayHeight) {
            scrollToTop()
            grid = boardGrid(flatten(appRoot(overlayOnly = true)))
            cell = grid[row * 8 + column]
        }
        tap(cell.centerX(), cell.centerY())
        Thread.sleep(700L)
    }

    private fun assertPiece(row: Int, column: Int, expected: Boolean, description: String) {
        val nodes = flatten(appRoot(overlayOnly = keyguardManager.isKeyguardLocked))
        val grid = boardGrid(nodes)
        val cell = grid[row * 8 + column]
        val found = nodes.filter { node ->
            val value = node.text?.toString().orEmpty()
            if (value.none { it in PIECES } || !node.isVisibleToUser) return@filter false
            val box = bounds(node)
            val x = box.centerX()
            val y = box.centerY()
            x in cell.left..cell.right && y in cell.top..cell.bottom
        }.map { it.text?.toString().orEmpty() }
        if (expected) {
            check(found.isNotEmpty()) { "Expected a chess piece at $description, cell (${row},${column})" }
        } else {
            check(found.isEmpty()) { "Expected an empty cell at $description, found $found" }
        }
    }

    private fun boardGrid(nodes: List<AccessibilityNodeInfo>): List<Bounds> {
        val candidates = LinkedHashMap<Bounds, AccessibilityNodeInfo>()
        for (node in nodes) {
            if (!node.isClickable || !node.isEnabled || !node.isVisibleToUser) continue
            val box = bounds(node)
            if (box.width !in 40..250 || box.height !in 40..250) continue
            if (kotlin.math.abs(box.width - box.height) > 24) continue
            if (visibleBounds(node) == null) continue
            candidates[box] = node
        }
        val byOrigin = candidates.keys.associateBy { it.left to it.top }
        val xs = candidates.keys.groupingBy { it.left }.eachCount()
            .filterValues { it >= 8 }.keys.sorted()
        val ys = candidates.keys.groupingBy { it.top }.eachCount()
            .filterValues { it >= 8 }.keys.sorted()
        for (xChoice in combinations(xs, 8)) {
            for (yChoice in combinations(ys, 8)) {
                if (xChoice.all { x -> yChoice.all { y -> (x to y) in byOrigin } }) {
                    return yChoice.flatMap { y -> xChoice.map { x -> byOrigin.getValue(x to y) } }
                }
            }
        }
        val summary = candidates.entries.take(100).joinToString("\n") { (box, node) ->
            "$box text=${quote(node.text?.toString().orEmpty())}"
        }
        File(outputDir, "board-candidates.txt").writeText(summary, Charsets.UTF_8)
        throw AssertionError("Could not identify the 8x8 clickable chess board; candidates: $summary")
    }

    private fun combinations(values: List<Int>, choose: Int): List<List<Int>> {
        val result = mutableListOf<List<Int>>()
        fun visit(start: Int, current: MutableList<Int>) {
            if (current.size == choose) {
                result.add(current.toList())
                return
            }
            if (current.size + values.size - start < choose) return
            for (index in start until values.size) {
                current.add(values[index])
                visit(index + 1, current)
                current.removeAt(current.lastIndex)
            }
        }
        visit(0, mutableListOf())
        return result
    }

    private fun bounds(node: AccessibilityNodeInfo): Bounds {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return Bounds(rect.left, rect.top, rect.right, rect.bottom)
    }

    private fun visibleBounds(node: AccessibilityNodeInfo): Bounds? {
        var result = bounds(node)
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            result = result.intersect(bounds(current)) ?: return null
            current = current.parent
        }
        return result.intersect(Bounds(0, 0, displayWidth, displayHeight))
    }

    private data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        fun centerX(): Int = (left + right) / 2
        fun centerY(): Int = (top + bottom) / 2
        fun intersect(other: Bounds): Bounds? {
            val value = Bounds(
                maxOf(left, other.left), maxOf(top, other.top),
                minOf(right, other.right), minOf(bottom, other.bottom)
            )
            return if (value.width > 0 && value.height > 0) value else null
        }
    }

    private fun quote(value: String): String = "\"" + value.replace("\"", "\\\"") + "\""

    private fun xmlEscape(value: String): String = buildString {
        for (character in value) {
            when (character) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n' -> append("&#10;")
                '\r' -> append("&#13;")
                '\t' -> append("&#9;")
                else -> append(character)
            }
        }
    }

    companion object {
        private const val PACKAGE = "org.uijl.lockchess"
        private const val SERVICE = "org.uijl.lockchess/org.uijl.lockchess.overlay.LockChessOverlayService"
        private const val SERVICE_SHORT = "org.uijl.lockchess/.overlay.LockChessOverlayService"
        private const val OVERLAY_TITLE = "LockChess overlay"
        private const val PIECES = "♙♘♗♖♕♔♟♞♝♜♛♚"
    }
}
