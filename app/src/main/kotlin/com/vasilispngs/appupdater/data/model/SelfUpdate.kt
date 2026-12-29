package com.vasilispngs.appupdater.data.model

sealed interface SelfUpdate {
    data object Idle : SelfUpdate
    data object Available : SelfUpdate
    data object Downloading : SelfUpdate
    data object Installing : SelfUpdate
    data object Failed : SelfUpdate
}
