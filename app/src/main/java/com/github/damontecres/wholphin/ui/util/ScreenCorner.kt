package com.github.damontecres.wholphin.ui.util

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import timber.log.Timber

/** Glass Home's word on whether it has something in the corner (its CornerProvider). */
private val CORNER_URI: Uri = Uri.parse("content://app.glasshome.launcher.corner/in_use")

/**
 * Glassfin: Glass Home has something in the top-right corner, over this app (the mute circle, the
 * sleep timer's warning): a clock there gives way to it. Always false without Glass Home.
 */
@Composable
fun rememberCornerInUse(): State<Boolean> {
    val context = LocalContext.current
    val inUse = remember { mutableStateOf(false) }
    LaunchedEffect(context) { cornerInUse(context.applicationContext).collect { inUse.value = it } }
    return inUse
}

private fun cornerInUse(context: Context): Flow<Boolean> =
    callbackFlow {
        val observer =
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        try {
            context.contentResolver.registerContentObserver(CORNER_URI, false, observer)
        } catch (ex: SecurityException) {
            Timber.d("No Glass Home to share the corner with")
        }
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate().map { readCorner(context) }.flowOn(WholphinDispatchers.IO)

private fun readCorner(context: Context): Boolean =
    try {
        context.contentResolver.query(CORNER_URI, null, null, null, null)?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: false
    } catch (ex: Exception) {
        Timber.w(ex, "Corner not read")
        false
    }
