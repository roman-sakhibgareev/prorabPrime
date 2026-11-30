package ru.prorabprime.domain.model

/** Zoom and alignment within a cover frame. Bias ranges from the start (-1) to the end (1). */
data class CoverCrop(
    val zoom: Float = 1f,
    val horizontalBias: Float = 0f,
    val verticalBias: Float = 0f,
) {
    init {
        require(zoom in 1f..MAX_ZOOM && horizontalBias in -1f..1f && verticalBias in -1f..1f)
    }

    companion object {
        const val MAX_ZOOM = 4f
    }
}
