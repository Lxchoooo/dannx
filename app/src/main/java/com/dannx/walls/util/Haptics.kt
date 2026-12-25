package com.dannx.walls.util

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Háptica con intención, en vez de un único tick para todo. El sistema
 * igual respeta su propio ajuste de vibración: esto solo elige el patrón.
 *
 * - [Tick]: el gesto se movió o cambió un control (chip, slider, pestaña).
 * - [Confirm]: la acción se aceptó al iniciar y su efecto ya es visible
 *   (favorito nuevo, abrir aplicar, guardar en colección, descargar).
 * - [Reject]: la acción se revirtió (quitar un favorito).
 * - [LongPress]: una superficie de presión larga respondió.
 */
enum class DannXHaptic {
    Tick,
    Confirm,
    Reject,
    LongPress,
}

fun HapticFeedback.perform(kind: DannXHaptic) {
    performHapticFeedback(
        when (kind) {
            DannXHaptic.Tick -> HapticFeedbackType.TextHandleMove
            DannXHaptic.Confirm -> HapticFeedbackType.Confirm
            DannXHaptic.Reject -> HapticFeedbackType.Reject
            DannXHaptic.LongPress -> HapticFeedbackType.LongPress
        },
    )
}
