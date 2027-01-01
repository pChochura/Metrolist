package com.metrolist.android.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Emits whenever the system screensaver starts (true) or stops (false). */
fun screensaverChanges(context: Context): Flow<Boolean> =
    callbackFlow {
        val application = context.applicationContext
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    trySend(intent.action == Intent.ACTION_DREAMING_STARTED)
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_DREAMING_STARTED)
                addAction(Intent.ACTION_DREAMING_STOPPED)
            }
        ContextCompat.registerReceiver(application, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { application.unregisterReceiver(receiver) }
    }
