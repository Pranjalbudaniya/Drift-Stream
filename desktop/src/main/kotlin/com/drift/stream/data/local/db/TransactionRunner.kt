package com.drift.stream.data.local.db

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}

class RoomTransactionRunner(
    private val database: DriftDatabase,
) : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T =
        database.useWriterConnection { transactor ->
            if (transactor.inTransaction()) {
                block()
            } else {
                transactor.immediateTransaction { block() }
            }
        }
}
