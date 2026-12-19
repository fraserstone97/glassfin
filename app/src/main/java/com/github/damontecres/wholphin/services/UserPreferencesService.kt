package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.hilt.DefaultCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Get the current user's [UserPreferences]
 */
@Singleton
class UserPreferencesService
    @Inject
    constructor(
        private val serverRepository: ServerRepository,
        private val preferencesDataStore: DataStore<AppPreferences>,
        @param:DefaultCoroutineScope private val scope: CoroutineScope,
    ) {
        /** The preferences together with the user they were read for. */
        private class ForUser(
            val userId: UUID?,
            val preferences: UserPreferences,
        )

        private val forUser: Flow<ForUser> =
            preferencesDataStore.data.combine(serverRepository.currentUserFlow) { appPrefs, user ->
                ForUser(user?.id, UserPreferences(appPrefs, user?.appPreferences))
            }

        val flow: Flow<UserPreferences> = forUser.map { it.preferences }

        // Kept up to date in the background, so reading the current preferences doesn't run the
        // user query again each time
        private val current: StateFlow<ForUser?> = forUser.stateIn(scope, SharingStarted.Eagerly, null)

        suspend fun getCurrent(): UserPreferences {
            val cached = current.value
            // Right after a user switch the cache may still hold the previous user's preferences
            if (cached == null || cached.userId != serverRepository.currentUser?.id) return flow.first()
            // The app's preferences come from memory, so a change written a moment ago is seen
            // even before the cache catches up
            val appPrefs = preferencesDataStore.data.first()
            return if (appPrefs === cached.preferences.appPreferences) {
                cached.preferences
            } else {
                UserPreferences(appPrefs, cached.preferences.userPreferences)
            }
        }

        /** Glassfin: changes the app's preferences, for settings the player's menus offer. */
        suspend fun updateAppPreferences(transform: (AppPreferences) -> AppPreferences) {
            preferencesDataStore.updateData(transform)
        }
    }
