package ru.potolki.draw

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.test.InstrumentationTestCase
import android.view.accessibility.AccessibilityNodeInfo
import ru.potolki.draw.document.DrawingStore
import ru.potolki.draw.document.OrderNumberFormat

@Suppress("DEPRECATION")
class OrderNavigationTest : InstrumentationTestCase() {
    fun testNewOrderOpensOrderData() = onOrdersScreen {
        val button = generateSequence(node("Новый заказ")) { it.parent }.first { it.isClickable }
        assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
        assertTrue(generateSequence(node("Данные заказа")) { it.parent }.any { it.isSelected })
    }

    fun testPhotosAreBelowSettingsInMainMenu() = onOrdersScreen {
        val settings = Rect().also { node("Настройки").getBoundsInScreen(it) }
        val photos = Rect().also { node("Фото").getBoundsInScreen(it) }
        assertTrue("Пункт «Фото» должен быть ниже настроек", photos.top >= settings.bottom)
    }

    private fun onOrdersScreen(test: () -> Unit) {
        val context = instrumentation.targetContext
        val store = DrawingStore(context)
        store.loadProject()
        assertTrue(store.configureOrderNumberFormat(OrderNumberFormat(tabletCode = "77")))
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.waitForIdleSync()
            node("Новый заказ")
            test()
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun node(label: String): AccessibilityNodeInfo {
        val automation = instrumentation.uiAutomation
        fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isVisibleToUser && (node.text?.toString() == label || node.contentDescription?.toString() == label)) return node
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(::find)?.let { return it }
            }
            return null
        }
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            automation.rootInActiveWindow?.let(::find)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("Элемент «$label» отсутствует на экране")
    }
}
