package com.drift.stream.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

private val pushedTestRoute = Route.TopLevel(Destination.SETTINGS)

class NavigatorTest {
    @Test
    fun NV1_start_isHome() {
        val nav = Navigator()
        assertEquals(Route.TopLevel(Destination.HOME), nav.current)
        assertEquals(listOf(Route.TopLevel(Destination.HOME)), nav.stack.value)
    }

    @Test
    fun NV2_navigateTop_replacesStack_andSameDestinationDoesNothing() {
        val nav = Navigator()
        val initialList = nav.stack.value
        nav.navigateTop(Destination.HOME)
        assertSame(initialList, nav.stack.value)

        nav.push(pushedTestRoute)
        assertEquals(2, nav.stack.value.size)

        nav.navigateTop(Destination.DISCOVER)
        assertEquals(listOf(Route.TopLevel(Destination.DISCOVER)), nav.stack.value)
        assertEquals(Route.TopLevel(Destination.DISCOVER), nav.current)

        val discoverList = nav.stack.value
        nav.navigateTop(Destination.DISCOVER)
        assertSame(discoverList, nav.stack.value)
        assertNotSame(initialList, discoverList)
    }

    @Test
    fun NV3_pushThenPop_returnsToPreviousRoute() {
        val nav = Navigator()
        nav.push(pushedTestRoute)
        assertEquals(pushedTestRoute, nav.current)

        val popped = nav.pop()
        assertTrue(popped)
        assertEquals(Route.TopLevel(Destination.HOME), nav.current)
        assertEquals(1, nav.stack.value.size)
    }

    @Test
    fun NV4_pop_atRoot_returnsFalse() {
        val nav = Navigator()
        assertFalse(nav.pop())
        assertEquals(Route.TopLevel(Destination.HOME), nav.current)
        assertEquals(1, nav.stack.value.size)
    }

    @Test
    fun NV5_pushDetail_tracksDetailRouteOnStack() {
        val nav = Navigator()
        val detail = Route.Detail(type = "movie", id = "tt0111161", name = "The Shawshank Redemption")
        nav.push(detail)

        assertEquals(detail, nav.current)
        assertEquals(listOf(Route.TopLevel(Destination.HOME), detail), nav.stack.value)
    }

    @Test
    fun NV6_popFromDetail_returnsToHome() {
        val nav = Navigator()
        nav.push(Route.Detail(type = "series", id = "tt0944947", name = "Game of Thrones"))

        assertTrue(nav.pop())
        assertEquals(Route.TopLevel(Destination.HOME), nav.current)
        assertEquals(1, nav.stack.value.size)
    }

    @Test
    fun NV7_navigateTopFromDetail_replacesStackWithTargetTopLevel() {
        val nav = Navigator()
        nav.push(Route.Detail(type = "movie", id = "tt1375666", name = "Inception"))

        nav.navigateTop(Destination.HOME)
        assertEquals(listOf(Route.TopLevel(Destination.HOME)), nav.stack.value)
        assertEquals(Route.TopLevel(Destination.HOME), nav.current)
    }
}
