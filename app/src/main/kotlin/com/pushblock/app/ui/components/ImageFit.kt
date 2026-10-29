package com.pushblock.app.ui.components

/** Transformation image -> vue pour un affichage "fit center" (même logique que PreviewView.FIT_CENTER). */
data class ImageFit(val scale: Float, val offsetX: Float, val offsetY: Float) {
    fun mapX(x: Float) = offsetX + x * scale
    fun mapY(y: Float) = offsetY + y * scale

    companion object {
        fun fitCenter(viewW: Float, viewH: Float, imageW: Float, imageH: Float): ImageFit {
            if (imageW <= 0f || imageH <= 0f) return ImageFit(1f, 0f, 0f)
            val scale = minOf(viewW / imageW, viewH / imageH)
            return ImageFit(scale, (viewW - imageW * scale) / 2f, (viewH - imageH * scale) / 2f)
        }
    }
}
