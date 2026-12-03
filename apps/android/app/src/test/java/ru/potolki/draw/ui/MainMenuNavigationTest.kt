package ru.potolki.draw.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainMenuNavigationTest {
    @Test fun menuIsHiddenOnlyOnDrawingScreen() {
        assertFalse(showMainMenu(Route.CeilingRoute("order", "ceiling")))
        assertTrue(showMainMenu(Route.Orders()))
        assertTrue(showMainMenu(Route.OrderRoute("order")))
        assertTrue(showMainMenu(Route.Clients))
        assertTrue(showMainMenu(Route.Materials))
        assertTrue(showMainMenu(Route.Exchange))
        assertTrue(showMainMenu(Route.Settings))
    }
}
