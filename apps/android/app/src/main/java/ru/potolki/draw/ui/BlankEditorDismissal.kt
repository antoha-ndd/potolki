package ru.potolki.draw.ui

internal fun shouldDismissEditorOnBlank(panelOpen: Boolean, selecting: Boolean): Boolean = panelOpen && !selecting
