package com.counter.game.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.counter.game.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(container: AppContainer) : ViewModel() {
    val pausedGame = container.database.gameDao().observeLatestPaused()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
