package com.roaringbear.shelfscan.util

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Bridges a Play Services [com.google.android.gms.tasks.Task] to a suspend
 * function. Written by hand so the app does not need
 * kotlinx-coroutines-play-services just for two call sites.
 */
suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitOrNull(): T? =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener {
            if (continuation.isActive) continuation.resume(null)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.resume(null)
        }
    }
