package dev.neo.core.data

import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The coroutine scope that lives as long as the process. For the Application class and broadcast receivers. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** The dispatcher for blocking work: file reads and writes, hashing, system calls that block. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/**
 * Builds the process-wide scope. A job that fails there is reported through [onError] instead of
 * crashing the app: background work (widget redraws, collectors) must not take the screen down,
 * and a crash on every start would leave the app unable to update itself.
 */
fun neoApplicationScope(onError: (Throwable) -> Unit): CoroutineScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error -> onError(error) })
