// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

fun selectedFullScreenOverlayActionIds(actionIds: Set<String>): Set<String> {
    return filteredFullScreenOverlayActionIds(actionIds).toSet() + ConfigurableAction.requiredFullScreenOverlayActionIds
}

fun orderedSelectedFullScreenOverlayActions(
    selectedIds: Set<String>,
    actionOrder: List<String>,
): List<ConfigurableAction> {
    return orderedSelectedActions(
        selectedFullScreenOverlayActionIds(selectedIds),
        orderedFullScreenOverlayActionIds(actionOrder),
    )
}

fun orderedFullScreenOverlayActions(actionOrder: List<String>): List<ConfigurableAction> {
    return orderedFullScreenOverlayActionIds(actionOrder).map(ConfigurableAction::fromId)
}

fun orderedFullScreenOverlayActionIds(actionOrder: List<String>): List<String> {
    return orderedActionIds(actionOrder, fullScreenOverlayActionIdSet, ConfigurableAction.defaultFullScreenOverlayOrder)
        .ensureRequiredFullScreenActionsFirst()
}

fun selectedShortcutBarActionIds(actionIds: Set<String>): Set<String> {
    return filteredShortcutBarActionIds(actionIds).toSet()
}

fun orderedSelectedShortcutBarActions(
    selectedIds: Set<String>,
    actionOrder: List<String>,
): List<ConfigurableAction> {
    return orderedSelectedActions(selectedShortcutBarActionIds(selectedIds), orderedShortcutBarActionIds(actionOrder))
}

fun orderedShortcutBarActions(actionOrder: List<String>): List<ConfigurableAction> {
    return orderedShortcutBarActionIds(actionOrder).map(ConfigurableAction::fromId)
}

fun orderedShortcutBarActionIds(actionOrder: List<String>): List<String> {
    return orderedActionIds(actionOrder, shortcutBarActionIdSet, ConfigurableAction.defaultShortcutBarOrder)
}

fun filteredShortcutBarActionIds(actionIds: Iterable<String>): List<String> {
    return actionIds.filter { shortcutBarActionIdSet.contains(it) }
}

fun selectedReaderMenuQuickActionIds(actionIds: Set<String>): Set<String> {
    return filteredReaderMenuQuickActionIds(actionIds).toSet()
}

fun orderedSelectedReaderMenuQuickActions(
    selectedIds: Set<String>,
    actionOrder: List<String>,
): List<ConfigurableAction> {
    return orderedSelectedActions(
        selectedReaderMenuQuickActionIds(selectedIds),
        orderedReaderMenuQuickActionIds(actionOrder),
    )
}

fun orderedReaderMenuQuickActions(actionOrder: List<String>): List<ConfigurableAction> {
    return orderedReaderMenuQuickActionIds(actionOrder).map(ConfigurableAction::fromId)
}

fun orderedReaderMenuQuickActionIds(actionOrder: List<String>): List<String> {
    return orderedActionIds(actionOrder, readerMenuQuickActionIdSet, ConfigurableAction.defaultReaderMenuQuickOrder)
}

fun filteredReaderMenuQuickActionIds(actionIds: Iterable<String>): List<String> {
    return actionIds.filter { readerMenuQuickActionIdSet.contains(it) }
}

private fun orderedSelectedActions(visibleIds: Set<String>, orderedIds: List<String>): List<ConfigurableAction> {
    return orderedIds
        .filter { visibleIds.contains(it) }
        .map(ConfigurableAction::fromId)
}

private fun orderedActionIds(
    actionOrder: List<String>,
    allowedIds: Set<String>,
    defaultOrder: List<ConfigurableAction>,
): List<String> {
    return (actionOrder + defaultOrder.map { it.id })
        .distinct()
        .filter { allowedIds.contains(it) }
}

private fun filteredFullScreenOverlayActionIds(actionIds: Iterable<String>): List<String> {
    return actionIds.filter { fullScreenOverlayActionIdSet.contains(it) }
}

private fun List<String>.ensureRequiredFullScreenActionsFirst(): List<String> {
    return ConfigurableAction.requiredFullScreenOverlayActionIds.toList() + filterNot {
        ConfigurableAction.requiredFullScreenOverlayActionIds.contains(it)
    }
}

private val fullScreenOverlayActionIdSet: Set<String>
    get() = (listOf(ConfigurableAction.EXIT_FULLSCREEN) + ConfigurableAction.fullScreenOverlayActions)
        .map { it.id }
        .toSet()

private val shortcutBarActionIdSet: Set<String>
    get() = ConfigurableAction.shortcutBarActions.map { it.id }.toSet()

private val readerMenuQuickActionIdSet: Set<String>
    get() = ConfigurableAction.readerMenuQuickActions.map { it.id }.toSet()
