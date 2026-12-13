package com.drift.stream.presentation.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Destination {
    HOME,
    DISCOVER,
    LIBRARY,
    DOWNLOADS,
    ADDONS,
    SETTINGS,
}

sealed interface Route {
    data class TopLevel(
        val destination: Destination,
    ) : Route

    data class Detail(
        val type: String,
        val id: String,
        val name: String,
    ) : Route
}

class Navigator(
    start: Route = Route.TopLevel(Destination.HOME),
) {
    private val backStack = MutableStateFlow(listOf(start))
    val stack: StateFlow<List<Route>> = backStack.asStateFlow()

    val current: Route
        get() = backStack.value.last()

    fun navigateTop(destination: Destination) {
        val target = Route.TopLevel(destination)
        val existing = backStack.value
        if (existing.size == 1 && existing.first() == target) {
            return
        }
        backStack.value = listOf(target)
    }

    fun push(route: Route) {
        backStack.value = backStack.value + route
    }

    fun pop(): Boolean {
        val existing = backStack.value
        return if (existing.size <= 1) {
            false
        } else {
            backStack.value = existing.dropLast(1)
            true
        }
    }
}
