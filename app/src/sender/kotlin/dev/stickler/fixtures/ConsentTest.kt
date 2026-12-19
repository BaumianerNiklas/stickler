package dev.stickler.fixtures

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import dev.stickler.stickler
import org.junit.Assert.*
import org.junit.Test

// Opt-in UI check. The sender supplies a real content grant. Never launch WhatsApp.
class ConsentTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext.stickler

    private fun find(label: String, clickable: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 10000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = runner.uiAutomation.rootInActiveWindow
            if (root?.packageName == app.packageName) {
                fun locate(view: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                    if (view.text?.toString() == label) return view
                    for (i in 0 until view.childCount) {
                        val child = view.getChild(i) ?: continue
                        locate(child)?.let {
                            return it
                        }
                    }
                    return null
                }
                val node = locate(root)
                if (node != null) {
                    if (!clickable) return node
                    var button: AccessibilityNodeInfo? = node
                    while (button != null) {
                        if (button.isClickable && button.isEnabled) return button
                        button = button.parent
                    }
                }
            }
            SystemClock.sleep(80)
        }
        error("Missing control: $label")
    }

    private fun click(label: String) {
        check(find(label, true).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    @Test
    fun cancelThenSaveDraft() {
        check(app.packageName.endsWith(".checks") && app.packs.all().isEmpty())
        try {
            app.startActivity(
                Intent()
                    .setClassName(
                        runner.context.packageName,
                        "dev.stickler.fixtures.SenderActivity",
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            click("Add to WhatsApp")
            find("WhatsApp needs 3 stickers")
            click("Cancel")
            find("Save in Stickler only")
            assertTrue(app.packs.all().isEmpty())
            click("Save in Stickler only")
            find("Saved to Stickler")
            val pack = app.packs.all().single()
            assertFalse(pack.published)
            assertEquals(1, pack.personal.size)
            assertFalse(app.packs.file(pack.id, "temporary0.webp").exists())
            click("Done")
        } finally {
            app.packs.reconcile(app.packs.all(), emptyList())
        }
    }
}
