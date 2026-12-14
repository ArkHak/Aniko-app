package com.aniko.data.di

import com.aniko.data.api.AuthApi
import com.aniko.data.api.CollectionApi
import com.aniko.data.api.EpisodeApi
import com.aniko.data.api.FavoriteApi
import com.aniko.data.api.FeedApi
import com.aniko.data.api.FilterApi
import com.aniko.data.api.HistoryApi
import com.aniko.data.api.NotificationApi
import com.aniko.data.api.NotificationPreferenceApi
import com.aniko.data.api.ProfileApi
import com.aniko.data.api.ProfileListApi
import com.aniko.data.api.ProfilePreferenceApi
import com.aniko.data.api.ReleaseApi
import com.aniko.data.api.ReleaseCommentApi
import com.aniko.data.api.ReleaseStreamingPlatformApi
import com.aniko.data.api.ScheduleApi
import com.aniko.data.api.SearchApi
import com.aniko.data.geo.GeoRegionApi
import com.aniko.data.geo.GeoRegionStore
import com.aniko.data.geo.PublicGeoRegionApi
import com.aniko.data.librarypreferences.LibraryPreferencesStore
import com.aniko.data.locale.LocaleStore
import com.aniko.data.notification.NotificationPoller
import com.aniko.data.notification.NotificationSyncStore
import com.aniko.data.playerposition.LocalPlayerPositionStore
import com.aniko.data.playerpreferences.PlayerPreferencesStore
import com.aniko.data.profileshowcase.LocalProfilePinnedSectionStore
import com.aniko.data.repository.AuthRepository
import com.aniko.data.repository.CollectionRepository
import com.aniko.data.repository.CommentRepository
import com.aniko.data.repository.EpisodeRepository
import com.aniko.data.repository.FeedRepository
import com.aniko.data.repository.LibraryRepository
import com.aniko.data.repository.NotificationPreferenceRepository
import com.aniko.data.repository.NotificationRepository
import com.aniko.data.repository.ProfileRepository
import com.aniko.data.repository.ReleaseRepository
import com.aniko.data.repository.ScheduleRepository
import com.aniko.data.searchhistory.SearchHistoryStore
import com.aniko.data.session.SessionScopedState
import com.aniko.data.session.SessionStore
import com.aniko.data.session.UserDataCleaner
import com.aniko.data.skiptimes.PublicSkipTimesApi
import com.aniko.data.skiptimes.SkipTimesApi
import com.aniko.data.skiptimes.SkipTimesRepository
import com.aniko.data.sync.PeriodicSyncTask
import com.aniko.data.sync.SyncCoordinator
import com.aniko.data.sync.SyncQueueWorker
import com.aniko.data.theme.AppIconStore
import com.aniko.data.theme.ThemeStore
import com.aniko.data.tv.PublicTvGuideApi
import com.aniko.data.tv.TvGuideApi
import com.aniko.data.voicepin.LocalVoicePinStore
import com.aniko.data.voicepreference.TitleVoicePreferenceStore
import com.aniko.network.ApiConfig
import com.aniko.network.GEO_HTTP_CLIENT_QUALIFIER
import com.aniko.network.IMAGE_HTTP_CLIENT_QUALIFIER
import com.aniko.network.SKIP_TIMES_HTTP_CLIENT_QUALIFIER
import com.aniko.network.SessionInvalidator
import com.aniko.network.TV_GUIDE_HTTP_CLIENT_QUALIFIER
import com.aniko.network.TokenProvider
import com.aniko.network.createAnixHttpClient
import com.aniko.network.createAnixImageHttpClient
import com.aniko.network.createGeoHttpClient
import com.aniko.network.createSkipTimesHttpClient
import com.aniko.network.createTvGuideHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.qualifier.named
import org.koin.dsl.module
import kotlin.time.Clock

/**
 * Квалификатор долгоживущего [CoroutineScope] уровня приложения (P10.T1/T2).
 *
 * Публичный, потому что платформенные реализации [com.aniko.data.sync.BackgroundSyncScheduler]
 * (Desktop, iOS) резолвятся в `composeApp` через `platformModule()` и им нужен тот же самый scope,
 * что и [SyncCoordinator].
 */
