package com.aniko.ui.i18n

/**
 * Английская локализация — `defaultLanguageTag` для Lyricist (см. `ProvideAppStrings.kt`) и
 * язык, в котором изначально писались ключи `Strings` (Фаза 2 плана, P2.T9).
 *
 * Терминология Anixart переведена в духе обычного стриминг-приложения: «озвучка» → Dub,
 * статусы списка — Watching/Plan to Watch/Completed/On Hold/Dropped (см. KDoc
 * `com.aniko.model.ListStatus`, где статусы уже описаны по-английски в комментариях).
 */
val EnStrings: Strings =
    object : Strings {
        override val commonRetry = "Retry"
        override val commonLoading = "Loading"
        override val commonErrorNoConnection = "No connection to the server"
        override val commonErrorUnauthorized = "Sign-in required"
        override val commonAccountBanned = "Account is banned"
        override val commonAddToFavorites = "Add to favorites"
        override val commonRemoveFromFavorites = "Remove from favorites"
        override val commonFavoriteBadge = "In favorites"
        override val brand = "Aniko"
        override val navHome = "Home"
        override val navCatalog = "Catalog"
        override val navLibrary = "My Lists"
        override val navSchedule = "Schedule"
        override val navTv = "TV"
        override val navProfile = "Profile"
        override val sessionExpiredMessage = "Session expired, please sign in again"
        override val backContentDescription = "Back"
        override val tvTopotoonBadge = "Anime • 24/7"
        override val tvTopotoonDescription =
            "A 24/7 channel with iconic anime series and major new releases from Japan and China."
        override val tvWatchOnDeep = "Watch on deep"
        override val tvProviderNote = "Official stream on deep. A subscription to the service is required."
        override val tvGuideTitle = "TV Guide"
        override val tvGuideYesterday = "Yesterday"
        override val tvGuideToday = "Today"
        override val tvGuideTomorrow = "Tomorrow"
        override val tvGuideNow = "On air"
        override val tvGuideEmpty = "The guide for this day has not been published yet."
        override val tvGuideError = "Could not load the TV guide. Check your connection and try again."
        override val tvGuideLocalTime = "Local time • Source: deep"
        override val listStatusWatching = "Watching"
        override val listStatusPlanned = "Plan to Watch"
        override val listStatusCompleted = "Completed"
        override val listStatusOnHold = "On Hold"
        override val listStatusDropped = "Dropped"
        override val listStatusShortWatching = "W"
        override val listStatusShortPlanned = "P"
        override val listStatusShortOnHold = "H"
        override val listStatusShortDropped = "D"
        override val loginTitle = "Sign in"
        override val loginLoginLabel = "Username"
        override val loginPasswordLabel = "Password"
        override val loginSubmit = "Sign in"
        override val loginShowPassword = "Show password"
        override val loginHidePassword = "Hide password"
        override val loginGenericError = "Couldn't sign in, please try again"
        override val loginInvalidLogin = "Invalid username"
        override val loginInvalidPassword = "Invalid password"
        override val loginRegisterAction = "Sign up"
        override val loginAnixartCredentialsNote = "Anixart account credentials are used"
        override val loginTvQrAction = "Sign in with QR code"
        override val tvPairingTitle = "Sign in on TV"
        override val tvPairingScanInstruction =
            "Open Aniko on your phone → Settings → Sign in on TV, then scan this code"
        override val tvPairingSameWifi = "Both devices must be on the same Wi-Fi network"
        override val tvPairingCodeLabel = "Check that this code matches your phone"
        override val tvPairingQrDescription = "QR code for signing in on TV"
        override val tvPairingRefresh = "Refresh QR code"
        override val tvPairingBackToPassword = "Use username and password"
        override val tvPairingWaiting = "Waiting for confirmation on your phone…"
        override val tvPairingExpired = "QR code expired. Refresh it and scan again"
        override val tvPairingError = "Couldn't start local sign-in. Check Wi-Fi and try again"
        override val tvPairingAccepted = "Sign-in confirmed"
        override val tvPairingRetry = "Try again"
        override val settingsTvPairing = "Sign in on TV"
        override val settingsTvPairingHint = "Scan the QR code on Android TV and confirm this account"
        override val phonePairingScannerHint = "Point the camera at the QR code on your TV"
        override val phonePairingCameraPermission = "Camera access is needed to scan the TV QR code"
        override val phonePairingCameraPermissionAction = "Allow camera"
        override val phonePairingConfirmTitle = "Confirm sign-in on TV"
        override val phonePairingConfirmHint =
            "Your current Aniko account will be signed in on the TV. No password is shown or transferred."
        override val phonePairingCodeLabel = "Check that this code matches your TV"
        override val phonePairingConfirmAction = "Confirm sign-in"
        override val phonePairingSending = "Securely signing in…"
        override val phonePairingSuccessTitle = "TV signed in"
        override val phonePairingSuccessHint = "You can return to watching on the TV"
        override val phonePairingDone = "Done"
        override val phonePairingRescan = "Scan another QR code"
        override val phonePairingRetry = "Try again"
        override val phonePairingInvalidQr = "This QR code is not an Aniko TV sign-in code"
        override val phonePairingExpired = "This QR code has expired. Refresh it on the TV"
        override val phonePairingNetworkError =
            "Couldn't reach the TV. Check that both devices are on the same Wi-Fi network"
        override val phonePairingRejected = "The TV rejected the request. Refresh the QR code and try again"
        override val phonePairingUnauthorized = "Sign in on this phone before connecting a TV"
        override val phonePairingUnavailable = "Camera sign-in is unavailable on this device"

        override fun tvPairingRemaining(seconds: Int): String = "Expires in $seconds s"

        override val registerTitle = "Sign up"
        override val registerEmailLabel = "Email"
        override val registerConfirmPasswordLabel = "Confirm password"
        override val registerSubmit = "Sign up"
        override val registerBackToLogin = "Back to sign in"
        override val registerPasswordMismatch = "Passwords do not match"
        override val registerCodeSentFormat: (email: String) -> String =
            { email -> "A confirmation code was sent to $email" }
        override val registerCodeResent = "The code was sent again"
        override val registerCodeSpamHint = "The email with the code may land in Spam — check that folder"
        override val registerCodeLabel = "Confirmation code"
        override val registerVerifySubmit = "Confirm"
        override val registerResendCode = "Resend code"
        override val registerInvalidLogin = "Invalid username"
        override val registerInvalidEmail = "Invalid email"
        override val registerInvalidPassword = "Invalid password"
        override val registerLoginTaken = "This username is already taken"
        override val registerEmailTaken = "This email is already registered"
        override val registerCodeAlreadySent = "The code has already been sent, check your inbox"
        override val registerCodeCannotSend = "Couldn't send the code, try again later"
        override val registerEmailDisallowed = "Email service is not allowed"
        override val registerTooManyRegistrations = "Too many sign up attempts, try again later"
        override val registerGenericError = "Couldn't sign up, please try again"
        override val registerInvalidCode = "Invalid code"
        override val registerCodeExpired = "The code has expired, request a new one"
        override val homeContinueWatching = "Continue Watching"
        override val homeSectionLoadError = "Couldn't load"

        override val homeGreetingMorning = "Good morning"
        override val homeGreetingDay = "Good afternoon"
        override val homeGreetingEvening = "Good evening"
        override val homeGreetingNight = "Good night"

        override val catalogMetaFormat: (episodes: Int, rating: String) -> String = { ep, r -> "$ep ep · ★ $r" }
        override val libraryTabFavorites = "Favorites"
        override val libraryTabHistory = "History"
        override val libraryEmptyStatus = "List is empty"
        override val libraryEmptyFavorites = "No favorites yet"
        override val libraryEmptyHistory = "Watch history is empty"
        override val libraryLoadError = "Couldn't load the list"
        override val libraryRemoveFromList = "Remove from list"
        override val libraryRemoveFromHistory = "Remove from history"
        override val libraryMoveToStatus: (String) -> String = { status -> "Move to “$status”" }
        override val libraryTabCountFormat: (String, Int) -> String = { title, count -> "$title ($count)" }
        override val libraryShowAsGrid = "Show as grid"
        override val libraryShowAsList = "Show as list"
        override val libraryReverseSort = "Reverse order"
        override val libraryItemsCountFormat: (Int) -> String = { count -> "$count titles" }
        override val releaseInfoYear = "Year"
        override val releaseInfoStatus = "Status"
        override val releaseInfoEpisodesLabel = "Episodes"
        override val releaseInfoRating = "Rating"
        override val releaseSectionVoiceType = "Dub"
        override val releaseSectionSource = "Source"
        override val releaseSectionEpisodesList = "Episode list"
        override val releaseEpisodeFallbackName: (Int) -> String = { position -> "Episode $position" }
        override val releaseStatusAnnounce = "Announced"
        override val releaseStatusOngoing = "Ongoing"
        override val releaseStatusFinished = "Finished"
        override val releaseLoadError = "Couldn't load the title"
        override val releaseDetailsLoadError = "Couldn't load additional details"
        override val releaseEpisodesLoadError = "Couldn't load episodes"
        override val releaseNothingPlayable = "No episodes available in any voice-over"
        override val searchPlaceholder = "Search anime…"
        override val searchEmptyPrompt = "Enter a title to find a release"
        override val searchError = "Search failed"
        override val searchNoResults = "No results found"
        override val profileTitle = "Profile"
        override val profileLoadError = "Couldn't load profile"
        override val profileSponsorBadge = "Sponsor"
        override val profileAccountBannedPermanently = "Account is permanently banned"
        override val profileStatsTitle = "Statistics"
        override val profilePrivacyTitle = "Privacy"
        override val profileFriendsLabel = "Friends"
        override val profileCommentsLabel = "Comments"
        override val profileWatchedHoursLabel = "Hours watched"
        override val profileWatchedHoursValue: (Int) -> String = { hours -> "$hours h" }
        override val profileWatchedEpisodesLabel = "Episodes watched"
        override val profileListsChartTitle = "Lists breakdown"
        override val profileListsChartTotalLabel = "titles"
        override val profileActivityTitle = "Last 7 days"
        override val profileFavoriteGenresTitle = "Favorite genres"
        override val profileGenrePercent: (String, Int) -> String = { name, percentage -> "$name · $percentage%" }
        override val profileRecentlyWatchedTitle = "Recently watched"
        override val profileRecentlyWatchedEmpty = "Nothing watched yet"
        override val profileAchievementsTitle = "Achievements"
        override val profilePinSectionAction: (String) -> String = { title -> "Pin \"$title\" to top" }
        override val profileUnpinSectionAction: (String) -> String = { title -> "Unpin \"$title\"" }
        override val profileGuestTitle = "You're not signed in"
        override val profileGuestMessage = "Sign in to see your statistics, lists and watch history."
        override val privacyWhoSeesStats = "Who can see statistics"
        override val privacyWhoSeesLists = "Who can see lists"
        override val privacyWhoSeesSocial = "Who can see social links"
        override val privacyFriendRequestsLabel = "Friend requests"
        override val privacyIncognitoMode = "Incognito mode"
        override val privacyVisibilityEveryone = "Everyone"
        override val privacyVisibilityFriendsOnly = "Friends"
        override val privacyVisibilityOnlyMe = "Only me"
        override val friendRequestVisibilityNobody = "Nobody"
        override val playerLoadError = "Couldn't load video"
        override val playerSourceError: (String) -> String = { hostKey -> "Couldn't get video from source $hostKey" }
        override val playerVlcRequired =
            "Playing video on Mac needs VLC. Install it from videolan.org " +
                "(a build for your processor), then open the episode again."
        override val playerVlcDownload = "Download VLC"
        override val playerPlay = "Play"
        override val playerPause = "Pause"
        override val playerLoading = "Loading video"
        override val playerSourceFailedTitle = "Couldn't load the video"
        override val playerSourceFailedHint =
            "The source is unavailable right now. Try another source or voice-over, or retry later."
        override val playerChangeVoice = "Change voice-over"
        override val playerOtherSource = "Other source"
        override val playerSeekBackward = "Rewind 10 seconds"
        override val playerSeekForward = "Forward 10 seconds"
        override val playerPictureInPicture = "Picture in picture"
        override val playerSpeedValue: (String) -> String = { rate -> "${rate}x" }
        override val playerNextEpisodeIn: (Int) -> String = { seconds -> "Next episode in ${seconds}s" }
        override val playerNextEpisodeNow = "Watch now"
        override val playerNextEpisode = "Next episode"
        override val playerPrevEpisode = "Previous episode"
        override val playerEpisodesTitle = "Episodes"
        override val playerEpisodeChip: (String) -> String = { episode -> "Episode $episode" }
        override val playerSelectEpisode = "Select episode"
        override val playerCancel = "Cancel"
        override val playerMarkWatched = "Mark as watched"
        override val playerMarkUnwatched = "Mark as unwatched"
        override val playerAudioLabel = "Audio"
        override val playerAudioChipLabel: (String) -> String = { name -> "Audio: $name" }
        override val playerEnterFullscreen = "Fullscreen"
        override val playerQualityChip = { label: String -> "Quality: $label" }
        override val playerQualityTitle = "Video quality"
        override val playerSpeedTitle = "Speed"
        override val playerQualitySwitching: (String) -> String = { quality -> "Switching quality: $quality" }
        override val playerQualitySwitchRestored: (String, String) -> String =
            { requested, restored -> "Couldn't switch to $requested — back to $restored" }
        override val playerQualitySwitchFailed: (String) -> String = { requested -> "Couldn't switch to $requested" }
        override val playerBrightnessLabel = "Brightness"
        override val playerVolumeLabel = "Volume"

        override val playerResumeFromStart = "From start"
        override val playerResumedFrom: (String) -> String = { time -> "Resumed from $time" }
        override val playerSkipOpening = "Skip intro"
        override val playerSkipEnding = "Skip credits"
        override val settingsAutoSkipOpening = "Skip intros automatically"
        override val settingsAutoSkipOpeningHint =
            "Works for titles with known intro timestamps. The Skip intro button is always available."
        override val settingsTitle = "Settings"
        override val settingsSignOut = "Sign out"
        override val settingsLanguage = "Language"
        override val settingsTheme = "Theme"
        override val themeLight = "Light"
        override val themeDark = "Dark"
        override val settingsAppIcon = "App icon"
        override val appIconMain = "Main"
        override val appIconClassic = "Classic"
        override val appIconDream = "Dream"
        override val appIconIce = "Ice"
        override val settingsPlaybackSection = "Playback"
        override val settingsDefaultVideoQuality = "Default video quality"
        override val settingsDefaultVideoQualityHint =
            "If the source doesn't have it, the closest available quality is used. " +
                "Changing quality in the player only affects the current episode."
        override val settingsVideoQualityAuto = "Auto"
        override val settingsAppVersion = "App version"
        override val settingsCheckForUpdates = "Check for updates"
        override val settingsUpdateChecking = "Checking…"
        override val settingsUpdateUpToDate = "You have the latest version"
        override val settingsUpdateAvailable: (String) -> String = { version -> "Version $version is available" }
        override val updateAvailableTitle: (String) -> String = { version -> "Version $version is available" }
        override val updateWhatsNew = "What's new"
        override val updateActionInstall = "Update"
        override val updateActionOpenPage = "Open release page"
        override val updateActionLater = "Later"
        override val updateActionSkip = "Skip this version"
        override val updateActionCancel = "Cancel"
        override val updateActionClose = "Close"
        override val updateDownloading = "Downloading the update…"
        override val updateDownloadingPercent: (Int) -> String = { percent -> "Downloading the update… $percent%" }
        override val updateInstalling = "Installing…"
        override val updatePermissionRequired =
            "Allow Aniko to install apps in the window that just opened, then come back and tap Update again."
        override val updateManualInstallHint =
            "On this device the update is installed manually: download the new build from the release page and " +
                "install it the same way as before. Your data is kept."
        override val updateErrorNetwork = "No connection. Check your internet and try again."
        override val updateErrorRateLimited = "Too many update checks. Please try again later."
        override val updateErrorServer = "The update server is not responding. Please try again later."
        override val updateErrorNoAsset = "This release has no build for your device."
        override val updateErrorChecksum =
            "The downloaded file is damaged or was tampered with. The update was cancelled."
        override val updateErrorDownload = "Couldn't download the update. Please try again."
        override val updateErrorStorage = "Not enough free space to download the update."
        override val updateErrorInstall = "The update could not be installed."
        override val updateErrorUnknown = "Something went wrong while updating."
        override val galleryTitle = "Design tokens"
        override val galleryColorsSection = "Colors"
        override val galleryTypographySection = "Typography"
        override val gallerySpacingSection = "Spacing"
        override val galleryRadiusSection = "Corner radius"
        override val galleryLanguageLabel = "Language"
        override val galleryThemeLabel = "Theme"
        override val galleryThemeLight = "Light"
        override val galleryThemeDark = "Dark"
        override val galleryLanguageSystem = "System"
        override val galleryComponentsSection = "Components"
        override val galleryFontScaleLabel = "Font scale"
        override val scheduleTitle = "Schedule"
        override val scheduleDayMonday = "Monday"
        override val scheduleDayTuesday = "Tuesday"
        override val scheduleDayWednesday = "Wednesday"
        override val scheduleDayThursday = "Thursday"
        override val scheduleDayFriday = "Friday"
        override val scheduleDaySaturday = "Saturday"
        override val scheduleDaySunday = "Sunday"
        override val scheduleEmptyDayMessage = "No releases scheduled for this day"
        override val commentsTitle = "Comments"
        override val menuAbout = "About"
        override val menuQuit = "Quit"
        override val menuView = "View"
        override val menuLanguage = "Language"
        override val menuGo = "Go"
        override val menuBack = "Back"
        override val badgeNewEpisode = "New episode"
        override val badgeComingSoon = "Coming soon"
        override val badgeRatingContentDescription: (String) -> String = { grade -> "Rating $grade" }
        override val badgeNewEpisodeContentDescription = "New episode"
        override val episodeWatchedContentDescription = "Watched"
        override val episodeUnwatchedContentDescription = "Not watched"
        override val railShowAll = "Show all"
        override val filterChipAll = "All"
        override val filterChipReset = "Reset"
        override val chartNoData = "No data"
        override val chartLegendOther = "Other"
        override val ratingHistogramTitle = "Ratings"
        override val ratingYourScore = "Your rating"
        override val ratingStarsContentDescription: (Int) -> String = { stars -> "$stars stars" }
        override val progressEpisodesOf: (Int, Int) -> String = { watched, total -> "$watched of $total" }
        override val homeBannerTitle = "Featured"
        override val tvHeroMoreInfo = "More info"
        override val homeQuickActionPopular = "Popular"
        override val homeQuickActionSchedule = "Schedule"
        override val homeQuickActionFilter = "Filters"
        override val homeQuickActionRandom = "Random Title"
        override val homeQuickActionFeed = "Feed"
        override val homeQuickActionCollections = "Collections"
        override val homeTopWeek = "Top This Week"
        override val homeSectionNewEpisodes = "New Episodes"
        override val catalogTabAll = "All"
        override val catalogTabNew = "New Arrivals"
        override val catalogFiltersTitle = "Filters"
        override val catalogEmptyResults = "Nothing found"
        override val titleDetailWatch = "Watch"
        override val titleDetailSynopsis = "Synopsis"
        override val titleDetailAddToList = "Add to list"
        override val titleDetailScreenshots = "Screenshots"
        override val titleDetailSimilar = "Similar Titles"
        override val titleDetailRecommended = "Recommended"
        override val releaseCommentsTitle: (Int) -> String = { count -> "$count comments" }
        override val titleDetailStudio = "Studio"
        override val titleDetailCountry = "Country"
        override val titleDetailDirector = "Director"
        override val titleDetailAuthor = "Author"
        override val titleDetailSeason = "Season"
        override val titleDetailReleaseDate = "Release Date"
        override val titleDetailAgeRating = "Age Rating"
        override val titleDetailEpisodeDuration = "Episode Duration"
        override val titleDetailCategory = "Category"
        override val titleDetailSource = "Source"
        override val titleDetailTranslators = "Translators"
        override val releaseStreamingPlatformsTitle = "Watch legally"
        override val releaseStreamingPlatformOpenContentDescription: (String) -> String =
            { name -> "Open $name" }
        override val releaseThirdPartyPlatformsDisabledHint =
            "The rights holder has restricted third-party sources for this title — " +
                "watch it with the official partners above"
        override val releaseLicensedNoteFallback =
            "This title is unavailable in your country at the request of the rights holder."
        override val ratingVoteCount: (Int) -> String = { count -> "$count ratings" }
        override val ratingRemoveVote = "Remove rating"
        override val commentsSpoilerLabel = "Spoiler — tap to reveal"
        override val commentsEmpty = "No comments yet"
        override val commentsSortNewest = "Newest first"
        override val commentsSortOldest = "Oldest first"
        override val commentReplyCount: (Int) -> String = { count -> "$count replies" }
        override val commentsComposerPlaceholder = "Write a comment…"
        override val commentsComposerSubmit = "Post"
        override val releaseVoiceFilterDub = "Dubs"
        override val releaseVoiceFilterSub = "Subs"
        override val releaseEpisodesCount: (Int) -> String = { count -> "$count episodes" }
        override val releaseVoiceTypeSameCast: (String) -> String = { name -> "Same crew as $name" }
        override val releaseVoiceTypeViewsContentDescription: (Int) -> String = { count -> "$count views" }
        override val badgeSub = "SUB"
        override val badgeSubContentDescription = "Subtitles"
        override val qualityBadge1080p = "1080p"
        override val qualityBadge1440p = "1440p"
        override val qualityBadge4k = "4K"
        override val releaseVoiceTypePin = "Pin voice type"
        override val releaseVoiceTypeUnpin = "Unpin voice type"
        override val offlineBannerTitle = "No internet connection"
        override val offlineBannerDescription = "Your changes are saved and will sync once you are back online"
        override val staleDataNoConnection = "No connection"
        override val staleDataRefreshFailed = "Couldn't refresh"
        override val staleDataUpdatedAgo: (String) -> String = { age -> "updated $age" }
        override val staleDataJustNow = "just now"
        override val staleDataMinutesAgo: (Int) -> String = { minutes -> "$minutes min ago" }
        override val staleDataHoursAgo: (Int) -> String = { hours -> "$hours h ago" }
        override val staleDataDaysAgo: (Int) -> String = { days -> "$days d ago" }
        override val shareButtonContentDescription = "Share"
        override val shareLinkCopiedMessage = "Link copied"
        override val notificationChannelName = "Aniko updates"
        override val notificationNewEpisodeTitle = "New episode"
        override val notificationNewEpisodeBody: (String, String) -> String = { title, episode -> "$title · $episode" }
        override val notificationNewEpisodeBodyNoEpisode: (String) -> String = { title -> title }
        override val notificationRelatedReleaseTitle = "Related title released"
        override val notificationRelatedReleaseBody: (String) -> String = { title -> title }
        override val notificationFriendTitle = "Friends"
        override val notificationFriendBody: (String) -> String = { login -> "$login sent you a friend request" }
        override val notificationCommentTitle = "New reply"
        override val notificationCommentBody = "Someone replied to your comment"
        override val notificationArticleTitle = "Articles"
        override val notificationArticleBody = "There is something new in articles"
        override val notificationGenericTitle = "Aniko"
        override val notificationGenericBody = "You have a new notification"
        override val notificationsTitle = "Notifications"
        override val notificationsEmpty = "No notifications yet"
        override val notificationsLoadError = "Could not load notifications"
        override val feedTitle = "Feed"
        override val feedEmpty = "No posts yet"
        override val feedLoadError = "Could not load the feed"
        override val collectionsTitle = "Collections"
        override val collectionsEmpty = "No collections yet"
        override val collectionsLoadError = "Could not load collections"

        override fun collectionByCreator(login: String): String = "By $login"

        override val settingsNotificationsSection = "Notifications"
        override val settingsNotificationsPollingNote =
            "Aniko checks for updates periodically, so a notification may arrive with a delay"
        override val settingsNotificationsPermissionRequired = "Allow Aniko to show notifications"
        override val settingsNotificationsPermissionGrant = "Allow"
        override val settingsNotificationsLoadError = "Could not load notification settings"
        override val settingsNotificationEpisodes = "New episodes"
        override val settingsNotificationFirstEpisode = "First episode of a new title"
        override val settingsNotificationRelatedReleases = "Related titles"
        override val settingsNotificationArticles = "Articles"
        override val settingsNotificationComments = "Replies to my comments"
        override val settingsNotificationMyCollectionComments = "Comments in my collections"
        override val settingsNotificationMyArticleComments = "Comments on my articles"
        override val settingsNotificationReportProcess = "Report status"

        // --- P11.T6/F6: generic contentDescription keys ---
        override val searchClearContentDescription = "Clear search"
        override val searchIconContentDescription = "Search"
        override val menuContentDescription = "Menu"
        override val moreOptionsContentDescription = "More options"
        override val closeContentDescription = "Close"
        override val filterContentDescription = "Filters"
        override val sortContentDescription = "Sort"
        override val commentLikeContentDescription = "Like"
        override val commentUnlikeContentDescription = "Remove like"
        override val commentReplyContentDescription = "Reply"
        override val commentReportContentDescription = "Report"
        override val expandContentDescription = "Expand"
        override val collapseContentDescription = "Collapse"
        override val editContentDescription = "Edit"
        override val deleteContentDescription = "Delete"
        override val notificationsIconContentDescription = "Notifications"
        override val themeToggleContentDescription = "Toggle theme"
        override val fullscreenEnterContentDescription = "Enter fullscreen"
        override val fullscreenExitContentDescription = "Exit fullscreen"
        override val volumeContentDescription = "Volume"
        override val muteContentDescription = "Mute"
        override val scrollToTopContentDescription = "Scroll to top"
        override val avatarContentDescription = "User avatar"
        override val releasePosterContentDescription: (String) -> String = { title -> "Open “$title”" }
        override val screenshotThumbnailContentDescription: (Int) -> String = { position -> "Screenshot $position" }
        override val homeQuickActionOpenContentDescription: (String) -> String = { label -> "Open $label" }

        // --- Catalog toolbar: search field + filter chips ---
        override val catalogStatusChipLabel = "Status"
        override val catalogGenresChipLabel = "Genres"
        override val catalogGenresChipSelected: (Int) -> String = { count -> "Genres · $count" }
        override val catalogFilterChipActiveDescription: (String, String) -> String =
            { label, value -> "$label: $value" }
        override val catalogGenresChipSelectedDescription: (Int) -> String = { count -> "Genres, $count selected" }
        override val catalogStatusClearContentDescription = "Clear status filter"
        override val catalogGenresClearContentDescription = "Clear genre filter"
        override val catalogFiltersResetContentDescription = "Reset all filters"

        // --- Catalog: search history ---
        override val searchHistoryTitle = "Recent searches"
        override val searchHistoryClear = "Clear"
        override val searchHistoryRemoveContentDescription: (String) -> String =
            { query -> "Remove from history: $query" }

        // --- Home: personal rails ---
        override val homeBecauseYouWatched: (String) -> String = { title -> "Because you watched $title" }
        override val homeMoreInGenre: (String) -> String = { genre -> "More $genre" }

        // --- Player: Now Playing ---
        override val playbackNotificationChannelName = "Playback"
    }
