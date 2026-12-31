package com.folio.core.ui

data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float,
)

/**
 * Selects the highest refresh-rate display mode while preserving the current active
 * physical resolution (preventing unintended resolution switches on multi-resolution phones).
 */
fun selectBestRefreshRateMode(
    modes: List<DisplayModeCandidate>,
    currentWidth: Int,
    currentHeight: Int,
): DisplayModeCandidate? {
    if (modes.isEmpty()) return null
    val sameResolution = modes.filter {
        it.physicalWidth == currentWidth && it.physicalHeight == currentHeight
    }
    val pool = sameResolution.ifEmpty { modes }
    return pool.maxByOrNull { it.refreshRate }
}
