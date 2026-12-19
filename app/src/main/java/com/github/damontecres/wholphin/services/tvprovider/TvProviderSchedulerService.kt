package com.github.damontecres.wholphin.services.tvprovider

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.util.ExceptionHandler
import dagger.hilt.android.qualifiers.ActivityContext
import dagger.hilt.android.scopes.ActivityScoped
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Schedules the [TvProviderWorker] to update the OS resume watching row
 *
 * Glassfin: only Google's own TV home screens show those rows. When neither is installed and
 * enabled (another launcher is the home), nothing is scheduled, so leaving the app no longer sets
 * off server requests and a rewrite of the rows that nothing shows, just as the home screen
 * animates back in.
 */
@ActivityScoped
class TvProviderSchedulerService
    @Inject
    constructor(
        @param:ActivityContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val workManager: WorkManager,
    ) {
        private val activity = (context as AppCompatActivity)

        private val supportsTvProvider =
            // TODO <=25 has limited support
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

        init {
            serverRepository.current.collectLatestIn(activity.lifecycleScope) { user ->
                workManager.cancelUniqueWork(TvProviderWorker.WORK_NAME)
                if (supportsTvProvider) {
                    if (user != null) {
                        // Schedule a new worker whenever the user changes
                        activity.lifecycleScope.launchIO(ExceptionHandler()) {
                            if (!hasTvHome()) {
                                Timber.i("No TV home shows the rows: TvProviderWorker not scheduled")
                                return@launchIO
                            }
                            Timber.i("Scheduling TvProviderWorker for ${user.user}")
                            workManager
                                .enqueueUniquePeriodicWork(
                                    uniqueWorkName = TvProviderWorker.WORK_NAME,
                                    existingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE,
                                    request =
                                        PeriodicWorkRequestBuilder<TvProviderWorker>(
                                            repeatInterval = 1.hours.toJavaDuration(),
                                        ).setBackoffCriteria(
                                            BackoffPolicy.LINEAR,
                                            15.minutes.toJavaDuration(),
                                        ).setInputData(
                                            workDataOf(
                                                TvProviderWorker.PARAM_USER_ID to user.user.id.toString(),
                                                TvProviderWorker.PARAM_SERVER_ID to user.server.id.toString(),
                                            ),
                                        ).setInitialDelay(60.seconds.toJavaDuration())
                                            .build(),
                                ).await()
                        }
                    }
                }
            }
        }

        /**
         * Run the [TvProviderWorker] as a one-off instead of scheduled
         *
         * Glassfin: it waits 30 seconds, so it never runs while the home screen animates back in.
         */
        fun launchOneTimeRefresh() {
            if (supportsTvProvider) {
                activity.lifecycleScope.launchIO(ExceptionHandler()) {
                    if (!hasTvHome()) return@launchIO
                    serverRepository.current.value?.let { user ->
                        Timber.i("Scheduling on-time TvProviderWorker for ${user.user}")
                        workManager.enqueue(
                            OneTimeWorkRequestBuilder<TvProviderWorker>()
                                .setInputData(
                                    workDataOf(
                                        TvProviderWorker.PARAM_USER_ID to user.user.id.toString(),
                                        TvProviderWorker.PARAM_SERVER_ID to user.server.id.toString(),
                                    ),
                                ).setInitialDelay(ONE_TIME_DELAY.toJavaDuration())
                                .build(),
                        )
                    }
                }
            }
        }

        /**
         * Whether a home screen that shows the rows is installed and enabled. Asked of the package
         * manager each time (two quick lookups, off the main thread), so a home switched on or off
         * since the app started is noticed. The default home is not asked for: with no default
         * chosen it would be the system's chooser.
         */
        private fun hasTvHome(): Boolean =
            TV_HOMES.any { pkg ->
                try {
                    val info =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                        } else {
                            @Suppress("DEPRECATION")
                            context.packageManager.getApplicationInfo(pkg, 0)
                        }
                    info.enabled
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            }

        private companion object {
            /** Google TV's home, and the older Android TV home. Both are listed in the manifest's <queries>. */
            val TV_HOMES = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher")

            val ONE_TIME_DELAY = 30.seconds
        }
    }
