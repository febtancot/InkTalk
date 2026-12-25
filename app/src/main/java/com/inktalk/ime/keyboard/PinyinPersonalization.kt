package com.inktalk.ime.keyboard

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class PinyinLearningSignal(
    val useCount: Int,
    val lastUsedAtMillis: Long,
)

/** Stable, testable candidate ordering. Dictionary order remains the final tie-breaker. */
object PinyinCandidateRanker {
    fun rank(
        rawPinyin: String,
        candidates: List<PinyinCandidate>,
        learningSignals: Map<Pair<String, String>, PinyinLearningSignal>,
        preferredTerms: Set<String>,
    ): List<PinyinCandidate> = candidates.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<PinyinCandidate>> { indexed ->
                indexed.value.text in preferredTerms
            }.thenByDescending { indexed ->
                learningSignals[learningKey(rawPinyin, indexed.value)]?.useCount ?: 0
            }.thenByDescending { indexed ->
                learningSignals[learningKey(rawPinyin, indexed.value)]?.lastUsedAtMillis ?: 0L
            }.thenBy(IndexedValue<PinyinCandidate>::index),
        )
        .map(IndexedValue<PinyinCandidate>::value)

    fun learningKey(
        rawPinyin: String,
        candidate: PinyinCandidate,
    ): Pair<String, String> {
        val consumed = candidate.consumedRawChars.coerceIn(0, rawPinyin.length)
        return PinyinLexicon.normalize(rawPinyin.take(consumed)) to candidate.text
    }
}

/**
 * Decorates any candidate engine with local hotword priority and opt-in learning.
 * The backing store is memory-first; candidate queries never perform disk I/O.
 */
class PersonalizedPinyinEngine(
    private val delegate: PinyinEngine,
    private val learningStore: PinyinLearningStore,
    private val preferredTerms: () -> Set<String> = { emptySet() },
    private val learningEnabled: () -> Boolean = { true },
) : PinyinEngine {
    override fun query(rawPinyin: String, pageIndex: Int, pageSize: Int): PinyinResult {
        val safePage = pageIndex.coerceAtLeast(0)
        val safeSize = pageSize.coerceAtLeast(0)
        val unpaged = delegate.query(
            rawPinyin,
            pageIndex = 0,
            pageSize = MAX_RANKED_CANDIDATES,
        )
        val ranked = PinyinCandidateRanker.rank(
            rawPinyin = rawPinyin,
            candidates = unpaged.candidates,
            learningSignals = if (learningEnabled()) learningStore.snapshot() else emptyMap(),
            preferredTerms = preferredTerms(),
        )
        val offset = safePage.toLong() * safeSize.toLong()
        val page = if (
            safeSize == 0 || offset >= ranked.size.toLong() || offset > Int.MAX_VALUE.toLong()
        ) {
            emptyList()
        } else {
            ranked.drop(offset.toInt()).take(safeSize)
        }
        return unpaged.copy(
            candidates = page,
            pageIndex = safePage,
            pageSize = safeSize,
            totalCandidateCount = ranked.size,
        )
    }

    override fun recordSelection(rawPinyin: String, candidate: PinyinCandidate) {
        delegate.recordSelection(rawPinyin, candidate)
        if (learningEnabled()) learningStore.record(rawPinyin, candidate)
    }

    override fun close() = delegate.close()

    private companion object {
        const val MAX_RANKED_CANDIDATES = 128
    }
}

