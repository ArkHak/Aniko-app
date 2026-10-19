package com.aniko.app.smoke

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.aniko.app.di.UPDATE_HTTP_CLIENT
import com.aniko.data.notification.LocalNotification
import com.aniko.data.notification.LocalNotificationPresenter
import com.aniko.data.notification.NotificationContentFactory
import com.aniko.data.session.SecureTokenStorage
import com.aniko.data.sync.BackgroundSyncScheduler
import com.aniko.data.sync.ConnectivityMonitor
import com.aniko.data.sync.ConnectivityStatus
import com.aniko.data.update.AppUpdateInstaller
import com.aniko.data.update.OpenPageOnlyInstaller
import com.aniko.data.update.ReleaseChecksumsVerifier
import com.aniko.data.update.UpdatePlatform
import com.aniko.database.AnikoDatabase
import com.aniko.database.driver.DatabaseDriverFactory
import com.aniko.network.AnixJson
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableStateFlow
import okio.Path.Companion.toPath
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.io.File
import java.util.Properties

/**
 * In-memory [SecureTokenStorage] для тестов — не трогает системный Keychain/Keystore процесса, на
 * котором гоняются тесты (в отличие от `MacKeychainTokenStorage`, которую use'ет реальный
 * `platformModule()` на Desktop, см. `composeApp/src/desktopMain/.../PlatformModule.desktop.kt`).
 */
private class InMemorySecureTokenStorage(
    initialToken: String?,
) : SecureTokenStorage {
    private var token: String? = initialToken

    override suspend fun get(): String? = token

    override suspend fun set(token: String) {
        this.token = token
    }

    override suspend fun clear() {
        token = null
    }
}

/** Периодическую фоновую синхронизацию в смоук-тестах включать не нужно — оба метода no-op. */
private object NoOpBackgroundSyncScheduler : BackgroundSyncScheduler {
    override fun schedulePeriodicSync() = Unit

    override fun cancelPeriodicSync() = Unit
}

/**
 * Сеть в смоук-тестах фейковая (см. [fakeApiEngine]), но всегда «доступна» — иначе
 * `SyncCoordinator` держал бы UI на [ConnectivityStatus.Unknown]/офлайн-баннере поверх каждого
 * экрана.
 */
private object AlwaysOnlineConnectivityMonitor : ConnectivityMonitor {
    override val status = MutableStateFlow(ConnectivityStatus.Online)
}

/** Системного трея/центра уведомлений в тестовом процессе нет и не нужно. */
private object NoOpLocalNotificationPresenter : LocalNotificationPresenter {
    override suspend fun ensurePermission(): Boolean = false

    override suspend fun show(notification: LocalNotification) = Unit
}

/**
 * [DatabaseDriverFactory] на временном файле — своя SQLite-БД на каждый запуск [fakeInfraModule],
 * файл удаляется при выходе JVM.
 *
 * Не `JdbcSqliteDriver.IN_MEMORY`: для in-memory URL драйвер держит ОДНО соединение и одну текущую
 * транзакцию на все потоки (`StaticConnectionManager`), и транзакции сторов, идущие параллельно на
 * IO-диспетчере (группы `INSERT OR IGNORE` + `UPDATE`, см. `aniko.kmp.sqldelight.gradle.kts`),
 * вкладывались друг в друга — уведомления Flow терялись. Файловый URL даёт соединение и транзакцию
 * на поток (`ThreadedConnectionManager`), как у Desktop-приложения (`DesktopDatabaseDriverFactory`)
 * и как у Android/iOS-драйверов.
 */
private fun tempFileDatabaseDriverFactory(): DatabaseDriverFactory =
    object : DatabaseDriverFactory {
        override fun create(): SqlDriver {
            val file = File.createTempFile("aniko-smoke-", ".db").apply { deleteOnExit() }
            // Без fsync и с журналом в памяти: файл временный, а лишняя медленность записи на диск
            // только растягивает асинхронные обновления UI из БД в тестах.
            val properties =
                Properties().apply {
                    put("synchronous", "OFF")
                    put("journal_mode", "MEMORY")
                }
            return JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}", properties).also { AnikoDatabase.Schema.create(it) }
        }
    }

/**
 * Полная замена продовой связки `platformModule() + HttpClient` (F3, Фаза 11) для смоук-тестов
 * composeApp: никакой реальной сети, файловой БД или системного Keychain — см. KDoc отдельных
 * fake-реализаций выше.
 *
 * ВАЖНО про порядок: регистрировать ПОСЛЕДНИМ в списке `modules(...)` при вызове `startKoin`
 * (см. [runAnikoSmokeTest]) — Koin отдаёт приоритет последнему объявлению `single` для одного и
 * того же типа, поэтому этот модуль обязан идти позже `com.aniko.database.di.databaseModule` и
 * `com.aniko.data.di.dataModule`, иначе он не переопределит их `HttpClient`/`DatabaseDriverFactory`.
 *
 * @param apiRoutes маршруты для [fakeApiEngine] сверх [defaultFixtureRoutes].
 * @param initialToken если не `null`, `SessionStore.bootstrap()` (вызывается из `App()` на
 * старте) увидит пользователя уже авторизованным — иначе стартовый экран приложения — логин.
 */
fun fakeInfraModule(
    apiRoutes: Map<String, () -> String> = emptyMap(),
    initialToken: String? = null,
) = module {
    single<Settings> { MapSettings() }
    single<SecureTokenStorage> { InMemorySecureTokenStorage(initialToken) }
    single<DatabaseDriverFactory> { tempFileDatabaseDriverFactory() }
    single<ConnectivityMonitor> { AlwaysOnlineConnectivityMonitor }
    single<BackgroundSyncScheduler> { NoOpBackgroundSyncScheduler }
    single<LocalNotificationPresenter> { NoOpLocalNotificationPresenter }
    // `null` — ни одно локальное уведомление не будет реально показано (см. NotificationPoller).
    single<NotificationContentFactory> { NotificationContentFactory { null } }

    // Автообновление: в смоук-тестах в сеть (GitHub) не ходим — «релизов нет» (404), установщик — только страница релиза.
    single(named(UPDATE_HTTP_CLIENT)) { HttpClient(MockEngine { respond("[]", HttpStatusCode.NotFound) }) }
    single<AppUpdateInstaller> { OpenPageOnlyInstaller(UpdatePlatform.MacOs, "/tmp/aniko-smoke-updates".toPath()) }
    // Смоук-тесты обновлений не скачивают настоящий релиз — подпись сумм не проверяем.
    single<ReleaseChecksumsVerifier> { ReleaseChecksumsVerifier.NotRequired }

    single<HttpClient> {
        HttpClient(fakeApiEngine(apiRoutes)) {
            expectSuccess = true
            install(ContentNegotiation) { json(AnixJson) }
        }
    }
}
