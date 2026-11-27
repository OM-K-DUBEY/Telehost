package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OnboardingViewModel(
    private val prefs: SessionPreferences,
) : ViewModel() {

    val onboardingAccepted: StateFlow<Boolean> = prefs.onboardingAcceptedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true,
    )

    val themePreference: StateFlow<ThemePreference> = prefs.themePreferenceFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ThemePreference.DARK,
    )

    fun acceptOnboarding() {
        viewModelScope.launch { prefs.setOnboardingAccepted(true) }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { prefs.setThemePreference(theme) }
    }
}
