package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface TelehostRoute {
    @Serializable data object Onboarding : TelehostRoute
    @Serializable data object Auth : TelehostRoute
    @Serializable data object ProfileSetup : TelehostRoute
    @Serializable data object Dashboard : TelehostRoute
    @Serializable data object MyBots : TelehostRoute
    @Serializable data object UploadBot : TelehostRoute
    @Serializable data class DependencyConfig(
        val botId: String,
        val runtime: String,
        val detectedDepsCsv: String,
        val hasManifest: Boolean,
    ) : TelehostRoute
    @Serializable data class BotDetails(val botId: String) : TelehostRoute
    @Serializable data class BotConfiguration(val botId: String) : TelehostRoute
    @Serializable data class LiveTerminal(val botId: String, val botName: String) : TelehostRoute
    @Serializable data object Monitoring : TelehostRoute
    @Serializable data object BackgroundHosting : TelehostRoute
    @Serializable data object DeveloperInfo : TelehostRoute
    @Serializable data object FeedbackSupport : TelehostRoute
    @Serializable data object Profile : TelehostRoute
    @Serializable data object SubscriptionPlans : TelehostRoute
    @Serializable data object Notifications : TelehostRoute
    @Serializable data object Settings : TelehostRoute
    @Serializable data object PrivacyPolicy : TelehostRoute
    @Serializable data object TermsConditions : TelehostRoute
    @Serializable data object AdminPanel : TelehostRoute
}
