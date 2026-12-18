package com.aniko.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.os.SystemClock
import com.aniko.data.di.ioDispatcher
import com.aniko.data.session.SessionState
import com.aniko.data.session.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.context.GlobalContext

private const val GLINT = "tv.glint.home"
private val endpoint = Uri.parse("content://com.aniko.app.glint/feeds")
private val columns = arrayOf("feed", "id", "title", "poster", "uri", "updated", "positionMs", "durationMs")

internal data class GlintCard(
    val id: String,
    val title: String,
    val poster: String?,
    val uri: String,
    val updated: Long = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/** Read-only, app-specific feed. Only the installed Glint launcher can query this endpoint. */
class GlintProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): MatrixCursor {
        if (callingPackage != GLINT || uri != endpoint) throw SecurityException()
        val app = requireNotNull(context).applicationContext as AnixApplication
        return app.glintStartup.readIfReady {
            GlintSync.start(app)
            GlintSync.snapshot(app)
        } ?: MatrixCursor(columns)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

internal object GlintSync {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private const val SAVE_DELAY_MS = 600L
    private const val TTL = 15 * 60 * 1000L
    private var started = false

    @Volatile private var lastRefresh = -TTL

    @Synchronized
    fun start(app: Context) {
        if (started) {
            if (SystemClock.elapsedRealtime() - lastRefresh >= TTL) refresh()
            return
        }
        if (app.packageManager.getLaunchIntentForPackage(GLINT) == null &&
            app.packageManager.getLeanbackLaunchIntentForPackage(GLINT) == null
        ) {
            return
        }
        started = true
        scope.launch {
            val store = GlobalContext.get().get<SessionStore>()
            store.bootstrap()
            store.sessionState.collectLatest { state ->
                if (state == SessionState.Unauthorized) {
                    app
                        .getSharedPreferences(GLINT, 0)
                        .edit()
                        .clear()
                        .apply()
                    app.contentResolver.notifyChange(endpoint, null)
                } else if (state is SessionState.Authorized) {
                    app.contentResolver.notifyChange(endpoint, null)
                    refresh()
                    while (true) {
                        requests.receive()
                        delay(SAVE_DELAY_MS)
                        lastRefresh = SystemClock.elapsedRealtime()
                        try {
                            sync(app, store, state)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // A launcher refresh must not interrupt playback.
                        }
                    }
                }
            }
        }
    }

    fun refresh() {
        requests.trySend(Unit)
    }

    private suspend fun sync(
        app: Context,
        store: SessionStore,
        state: SessionState.Authorized,
    ) {
        val owner = store.profileId() ?: return
        val prefs = app.getSharedPreferences(GLINT, 0)
        val old = prefs.getString("snapshot", null)
        val data = if (prefs.getLong("owner", -1) == owner && old != null) JSONObject(old) else JSONObject()
        for ((key, cards) in loadGlintFeeds()) {
            val rows = JSONArray()
            for (card in cards) {
                rows.put(
                    JSONArray(
                        listOf(
                            key,
                            card.id,
                            card.title,
                            card.poster.orEmpty(),
                            card.uri,
                            card.updated,
                            card.positionMs,
                            card.durationMs,
                        ),
                    ),
                )
            }
            data.put(key, rows)
        }
        if (store.sessionState.value != state || store.profileId() != owner) return
        val json = data.toString()
        if (json != old || prefs.getLong("owner", -1) != owner) {
            prefs
                .edit()
                .putLong("owner", owner)
                .putString("snapshot", json)
                .apply()
            app.contentResolver.notifyChange(endpoint, null)
        }
    }

    fun snapshot(app: Context): MatrixCursor {
        val cursor = MatrixCursor(columns)
        val store = GlobalContext.get().get<SessionStore>()
        val prefs = app.getSharedPreferences(GLINT, 0)
        val currentOwner = prefs.getLong("owner", -1) == store.profileId()
        if (!currentOwner || store.sessionState.value !is SessionState.Authorized) return cursor
        val data = JSONObject(prefs.getString("snapshot", null) ?: "{}")
        for (key in data.keys()) {
            val rows = data.getJSONArray(key)
            for (index in 0 until rows.length()) {
                val row = rows.getJSONArray(index)
                cursor.addRow(Array<Any>(columns.size) { row.get(it) })
            }
        }
        return cursor
    }
}
