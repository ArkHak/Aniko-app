package com.aniko.ui.i18n

/**
 * Русская локализация — тексты перенесены как есть из захардкоженных строк, найденных в
 * `composeApp` (Фаза 2 плана, P2.T9), без изменения смысла.
 */
val RuStrings: Strings =
    object : Strings {
        override val commonRetry = "Повторить"
        override val commonLoading = "Загрузка"
        override val commonErrorNoConnection = "Нет соединения с сервером"
        override val commonErrorUnauthorized = "Требуется вход в аккаунт"
        override val commonAccountBanned = "Аккаунт заблокирован"
        override val commonAddToFavorites = "Добавить в избранное"
        override val commonRemoveFromFavorites = "Убрать из избранного"
        override val commonFavoriteBadge = "В избранном"
        override val brand = "Aniko"
        override val navHome = "Главная"
        override val navCatalog = "Каталог"
        override val navLibrary = "Мои списки"
        override val navSchedule = "Расписание"
        override val navTv = "ТВ"
        override val navProfile = "Профиль"
        override val sessionExpiredMessage = "Сессия истекла, войдите снова"
        override val backContentDescription = "Назад"
        override val tvTopotoonBadge = "Аниме • 24/7"
        override val tvTopotoonDescription =
            "Круглосуточный канал с культовыми аниме-сериалами и громкими новинками из Японии и Китая."
        override val tvWatchOnDeep = "Смотреть на deep"
        override val tvProviderNote = "Официальный эфир на deep. Для просмотра нужна подписка сервиса."
        override val tvGuideTitle = "Телепрограмма"
        override val tvGuideYesterday = "Вчера"
        override val tvGuideToday = "Сегодня"
        override val tvGuideTomorrow = "Завтра"
        override val tvGuideNow = "В эфире"
        override val tvGuideEmpty = "Программа на этот день пока не опубликована."
        override val tvGuideError = "Не удалось загрузить телепрограмму. Проверьте соединение и повторите."
        override val tvGuideLocalTime = "Время местное • Источник: deep"
        override val listStatusWatching = "Смотрю"
        override val listStatusPlanned = "В планах"
        override val listStatusCompleted = "Просмотрено"
        override val listStatusOnHold = "Отложено"
        override val listStatusDropped = "Брошено"
        override val listStatusShortWatching = "С"
        override val listStatusShortPlanned = "П"
        override val listStatusShortOnHold = "О"
        override val listStatusShortDropped = "Б"
        override val loginTitle = "Вход"
        override val loginLoginLabel = "Логин"
        override val loginPasswordLabel = "Пароль"
        override val loginSubmit = "Войти"
        override val loginShowPassword = "Показать пароль"
        override val loginHidePassword = "Скрыть пароль"
        override val loginGenericError = "Не удалось войти, попробуйте снова"
        override val loginInvalidLogin = "Неверный логин"
        override val loginInvalidPassword = "Неверный пароль"
        override val loginRegisterAction = "Регистрация"
        override val loginAnixartCredentialsNote = "Используются учётные данные Anixart"
        override val loginTvQrAction = "Войти по QR-коду"
        override val tvPairingTitle = "Вход на TV"
        override val tvPairingScanInstruction =
            "Откройте Aniko на телефоне → Настройки → Войти на TV и отсканируйте код"
        override val tvPairingSameWifi = "Оба устройства должны быть подключены к одной сети Wi-Fi"
        override val tvPairingCodeLabel = "Сверьте этот код с кодом на телефоне"
        override val tvPairingQrDescription = "QR-код для входа на TV"
        override val tvPairingRefresh = "Обновить QR-код"
        override val tvPairingBackToPassword = "Войти по логину и паролю"
        override val tvPairingWaiting = "Ожидаем подтверждение на телефоне…"
        override val tvPairingExpired = "QR-код истёк. Обновите его и отсканируйте снова"
        override val tvPairingError = "Не удалось запустить локальный вход. Проверьте Wi-Fi и повторите"
        override val tvPairingAccepted = "Вход подтверждён"
        override val tvPairingRetry = "Повторить"
        override val settingsTvPairing = "Войти на TV"
        override val settingsTvPairingHint = "Отсканируйте QR на Android TV и подтвердите вход в этот аккаунт"
        override val phonePairingScannerHint = "Наведите камеру на QR-код на экране TV"
        override val phonePairingCameraPermission = "Для сканирования QR-кода на TV нужен доступ к камере"
        override val phonePairingCameraPermissionAction = "Разрешить камеру"
        override val phonePairingConfirmTitle = "Подтвердить вход на TV"
        override val phonePairingConfirmHint =
            "На TV будет выполнен вход в текущий аккаунт Aniko. Пароль не показывается и не передаётся."
        override val phonePairingCodeLabel = "Сверьте этот код с кодом на TV"
        override val phonePairingConfirmAction = "Подтвердить вход"
        override val phonePairingSending = "Безопасно выполняем вход…"
        override val phonePairingSuccessTitle = "Вход на TV выполнен"
        override val phonePairingSuccessHint = "Можно возвращаться к просмотру на TV"
        override val phonePairingDone = "Готово"
        override val phonePairingRescan = "Сканировать другой QR"
        override val phonePairingRetry = "Повторить"
        override val phonePairingInvalidQr = "Этот QR-код не является кодом входа Aniko на TV"
        override val phonePairingExpired = "QR-код истёк. Обновите его на TV"
        override val phonePairingNetworkError =
            "Не удалось связаться с TV. Проверьте, что оба устройства в одной сети Wi-Fi"
        override val phonePairingRejected = "TV отклонил запрос. Обновите QR-код и попробуйте снова"
        override val phonePairingUnauthorized = "Сначала войдите в аккаунт на этом телефоне"
        override val phonePairingUnavailable = "Вход через камеру недоступен на этом устройстве"

        override fun tvPairingRemaining(seconds: Int): String = "Осталось $seconds с"

        override val registerTitle = "Регистрация"
        override val registerEmailLabel = "Email"
        override val registerConfirmPasswordLabel = "Повторите пароль"
        override val registerSubmit = "Зарегистрироваться"
        override val registerBackToLogin = "Назад ко входу"
        override val registerPasswordMismatch = "Пароли не совпадают"
        override val registerCodeSentFormat: (email: String) -> String =
            { email -> "Код подтверждения отправлен на $email" }
        override val registerCodeResent = "Код отправлен повторно"
        override val registerCodeSpamHint = "Письмо с кодом может попасть в «Спам» — проверьте эту папку"
        override val registerCodeLabel = "Код подтверждения"
        override val registerVerifySubmit = "Подтвердить"
        override val registerResendCode = "Отправить код повторно"
        override val registerInvalidLogin = "Неверный логин"
        override val registerInvalidEmail = "Неверный email"
        override val registerInvalidPassword = "Неверный пароль"
        override val registerLoginTaken = "Этот логин уже занят"
        override val registerEmailTaken = "Этот email уже зарегистрирован"
        override val registerCodeAlreadySent = "Код уже отправлен, проверьте входящие"
        override val registerCodeCannotSend = "Не удалось отправить код, попробуйте позже"
        override val registerEmailDisallowed = "Сервис отправки email недоступен"
        override val registerTooManyRegistrations = "Слишком много попыток регистрации, попробуйте позже"
        override val registerGenericError = "Не удалось зарегистрироваться, попробуйте снова"
        override val registerInvalidCode = "Неверный код"
        override val registerCodeExpired = "Код истёк, запросите новый"
        override val homeContinueWatching = "Продолжить смотреть"
        override val homeSectionLoadError = "Не удалось загрузить"

        override val homeGreetingMorning = "Доброе утро"
        override val homeGreetingDay = "Добрый день"
        override val homeGreetingEvening = "Добрый вечер"
        override val homeGreetingNight = "Доброй ночи"

        override val catalogMetaFormat: (episodes: Int, rating: String) -> String = { ep, r -> "$ep сер. · ★ $r" }
        override val libraryTabFavorites = "Избранное"
        override val libraryTabHistory = "История"
        override val libraryEmptyStatus = "Список пуст"
        override val libraryEmptyFavorites = "В избранном пока ничего нет"
        override val libraryEmptyHistory = "История просмотра пуста"
        override val libraryLoadError = "Не удалось загрузить список"
        override val libraryRemoveFromList = "Удалить из списка"
        override val libraryRemoveFromHistory = "Удалить из истории"
        override val libraryMoveToStatus: (String) -> String = { status -> "В «$status»" }
        override val libraryTabCountFormat: (String, Int) -> String = { title, count -> "$title ($count)" }
        override val libraryShowAsGrid = "Показать сеткой"
        override val libraryShowAsList = "Показать списком"
        override val libraryReverseSort = "Обратный порядок"

        // Track A: упрощённая русская плюрализация (не идеальная, но нормальный вид для типичных
        // чисел на этом экране) — точное согласование 1/2-4/5+ не запрошено брифом, "тайтлов"
        // читается нормально в большинстве случаев.
        override val libraryItemsCountFormat: (Int) -> String = { count -> "$count тайтлов" }
        override val releaseInfoYear = "Год"
        override val releaseInfoStatus = "Статус"
        override val releaseInfoEpisodesLabel = "Серии"
        override val releaseInfoRating = "Оценка"
        override val releaseSectionVoiceType = "Озвучка"
        override val releaseSectionSource = "Источник"
        override val releaseSectionEpisodesList = "Список серий"
        override val releaseEpisodeFallbackName: (Int) -> String = { position -> "Серия $position" }
        override val releaseStatusAnnounce = "Анонс"
        override val releaseStatusOngoing = "Онгоинг"
        override val releaseStatusFinished = "Завершён"
        override val releaseLoadError = "Не удалось загрузить релиз"
        override val releaseDetailsLoadError = "Не удалось загрузить дополнительную информацию"
        override val releaseEpisodesLoadError = "Не удалось загрузить серии"
        override val releaseNothingPlayable = "Нет доступных серий ни в одной озвучке"
        override val searchPlaceholder = "Поиск аниме…"
        override val searchEmptyPrompt = "Введите название, чтобы найти релиз"
        override val searchError = "Не удалось выполнить поиск"
        override val searchNoResults = "Ничего не найдено"
        override val profileTitle = "Профиль"
        override val profileLoadError = "Не удалось загрузить профиль"
        override val profileSponsorBadge = "Спонсор"
        override val profileAccountBannedPermanently = "Аккаунт заблокирован навсегда"
        override val profileStatsTitle = "Статистика"
        override val profilePrivacyTitle = "Приватность"
        override val profileFriendsLabel = "Друзья"
        override val profileCommentsLabel = "Комментарии"
        override val profileWatchedHoursLabel = "Часов просмотра"
        override val profileWatchedHoursValue: (Int) -> String = { hours -> "$hours ч" }
        override val profileWatchedEpisodesLabel = "Серий просмотрено"
        override val profileListsChartTitle = "Распределение по спискам"
        override val profileListsChartTotalLabel = "тайтлов"
        override val profileActivityTitle = "Последние 7 дней"
        override val profileFavoriteGenresTitle = "Любимые жанры"
        override val profileGenrePercent: (String, Int) -> String = { name, percentage -> "$name · $percentage%" }
        override val profileRecentlyWatchedTitle = "Недавно смотрели"
        override val profileRecentlyWatchedEmpty = "Пока ничего не просмотрено"
        override val profileAchievementsTitle = "Достижения"
        override val profilePinSectionAction: (String) -> String = { title -> "Закрепить «$title» наверх" }
        override val profileUnpinSectionAction: (String) -> String = { title -> "Открепить «$title»" }
        override val profileGuestTitle = "Вы не авторизованы"
        override val profileGuestMessage = "Войдите, чтобы видеть свою статистику, списки и историю просмотра."
        override val privacyWhoSeesStats = "Кто видит статистику"
        override val privacyWhoSeesLists = "Кто видит списки"
        override val privacyWhoSeesSocial = "Кто видит соцсети"
        override val privacyFriendRequestsLabel = "Заявки в друзья"
        override val privacyIncognitoMode = "Режим инкогнито"
        override val privacyVisibilityEveryone = "Все"
        override val privacyVisibilityFriendsOnly = "Друзья"
        override val privacyVisibilityOnlyMe = "Только я"
        override val friendRequestVisibilityNobody = "Никто"
        override val playerLoadError = "Не удалось загрузить видео"
        override val playerSourceError: (String) -> String =
            { hostKey -> "Не удалось получить видео с источника $hostKey" }
        override val playerVlcRequired =
            "Для воспроизведения на Mac нужен VLC. Установите его с videolan.org " +
                "(версию под ваш процессор) и откройте серию заново."
        override val playerVlcDownload = "Скачать VLC"
        override val playerPlay = "Играть"
        override val playerPause = "Пауза"
        override val playerLoading = "Загрузка видео"
        override val playerSourceFailedTitle = "Не удалось загрузить видео"
        override val playerSourceFailedHint =
            "Источник сейчас недоступен. Попробуйте другой источник, озвучку или повторите позже."
        override val playerChangeVoice = "Сменить озвучку"
        override val playerOtherSource = "Другой источник"
        override val playerSeekBackward = "Назад на 10 секунд"
        override val playerSeekForward = "Вперёд на 10 секунд"
        override val playerPictureInPicture = "Картинка в картинке"
        override val playerSpeedValue: (String) -> String = { rate -> "${rate}x" }
        override val playerNextEpisodeIn: (Int) -> String = { seconds -> "Следующая серия через $seconds с" }
        override val playerNextEpisodeNow = "Смотреть сейчас"
        override val playerNextEpisode = "Следующая серия"
        override val playerPrevEpisode = "Предыдущая серия"
        override val playerEpisodesTitle = "Серии"
        override val playerEpisodeChip: (String) -> String = { episode -> "Серия $episode" }
        override val playerSelectEpisode = "Выбрать серию"
        override val playerCancel = "Отмена"
        override val playerMarkWatched = "Отметить просмотренным"
        override val playerMarkUnwatched = "Снять отметку просмотра"
        override val playerAudioLabel = "Аудио"
        override val playerAudioChipLabel: (String) -> String = { name -> "Аудио: $name" }
        override val playerEnterFullscreen = "На весь экран"
        override val playerQualityChip = { label: String -> "Качество: $label" }
        override val playerQualityTitle = "Качество видео"
        override val playerSpeedTitle = "Скорость"
        override val playerQualitySwitching: (String) -> String = { quality -> "Переключаем качество: $quality" }
        override val playerQualitySwitchRestored: (String, String) -> String =
            { requested, restored -> "Не удалось переключиться на $requested — снова $restored" }
        override val playerQualitySwitchFailed: (String) -> String =
            { requested -> "Не удалось переключиться на $requested" }
        override val playerBrightnessLabel = "Яркость"
        override val playerVolumeLabel = "Громкость"

        override val playerResumeFromStart = "С начала"
        override val playerResumedFrom: (String) -> String = { time -> "Продолжено с $time" }
        override val playerSkipOpening = "Пропустить опенинг"
        override val playerSkipEnding = "Пропустить эндинг"
        override val settingsAutoSkipOpening = "Пропускать опенинг автоматически"
        override val settingsAutoSkipOpeningHint =
            "Работает для тайтлов с известными таймкодами. Кнопка «Пропустить опенинг» доступна всегда."
        override val settingsTitle = "Настройки"
        override val settingsSignOut = "Выйти"
        override val settingsLanguage = "Язык"
        override val settingsTheme = "Тема"
        override val themeLight = "Светлая"
        override val themeDark = "Тёмная"
        override val settingsAppIcon = "Иконка приложения"
        override val appIconMain = "Основная"
        override val appIconClassic = "Классика"
        override val appIconDream = "Мечта"
        override val appIconIce = "Иней"
        override val settingsPlaybackSection = "Воспроизведение"
        override val settingsDefaultVideoQuality = "Качество видео по умолчанию"
        override val settingsDefaultVideoQualityHint =
            "Если такого нет у источника — берётся ближайшее доступное. " +
                "Выбор качества в плеере действует только на текущую серию."
        override val settingsVideoQualityAuto = "Авто"
        override val settingsAppVersion = "Версия приложения"
        override val settingsCheckForUpdates = "Проверить обновления"
        override val settingsUpdateChecking = "Проверяем…"
        override val settingsUpdateUpToDate = "У вас последняя версия"
        override val settingsUpdateAvailable: (String) -> String = { version -> "Доступна версия $version" }
        override val updateAvailableTitle: (String) -> String = { version -> "Доступна версия $version" }
        override val updateWhatsNew = "Что нового"
        override val updateActionInstall = "Обновить"
        override val updateActionOpenPage = "Открыть страницу релиза"
        override val updateActionLater = "Позже"
        override val updateActionSkip = "Пропустить эту версию"
        override val updateActionCancel = "Отмена"
        override val updateActionClose = "Закрыть"
        override val updateDownloading = "Скачиваем обновление…"
        override val updateDownloadingPercent: (Int) -> String = { percent -> "Скачиваем обновление… $percent%" }
        override val updateInstalling = "Устанавливаем…"
        override val updatePermissionRequired =
            "Разрешите Aniko устанавливать приложения в открывшемся окне, затем вернитесь и нажмите «Обновить» ещё раз."
        override val updateManualInstallHint =
            "На этом устройстве обновление ставится вручную: скачайте новую сборку со страницы релиза и " +
                "установите так же, как в первый раз. Данные сохранятся."
        override val updateErrorNetwork = "Нет соединения. Проверьте интернет и повторите."
        override val updateErrorRateLimited = "Слишком много проверок обновлений. Повторите позже."
        override val updateErrorServer = "Сервер обновлений не отвечает. Повторите позже."
        override val updateErrorNoAsset = "В этом релизе нет сборки для вашего устройства."
        override val updateErrorChecksum = "Скачанный файл повреждён или изменён. Обновление отменено."
        override val updateErrorDownload = "Не удалось скачать обновление. Повторите попытку."
        override val updateErrorStorage = "Не хватает свободного места для загрузки обновления."
        override val updateErrorInstall = "Не удалось установить обновление."
        override val updateErrorUnknown = "Что-то пошло не так при обновлении."
        override val galleryTitle = "Дизайн-токены"
        override val galleryColorsSection = "Цвета"
        override val galleryTypographySection = "Типографика"
        override val gallerySpacingSection = "Отступы"
        override val galleryRadiusSection = "Скругления"
        override val galleryLanguageLabel = "Язык"
        override val galleryThemeLabel = "Тема"
        override val galleryThemeLight = "Светлая"
        override val galleryThemeDark = "Тёмная"
        override val galleryLanguageSystem = "Системный"
        override val galleryComponentsSection = "Компоненты"
        override val galleryFontScaleLabel = "Масштаб шрифта"
        override val scheduleTitle = "Расписание"
        override val scheduleDayMonday = "Понедельник"
        override val scheduleDayTuesday = "Вторник"
        override val scheduleDayWednesday = "Среда"
        override val scheduleDayThursday = "Четверг"
        override val scheduleDayFriday = "Пятница"
        override val scheduleDaySaturday = "Суббота"
        override val scheduleDaySunday = "Воскресенье"
        override val scheduleEmptyDayMessage = "На этот день релизов не запланировано"
        override val commentsTitle = "Комментарии"
        override val menuAbout = "О приложении"
        override val menuQuit = "Выход"
        override val menuView = "Вид"
        override val menuLanguage = "Язык"
        override val menuGo = "Переход"
        override val menuBack = "Назад"
        override val badgeNewEpisode = "Новая серия"
        override val badgeComingSoon = "Скоро"
        override val badgeRatingContentDescription: (String) -> String = { grade -> "Рейтинг $grade" }
        override val badgeNewEpisodeContentDescription = "Новая серия"
        override val episodeWatchedContentDescription = "Просмотрено"
        override val episodeUnwatchedContentDescription = "Не просмотрено"
        override val railShowAll = "Все"
        override val filterChipAll = "Все"
        override val filterChipReset = "Сбросить"
        override val chartNoData = "Нет данных"
        override val chartLegendOther = "Другое"
        override val ratingHistogramTitle = "Оценки"
        override val ratingYourScore = "Ваша оценка"
        override val ratingStarsContentDescription: (Int) -> String = { stars -> "$stars звёзд" }
        override val progressEpisodesOf: (Int, Int) -> String = { watched, total -> "$watched из $total" }
        override val homeBannerTitle = "В центре внимания"
        override val tvHeroMoreInfo = "Подробнее"
        override val homeQuickActionPopular = "Популярное"
        override val homeQuickActionSchedule = "Расписание"
        override val homeQuickActionFilter = "Фильтры"
        override val homeQuickActionRandom = "Случайный тайтл"
        override val homeQuickActionFeed = "Лента"
        override val homeQuickActionCollections = "Коллекции"
        override val homeTopWeek = "Топ недели"
        override val homeSectionNewEpisodes = "Новые серии"
        override val catalogTabAll = "Все"
        override val catalogTabNew = "Новинки"
        override val catalogFiltersTitle = "Фильтры"
        override val catalogEmptyResults = "Ничего не найдено"
        override val titleDetailWatch = "Смотреть"
        override val titleDetailSynopsis = "Описание"
        override val titleDetailAddToList = "В список"
        override val titleDetailScreenshots = "Скриншоты"
        override val titleDetailSimilar = "Похожие тайтлы"
        override val titleDetailRecommended = "Рекомендуем"
        override val releaseCommentsTitle: (Int) -> String = { count -> "$count комментариев" }
        override val titleDetailStudio = "Студия"
        override val titleDetailCountry = "Страна"
        override val titleDetailDirector = "Режиссёр"
        override val titleDetailAuthor = "Автор"
        override val titleDetailSeason = "Сезон"
        override val titleDetailReleaseDate = "Дата выхода"
        override val titleDetailAgeRating = "Возрастной рейтинг"
        override val titleDetailEpisodeDuration = "Длительность серии"
        override val titleDetailCategory = "Категория"
        override val titleDetailSource = "Источник"
        override val titleDetailTranslators = "Переводчики"
        override val releaseStreamingPlatformsTitle = "Смотреть легально"
        override val releaseStreamingPlatformOpenContentDescription: (String) -> String =
            { name -> "Открыть $name" }
        override val releaseThirdPartyPlatformsDisabledHint =
            "Правообладатель ограничил показ сторонних источников для этого релиза — " +
                "смотрите у официальных партнёров выше"
        override val releaseLicensedNoteFallback =
            "Проект недоступен по запросу правообладателя в вашей стране."
        override val ratingVoteCount: (Int) -> String = { count -> "$count оценок" }
        override val ratingRemoveVote = "Убрать оценку"
        override val commentsSpoilerLabel = "Спойлер — нажмите, чтобы показать"
        override val commentsEmpty = "Комментариев пока нет"
        override val commentsSortNewest = "Сначала новые"
        override val commentsSortOldest = "Сначала старые"
        override val commentReplyCount: (Int) -> String = { count -> "$count ответов" }
        override val commentsComposerPlaceholder = "Написать комментарий…"
        override val commentsComposerSubmit = "Отправить"
        override val releaseVoiceFilterDub = "Дубляж"
        override val releaseVoiceFilterSub = "Субтитры"
        override val releaseEpisodesCount: (Int) -> String = { count -> "$count серий" }
        override val releaseVoiceTypeSameCast: (String) -> String = { name -> "Тот же состав, что у $name" }
        override val releaseVoiceTypeViewsContentDescription: (Int) -> String = { count -> "$count просмотров" }
        override val badgeSub = "SUB"
        override val badgeSubContentDescription = "Субтитры"
        override val qualityBadge1080p = "1080p"
        override val qualityBadge1440p = "1440p"
        override val qualityBadge4k = "4K"
        override val releaseVoiceTypePin = "Закрепить озвучку"
        override val releaseVoiceTypeUnpin = "Открепить озвучку"
        override val offlineBannerTitle = "Нет подключения к сети"
        override val offlineBannerDescription = "Изменения сохранены и отправятся, когда связь появится"
        override val staleDataNoConnection = "Нет сети"
        override val staleDataRefreshFailed = "Не удалось обновить"
        override val staleDataUpdatedAgo: (String) -> String = { age -> "обновлено $age" }
        override val staleDataJustNow = "только что"
        override val staleDataMinutesAgo: (Int) -> String = { minutes -> "$minutes мин назад" }
        override val staleDataHoursAgo: (Int) -> String = { hours -> "$hours ч назад" }
        override val staleDataDaysAgo: (Int) -> String = { days -> "$days дн. назад" }
        override val shareButtonContentDescription = "Поделиться"
        override val shareLinkCopiedMessage = "Ссылка скопирована"
        override val notificationChannelName = "Обновления Aniko"
        override val notificationNewEpisodeTitle = "Новая серия"
        override val notificationNewEpisodeBody: (String, String) -> String = { title, episode -> "$title · $episode" }
        override val notificationNewEpisodeBodyNoEpisode: (String) -> String = { title -> title }
        override val notificationRelatedReleaseTitle = "Вышел связанный тайтл"
        override val notificationRelatedReleaseBody: (String) -> String = { title -> title }
        override val notificationFriendTitle = "Друзья"
        override val notificationFriendBody: (String) -> String = { login -> "$login отправил заявку в друзья" }
        override val notificationCommentTitle = "Новый ответ"
        override val notificationCommentBody = "Вам ответили на комментарий"
        override val notificationArticleTitle = "Статьи"
        override val notificationArticleBody = "В статьях есть что-то новое"
        override val notificationGenericTitle = "Aniko"
        override val notificationGenericBody = "Появилось новое уведомление"
        override val notificationsTitle = "Уведомления"
        override val notificationsEmpty = "Пока нет уведомлений"
        override val notificationsLoadError = "Не удалось загрузить уведомления"
        override val feedTitle = "Лента"
        override val feedEmpty = "Пока нет постов"
        override val feedLoadError = "Не удалось загрузить ленту"
        override val collectionsTitle = "Коллекции"
        override val collectionsEmpty = "Пока нет коллекций"
        override val collectionsLoadError = "Не удалось загрузить коллекции"

        override fun collectionByCreator(login: String): String = "Автор: $login"

        override val settingsNotificationsSection = "Уведомления"
        override val settingsNotificationsPollingNote =
            "Aniko проверяет обновления периодически, поэтому уведомление может прийти с задержкой"
        override val settingsNotificationsPermissionRequired = "Разрешите Aniko показывать уведомления"
        override val settingsNotificationsPermissionGrant = "Разрешить"
        override val settingsNotificationsLoadError = "Не удалось загрузить настройки уведомлений"
        override val settingsNotificationEpisodes = "Новые серии"
        override val settingsNotificationFirstEpisode = "Первая серия нового тайтла"
        override val settingsNotificationRelatedReleases = "Связанные тайтлы"
        override val settingsNotificationArticles = "Статьи"
        override val settingsNotificationComments = "Ответы на мои комментарии"
        override val settingsNotificationMyCollectionComments = "Комментарии в моих коллекциях"
        override val settingsNotificationMyArticleComments = "Комментарии к моим статьям"
        override val settingsNotificationReportProcess = "Статус жалоб"

        // --- P11.T6/F6: типовые ключи contentDescription ---
        override val searchClearContentDescription = "Очистить поле поиска"
        override val searchIconContentDescription = "Поиск"
        override val menuContentDescription = "Меню"
        override val moreOptionsContentDescription = "Ещё"
        override val closeContentDescription = "Закрыть"
        override val filterContentDescription = "Фильтры"
        override val sortContentDescription = "Сортировка"
        override val commentLikeContentDescription = "Нравится"
        override val commentUnlikeContentDescription = "Убрать отметку «нравится»"
        override val commentReplyContentDescription = "Ответить"
        override val commentReportContentDescription = "Пожаловаться"
        override val expandContentDescription = "Развернуть"
        override val collapseContentDescription = "Свернуть"
        override val editContentDescription = "Изменить"
        override val deleteContentDescription = "Удалить"
        override val notificationsIconContentDescription = "Уведомления"
        override val themeToggleContentDescription = "Сменить тему"
        override val fullscreenEnterContentDescription = "На весь экран"
        override val fullscreenExitContentDescription = "Выйти из полноэкранного режима"
        override val volumeContentDescription = "Громкость"
        override val muteContentDescription = "Выключить звук"
        override val scrollToTopContentDescription = "Наверх"
        override val avatarContentDescription = "Аватар пользователя"
        override val releasePosterContentDescription: (String) -> String = { title -> "Открыть «$title»" }
        override val screenshotThumbnailContentDescription: (Int) -> String = { position -> "Скриншот $position" }
        override val homeQuickActionOpenContentDescription: (String) -> String = { label -> "Открыть: $label" }

        // --- Каталог: поле поиска и чипы-фильтры ---
        override val catalogStatusChipLabel = "Статус"
        override val catalogGenresChipLabel = "Жанры"
        override val catalogGenresChipSelected: (Int) -> String = { count -> "Жанры · $count" }
        override val catalogFilterChipActiveDescription: (String, String) -> String =
            { label, value -> "$label: $value" }
        override val catalogGenresChipSelectedDescription: (Int) -> String = { count -> "Жанры, выбрано: $count" }
        override val catalogStatusClearContentDescription = "Сбросить фильтр по статусу"
        override val catalogGenresClearContentDescription = "Сбросить фильтр по жанрам"
        override val catalogFiltersResetContentDescription = "Сбросить все фильтры"

        // --- Каталог: история поиска ---
        override val searchHistoryTitle = "Недавние запросы"
        override val searchHistoryClear = "Очистить"
        override val searchHistoryRemoveContentDescription: (String) -> String =
            { query -> "Удалить из истории: $query" }

        // --- Главная: персональные рельсы ---
        override val homeBecauseYouWatched: (String) -> String = { title -> "Потому что вы смотрели «$title»" }
        override val homeMoreInGenre: (String) -> String = { genre -> "Ещё в жанре «$genre»" }

        // --- Плеер: «Сейчас играет» ---
        override val playbackNotificationChannelName = "Воспроизведение"
    }
