package me.baumian.stickler.fixtures

import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.LabActivity
import me.baumian.stickler.library.customPack
import me.baumian.stickler.media.still
import me.baumian.stickler.stickler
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
                    if (
                        view.text?.toString() == label ||
                            view.contentDescription?.toString() == label
                    )
                        return view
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
    fun libraryTabsAndSettings() {
        check(app.packageName.endsWith(".checks") && app.packs.all().isEmpty())
        try {
            val image =
                runner.context.assets.open("still.png").use { BitmapFactory.decodeStream(it) }
            val sticker = still(image)
            app.packs.append(customPack("Pets", false), listOf(sticker), false, localOnly = true)
            app.startActivity(
                Intent(app, LabActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            find("Add stickers", true)
            click("Pets")
            find("1/30 · Still")
            click("All")
            click("Settings")
            find("Appearance")
            click("Done")
            find("Add stickers", true)
        } finally {
            app.packs.reconcile(app.packs.all(), emptyList())
        }
    }

    @Test
    fun batchActionsAndTrimming() {
        check(app.packageName.endsWith(".checks"))
        app.startActivity(
            Intent()
                .setClassName(runner.context.packageName, "me.baumian.stickler.fixtures.SenderActivity")
                .putExtra("mode", "animations")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        find("New stickers")
        repeat(2) {
            val edit = android.graphics.Rect()
            val remove = android.graphics.Rect()
            find("Edit", true).getBoundsInScreen(edit)
            find("Remove", true).getBoundsInScreen(remove)
            assertEquals(edit.centerY(), remove.centerY())
            assertTrue(runner.uiAutomation.rootInActiveWindow
                .findAccessibilityNodeInfosByText("Trim video").isEmpty())
            click("Edit")
            click("Motion")
            find("Trim")
            click("Cancel")
            click("Remove")
        }
        find("New sticker")
        click("Cancel")
    }

    @Test
    fun cancelThenSaveDraft() {
        check(app.packageName.endsWith(".checks") && app.packs.all().isEmpty())
        try {
            app.startActivity(
                Intent()
                    .setClassName(
                        runner.context.packageName,
                        "me.baumian.stickler.fixtures.SenderActivity",
                    )
                    // A previous run may have left the sender underneath the preview.
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            find("New sticker")
            find("Edit", true)
            val dark =
                app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                    Configuration.UI_MODE_NIGHT_YES
            click(if (dark) "Light preview" else "Dark preview")
            click(if (dark) "Dark preview" else "Light preview")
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
