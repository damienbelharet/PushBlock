package com.pushblock.app.block

/** Visibilité de l'écran de blocage (activité ou surcouche), lue par le service pour ne pas relancer en double. */
object BlockUiState {
    @Volatile var activityVisible = false
    @Volatile var overlayVisible = false

    fun isShown() = activityVisible || overlayVisible
}
