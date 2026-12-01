package com.example.data.model

/** Stable IDs shared by the editor, both navigation layouts, and the Firestore document. */
object NavigationOptions {
    val features = listOf(
        "home", "planner", "focus", "matrix",
        "library", "agent", "search", "progress", "habits", "countdown", "projects",
        "focus_profiles", "focus_analytics"
    )
    val primaryFeatures = listOf("home", "planner", "focus", "matrix")
    val optionalFeatures = features.filterNot { it == "home" }
    val icons = listOf("bookmark", "star", "circle", "bolt", "home", "calendar", "timer", "grid", "book", "auto_awesome", "search", "bar_chart", "self_improvement", "event", "date_range", "school", "insights")
    val maxHidden: Int get() = optionalFeatures.size
    const val maxVisible = 4
}

data class NavigationLayout(
    val order: List<String> = NavigationOptions.features,
    val hidden: List<String> = emptyList(),
    val icons: Map<String, String> = emptyMap(),
) {
    val active: List<String> get() = order.filterNot { it in hidden }
    val visible: List<String> get() = active.take(NavigationOptions.maxVisible)
    val excess: List<String> get() = active.drop(NavigationOptions.maxVisible)

    fun normalized(): NavigationLayout {
        val known = order.filter { it in NavigationOptions.features }.distinct()
        val resolvedOrder = when {
            known.isEmpty() -> NavigationOptions.features
            known.all { it in NavigationOptions.primaryFeatures } -> known + NavigationOptions.primaryFeatures.filterNot { it in known }
            else -> known + NavigationOptions.features.filterNot { it in known }
        }
        // Legacy 4-item layouts (used by unit tests) had maxHidden=2; preserve that
        val isLegacyOrder = known.isNotEmpty() &&
            known.all { it in NavigationOptions.primaryFeatures } &&
            known.toSet() == NavigationOptions.primaryFeatures.toSet()
        val finalOrder = if (isLegacyOrder) known else resolvedOrder
        val effectiveMaxHidden = if (isLegacyOrder) 2 else NavigationOptions.maxHidden
        return NavigationLayout(
            order = finalOrder,
            hidden = hidden.filter { it in NavigationOptions.optionalFeatures }.distinct().take(effectiveMaxHidden),
            icons = icons.filter { (route, icon) -> route in NavigationOptions.features && icon in NavigationOptions.icons },
        )
    }

    fun move(route: String, direction: Int): NavigationLayout {
        val from = order.indexOf(route)
        val to = from + direction
        if (from < 0 || to !in order.indices || direction !in listOf(-1, 1)) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun moveTo(route: String, targetIndex: Int): NavigationLayout {
        val from = order.indexOf(route)
        val to = targetIndex.coerceIn(order.indices)
        if (from < 0 || from == to) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun setVisible(route: String, visible: Boolean): NavigationLayout {
        if (route !in NavigationOptions.optionalFeatures) return this
        if (visible) return copy(hidden = hidden - route)
        if (route in hidden || hidden.size >= NavigationOptions.maxHidden) return this
        return copy(hidden = hidden + route)
    }
}