/** Process-local singleton backed by a dedicated SQLite database. */
class PinyinLearningStore private constructor(context: Context) {
    private val database = Database(context.applicationContext)
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "InkTalkPinyinLearning").apply { isDaemon = true }
    }
    private val signals = ConcurrentHashMap<Pair<String, String>, PinyinLearningSignal>()
    private val revisionCounter = AtomicLong(0L)

    init {
        // Store construction happens during the engine's background initialization. Loading here
        // prevents an early selection from racing a delayed disk snapshot into the memory cache.
        runCatching(::loadFromDisk).onFailure { error ->
            Log.e("InkTalkPinyinLearning", "Unable to load local candidate learning", error)
        }
    }

    fun snapshot(): Map<Pair<String, String>, PinyinLearningSignal> = signals

    val revision: Long
        get() = revisionCounter.get()

    fun record(rawPinyin: String, candidate: PinyinCandidate) {
        val key = PinyinCandidateRanker.learningKey(rawPinyin, candidate)
        if (key.first.isEmpty() || key.second.isBlank()) return
        val now = System.currentTimeMillis()
        val updated = signals.compute(key) { _, previous ->
            PinyinLearningSignal(
                useCount = ((previous?.useCount ?: 0) + 1).coerceAtMost(MAX_USE_COUNT),
                lastUsedAtMillis = now,
            )
        } ?: return
        revisionCounter.incrementAndGet()
        worker.execute {
            runCatching { write(key, updated) }.onFailure { error ->
                Log.e("InkTalkPinyinLearning", "Unable to persist candidate learning", error)
            }
        }
    }

    fun clear(onComplete: (Boolean) -> Unit = {}) {
        signals.clear()
        revisionCounter.incrementAndGet()
        worker.execute {
            val success = runCatching {
                database.writableDatabase.delete(TABLE, null, null)
                true
            }
                .onFailure { error ->
                    Log.e("InkTalkPinyinLearning", "Unable to clear candidate learning", error)
                }
                .getOrDefault(false)
            onComplete(success)
        }
    }

    private fun loadFromDisk() {
        database.readableDatabase.query(
            TABLE,
            arrayOf(COLUMN_PINYIN, COLUMN_CANDIDATE, COLUMN_USE_COUNT, COLUMN_LAST_USED),
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                signals[cursor.getString(0) to cursor.getString(1)] = PinyinLearningSignal(
                    useCount = cursor.getInt(2),
                    lastUsedAtMillis = cursor.getLong(3),
                )
            }
        }
    }

    private fun write(
        key: Pair<String, String>,
        signal: PinyinLearningSignal,
    ) {
        val values = ContentValues().apply {
            put(COLUMN_PINYIN, key.first)
            put(COLUMN_CANDIDATE, key.second)
            put(COLUMN_USE_COUNT, signal.useCount)
            put(COLUMN_LAST_USED, signal.lastUsedAtMillis)
        }
        database.writableDatabase.insertWithOnConflict(
            TABLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        val count = DatabaseUtils.queryNumEntries(database.readableDatabase, TABLE)
        if (count > MAX_STORED_CHOICES) {
            val excess = count - MAX_STORED_CHOICES
            database.writableDatabase.execSQL(
                "DELETE FROM $TABLE WHERE rowid IN " +
                    "(SELECT rowid FROM $TABLE ORDER BY $COLUMN_LAST_USED ASC LIMIT $excess)",
            )
        }
    }

    private class Database(context: Context) : SQLiteOpenHelper(
        context,
        DATABASE_NAME,
        null,
        DATABASE_VERSION,
    ) {
        override fun onCreate(database: SQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE $TABLE (
                    $COLUMN_PINYIN TEXT NOT NULL,
                    $COLUMN_CANDIDATE TEXT NOT NULL,
                    $COLUMN_USE_COUNT INTEGER NOT NULL,
                    $COLUMN_LAST_USED INTEGER NOT NULL,
                    PRIMARY KEY ($COLUMN_PINYIN, $COLUMN_CANDIDATE)
                )
                """.trimIndent(),
            )
        }

        override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            database.execSQL("DROP TABLE IF EXISTS $TABLE")
            onCreate(database)
        }
    }

    companion object {
        private const val DATABASE_NAME = "pinyin_learning.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE = "candidate_choices"
        private const val COLUMN_PINYIN = "pinyin"
        private const val COLUMN_CANDIDATE = "candidate"
        private const val COLUMN_USE_COUNT = "use_count"
        private const val COLUMN_LAST_USED = "last_used_at"
        private const val MAX_USE_COUNT = 1_000_000
        private const val MAX_STORED_CHOICES = 5_000L

        @Volatile private var instance: PinyinLearningStore? = null

        fun get(context: Context): PinyinLearningStore = instance ?: synchronized(this) {
            instance ?: PinyinLearningStore(context).also { instance = it }
        }
    }
}
