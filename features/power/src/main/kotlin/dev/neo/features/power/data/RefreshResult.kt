package dev.neo.features.power.data

/** Lives in the feature until a second feature loads data; then it moves to core:data. */
internal sealed interface RefreshResult {
    /** Today's request counted as a successful check. */
    data object Updated : RefreshResult

    /** No group chosen yet. */
    data object Skipped : RefreshResult

    /** No network, timeout, 5xx, a body that is not JSON. */
    data object Retryable : RefreshResult

    /** Any other answer that did not count. */
    data object Failed : RefreshResult
}
