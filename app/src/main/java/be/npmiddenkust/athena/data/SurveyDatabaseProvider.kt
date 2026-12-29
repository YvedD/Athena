package be.npmiddenkust.athena.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

internal object SurveyDatabaseProvider {
    @Volatile
    private var ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var instance: AthenaDatabase? = null
    private var closing = false
    val isClosing: Boolean
        get() = synchronized(this) { closing }

    fun database(context: Context): AthenaDatabase =
        instance ?: synchronized(this) {
            instance ?: AthenaDatabaseFactory(context.applicationContext)
                .buildDatabase()
                .also { instance = it }
        }

    suspend fun <T> withDb(
        context: Context,
        block: suspend (AthenaDatabase) -> T
    ): T = withContext(Dispatchers.IO) {
        check(!isClosing) { "Database is shutting down" }
        block(database(context))
    }

    suspend fun <T> withWriteTransaction(
        database: AthenaDatabase,
        block: suspend () -> T
    ): T = database.useWriterConnection { transactor ->
        transactor.immediateTransaction {
            block()
        }
    }

    suspend fun <T> withWriteTransaction(
        context: Context,
        block: suspend (AthenaDatabase) -> T
    ): T = withDb(context) { db ->
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                block(db)
            }
        }
    }

    fun executeIo(task: suspend () -> Unit) {
        synchronized(this) {
            check(!closing) { "Database is shutting down" }
            ioExecutor.execute {
                runBlocking {
                    task()
                }
            }
        }
    }

    fun flushAndClose() {
        val executor: ExecutorService
        val closeTask: Future<*>
        synchronized(this) {
            check(!closing) { "Database shutdown is already in progress" }
            closing = true
            executor = ioExecutor
            closeTask = executor.submit {
                val database = instance
                try {
                    database?.close()
                } finally {
                    instance = null
                }
            }
            executor.shutdown()
        }

        var failure: Throwable? = null
        try {
            closeTask.get()
        } catch (error: Exception) {
            failure = error.cause ?: error
        }
        executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
        failure?.let { throw IllegalStateException("Room kon niet veilig worden gesloten", it) }
    }

    fun ensureOpen() {
        synchronized(this) {
            if (closing && ioExecutor.isTerminated) {
                ioExecutor = Executors.newSingleThreadExecutor()
                instance = null
                closing = false
            }
        }
    }

    fun resumeAfterFailedClose() {
        synchronized(this) {
            if (closing) {
                if (ioExecutor.isShutdown) ioExecutor = Executors.newSingleThreadExecutor()
                instance = null
                closing = false
            }
        }
    }

    fun onMain(block: () -> Unit) {
        mainHandler.post(block)
    }
}
