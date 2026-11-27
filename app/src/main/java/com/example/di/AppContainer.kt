package com.example.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.R
import com.example.data.local.SessionPreferences
import com.example.data.repository.TelehostFirestoreRepository
import com.example.service.LocalHostingStateHolder
import com.example.service.LocalJsBotEngine
import com.example.ui.viewmodel.AuthAndDashboardViewModel
import com.example.ui.viewmodel.BotsAndTerminalViewModel
import com.example.ui.viewmodel.CommunityAndAdminViewModel
import com.example.ui.viewmodel.OnboardingViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val sessionPreferences = SessionPreferences(appContext)
    val localHostingStateHolder = LocalHostingStateHolder()
    val localJsBotEngine = LocalJsBotEngine()

    val firestoreDb: FirebaseFirestore by lazy {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }

    val repository: TelehostFirestoreRepository by lazy {
        TelehostFirestoreRepository(
            db = firestoreDb,
            context = appContext,
            auth = Firebase.auth,
        )
    }

    val onboardingViewModelFactory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(OnboardingViewModel::class.java)) {
                return OnboardingViewModel(sessionPreferences) as T
            }
            throw IllegalArgumentException("Unknown pre-auth ViewModel class: ${modelClass.name}")
        }
    }

    fun authenticatedViewModelFactory(currentUserId: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(AuthAndDashboardViewModel::class.java) ->
                        AuthAndDashboardViewModel(repository, sessionPreferences, currentUserId) as T
                    modelClass.isAssignableFrom(BotsAndTerminalViewModel::class.java) ->
                        BotsAndTerminalViewModel(repository, localHostingStateHolder, sessionPreferences, currentUserId) as T
                    modelClass.isAssignableFrom(CommunityAndAdminViewModel::class.java) ->
                        CommunityAndAdminViewModel(repository, currentUserId) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
}
