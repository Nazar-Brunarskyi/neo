package dev.neo.core.data

import kotlinx.coroutines.CancellationException

/**
 * Work a feature needs on every process start: re-register background work, re-set alarms, redraw widgets.
 * The process restarts after an app update, a reboot and a force stop, so this is also what restores
 * everything the system dropped. Bind implementations with `@Binds @IntoSet`.
 */
interface AppStartTask {
    suspend fun onAppStart()
}

/**
 * Runs every task even when one of them fails. A start task that throws must not take the others
 * down with it: a crash on every start would also make the app unable to update itself.
 */
suspend fun runStartTasks(tasks: Collection<AppStartTask>, onFailure: (task: AppStartTask, error: Exception) -> Unit) {
    for (task in tasks) {
        try {
            task.onAppStart()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(task, e)
        }
    }
}