const val APP_SCOPE: String = "appScope"

/**
 * Koin-модуль data-слоя.
 *
 * `Settings` сюда НЕ входит: его реализация платформенная (Android требует Context),
 * поэтому его поставляет `composeApp` через свой платформенный модуль. По той же причине снаружи
 * приходят `ConnectivityMonitor` и `BackgroundSyncScheduler` (P10.T1/T2) — здесь собирается только
 * общий [SyncCoordinator] поверх них.
 *
 * [ApiConfig] тоже приходит снаружи (его поставляет `appModule` в `composeApp`): флаг
 * `enableLogging` зависит от типа сборки (debug/release), а тип сборки известен только
 * приложению — data-слой не должен молча включать логирование HTTP в release.
 */
val dataModule =
    module {
        single<Clock> { Clock.System }
        single<CoroutineDispatcher>(named("io")) { ioDispatcher }

        // Scope уровня процесса (P10.T1/T2): здесь живут коллектор connectivity в [SyncCoordinator]
        // и desktop-цикл периодической синхронизации. Именно `single`, а не создание на месте
        // использования — оба потребителя обязаны делить один scope, иначе их нельзя остановить
        // одним движением. [SupervisorJob] — чтобы падение одной дочерней корутины не уносило
        // остальные. Отменять его некому и незачем: он живёт ровно столько же, сколько процесс.
        single(named(APP_SCOPE)) { CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(named("io"))) }

        single { SessionStore(settings = get(), secureStorage = get()) }
        single<TokenProvider> { get<SessionStore>() }
        single<SessionInvalidator> { get<SessionStore>() }
        single { LocaleStore(settings = get()) }
        single { ThemeStore(settings = get()) }
        single { AppIconStore(settings = get()) }
        single { LocalPlayerPositionStore(settings = get()) }
        single { PlayerPreferencesStore(settings = get()) }
        single { LibraryPreferencesStore(settings = get()) }
        single { LocalVoicePinStore(settings = get()) }
        single { SearchHistoryStore(settings = get()) }
        single { TitleVoicePreferenceStore(settings = get()) }
        single { LocalProfilePinnedSectionStore(settings = get()) }

        // Гео-регион (geo-IP по egress-IP — гейтинг лицензионной блокировки, см. KDoc UserRegion
        // в shared/model): отдельный «голый» клиент — токен Anixart на сторонние geo-хосты не
        // уходит; стор кэширует результат в Settings с TTL 24 ч.
        single<HttpClient>(named(GEO_HTTP_CLIENT_QUALIFIER)) { createGeoHttpClient() }
        single<GeoRegionApi> { PublicGeoRegionApi(client = get(named(GEO_HTTP_CLIENT_QUALIFIER))) }
        single { GeoRegionStore(settings = get(), api = get(), clock = get()) }

        // P17.T1 — таймкоды опенинга/эндинга (Shikimori → MAL id → AniSkip): тоже отдельный
        // «голый» клиент без токена Anixart, сопоставление тайтлов кэшируется в Settings.
        single<HttpClient>(named(SKIP_TIMES_HTTP_CLIENT_QUALIFIER)) { createSkipTimesHttpClient() }
        single<SkipTimesApi> { PublicSkipTimesApi(client = get(named(SKIP_TIMES_HTTP_CLIENT_QUALIFIER))) }
        single { SkipTimesRepository(api = get(), settings = get(), clock = get()) }

        // Публичная телепрограмма deep: отдельный клиент без токена Anixart и без видеопотока.
        single<HttpClient>(named(TV_GUIDE_HTTP_CLIENT_QUALIFIER)) { createTvGuideHttpClient() }
        single<TvGuideApi> { PublicTvGuideApi(client = get(named(TV_GUIDE_HTTP_CLIENT_QUALIFIER))) }

        single<HttpClient> {
            createAnixHttpClient(
                apiConfig = get(),
                tokenProvider = get(),
                sessionInvalidator = get(),
            )
        }

        // Отдельный «голый» клиент для Coil/CDN-статики: без ?token=, валидатора сессии,
        // логгера и с короткими таймаутами (см. KDoc createAnixImageHttpClient в shared:network).
        single<HttpClient>(named(IMAGE_HTTP_CLIENT_QUALIFIER)) { createAnixImageHttpClient() }

        single { AuthApi(client = get()) }
        single { ReleaseApi(client = get()) }
        single { ReleaseStreamingPlatformApi(client = get()) }
        single { EpisodeApi(client = get()) }
        single { ProfileListApi(client = get()) }
        single { FavoriteApi(client = get()) }
        single { HistoryApi(client = get()) }
        single { SearchApi(client = get()) }
        single { ProfileApi(client = get()) }
        single { ProfilePreferenceApi(client = get()) }
        single { ReleaseCommentApi(client = get()) }
        single { ScheduleApi(client = get()) }
        single { FilterApi(client = get()) }
        single { NotificationApi(client = get()) }
        single { NotificationPreferenceApi(client = get()) }
        single { FeedApi(client = get()) }
        single { CollectionApi(client = get()) }

        // P10.T6 — опрос уведомлений. `LocalNotificationPresenter` и `NotificationContentFactory`
        // приходят снаружи: первый платформенный (`platformModule()`), второй живёт в `composeApp`,
        // потому что тексты уведомлений локализованы, а i18n лежит в `shared/ui`, от которого
        // `shared/data` не зависит (см. KDoc `NotificationContentFactory`).
        single { NotificationSyncStore(settings = get()) }
        single {
            NotificationPoller(
                api = get(),
                store = get(),
                presenter = get(),
                contentFactory = get(),
            )
        }
        single { NotificationPreferenceRepository(api = get()) }
        single { NotificationRepository(api = get(), syncStore = get()) }
        single { FeedRepository(api = get()) }
        single { CollectionRepository(api = get()) }

        single {
            SyncQueueWorker(
                queue = get(),
                membership = get(),
                progress = get(),
                profileListApi = get(),
                favoriteApi = get(),
                historyApi = get(),
                episodeApi = get(),
                tokenProvider = get(),
                clock = get(),
            )
        }

        // Содержимое одного срабатывания периодической задачи (P10.T1 + P10.T6). Один на все три
        // платформы — платформенные `BackgroundSyncScheduler` только решают, КОГДА его звать.
        single {
            PeriodicSyncTask(
                sessionStore = get(),
                worker = get(),
                notificationPoller = get(),
            )
        }

        single {
            SyncCoordinator(
                worker = get(),
                connectivityMonitor = get(),
                scheduler = get(),
                scope = get(named(APP_SCOPE)),
            )
        }

        single {
            UserDataCleaner(
                settings = get(),
                userDataStore = get(),
                positions = get(),
                sessionScopedStates =
                    listOf(
                        SessionScopedState { get<LibraryRepository>().clearSessionState() },
                        // Курсор поллинга уведомлений (P18.T2): иначе следующий аккаунт на этом
                        // устройстве не отработал бы «первый запуск» и получил бы чужие счётчики.
                        SessionScopedState { get<NotificationSyncStore>().clear() },
                    ),
            )
        }
        single { AuthRepository(authApi = get(), sessionStore = get(), userDataCleaner = get()) }
        single {
            ReleaseRepository(
                releaseApi = get(),
                searchApi = get(),
                filterApi = get(),
                releaseStreamingPlatformApi = get(),
                releaseCacheStore = get(),
                listMembershipStore = get(),
                clock = get(),
            )
        }
        single { CommentRepository(commentApi = get()) }
        single {
            ScheduleRepository(
                scheduleApi = get(),
                releaseCacheStore = get(),
                releaseListStore = get(),
                listMembershipStore = get(),
                clock = get(),
            )
        }
        single {
            EpisodeRepository(
                episodeApi = get(),
                episodeProgressStore = get(),
                syncQueueStore = get(),
                syncQueueWorker = get(),
                clock = get(),
            )
        }
        single {
            LibraryRepository(
                profileListApi = get(),
                favoriteApi = get(),
                historyApi = get(),
                listMembershipStore = get(),
                releaseCacheStore = get(),
                releaseListStore = get(),
                syncQueueStore = get(),
                syncQueueWorker = get(),
                clock = get(),
            )
        }
        single { ProfileRepository(profileApi = get(), profilePreferenceApi = get(), sessionStore = get()) }
    }
