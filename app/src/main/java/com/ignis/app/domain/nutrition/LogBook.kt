package com.ignis.app.domain.nutrition

import java.time.LocalDate

/** A change to a food log that has not reached the server yet (or was refused by it). */
data class PendingOp(
    val log: FoodLog,
    /** true = the athlete deleted a log that exists on the server. */
    val delete: Boolean = false,
    val state: SyncState = SyncState.PENDING,
    val reason: RejectReason? = null,
)

/**
 * What the phone knows about one athlete's food logs: [synced] = the last copy read from the server,
 * [queue] = changes made on the phone that still have to be uploaded (saved first, so nothing is lost offline).
 */
data class LogBook(val synced: List<FoodLog> = emptyList(), val queue: List<PendingOp> = emptyList()) {

    /** The logs the screen shows: the server copy with the queued changes laid over it. */
    fun visible(): List<FoodLog> {
        val queued = queue.associateBy { it.log.clientId }
        val base = synced.filter { it.clientId !in queued }
        val overlaid = queue.mapNotNull { op ->
            when {
                op.delete && op.state == SyncState.PENDING -> null // hidden until the delete is confirmed
                op.delete -> synced.firstOrNull { it.clientId == op.log.clientId }?.copy(sync = op.state, rejection = op.reason)
                else -> op.log.copy(sync = op.state, rejection = op.reason)
            }
        }
        return base + overlaid
    }

    fun logsOn(date: LocalDate): List<FoodLog> = visible().filter { it.eatenOn == date }

    fun hasPending(): Boolean = queue.any { it.state == SyncState.PENDING }

    fun isOnServer(clientId: String): Boolean = synced.any { it.clientId == clientId }

    /** Put [log] in the queue, replacing an earlier queued change of the same log. */
    fun enqueue(op: PendingOp): LogBook = copy(queue = queue.filter { it.log.clientId != op.log.clientId } + op)

    fun dropOp(clientId: String): LogBook = copy(queue = queue.filter { it.log.clientId != clientId })

    /** A fresh read of [from]..[to] from the server replaces the old copy of that range. */
    fun withServerRange(from: LocalDate, to: LocalDate, fetched: List<FoodLog>): LogBook =
        copy(synced = synced.filter { it.eatenOn.isBefore(from) || it.eatenOn.isAfter(to) } + fetched)

    /** Keep the phone's copy small: nothing older than [keepFrom] stays (the server has it). */
    fun trimmed(keepFrom: LocalDate): LogBook = copy(synced = synced.filter { !it.eatenOn.isBefore(keepFrom) })
}
