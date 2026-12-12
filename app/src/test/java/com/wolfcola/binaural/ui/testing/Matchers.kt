package com.wolfcola.binaural.ui.testing

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable

/** A clickable whose accessibility click label is [label] (e.g. "Edit Carrier", "Choose a preset"). */
fun hasClickLabel(label: String) = SemanticsMatcher("onClick label = '$label'") {
    it.config.getOrNull(SemanticsActions.OnClick)?.label == label
}

fun hasStateDescription(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

/** A chip or segmented button: selectable, labelled [label]. */
fun selectable(label: String) = hasText(label) and isSelectable()
