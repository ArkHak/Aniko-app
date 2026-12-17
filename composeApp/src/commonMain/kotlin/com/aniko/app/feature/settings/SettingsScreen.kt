package com.aniko.app.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.buildinfo.BuildInfo
import com.aniko.app.di.AppIconHelper
import com.aniko.app.feature.pairing.isPhoneTvPairingSupported
import com.aniko.app.feature.update.UpdateSettingsItem
import com.aniko.data.playerpreferences.PlayerPreferencesStore
import com.aniko.data.theme.AppIconStore
import com.aniko.player.PREFERRED_QUALITY_HEIGHTS
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.component.AnixLanguagePicker
import com.aniko.ui.component.AnixThemePicker
import com.aniko.ui.component.ChipRow
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.testing.AnixTestTags
import com.aniko.ui.theme.AnixThemeTokens
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Прозрачность текста строки «Версия приложения» — служебная сноска внизу настроек, не должна
 * конкурировать с обычными пунктами (поверх `onSurfaceVariant`, контраст осознанно ниже AA —
 * декоративная информация, не интерактивный элемент).
 */
private const val APP_VERSION_TEXT_ALPHA = 0.6f

/**
 * Экран настроек: уведомления, переключатель языка (P5.T9 — канонический
 * дом переключателя языка; с 2026-09-08 единственный — desktop-дубль в `sidebarFooter`
 * `AdaptiveScaffold` удалён по запросу пользователя: обрезался на малой высоте сайдбара),
 * переключатель темы и выход из аккаунта.
 *
 * Пункт «Дизайн-токены» (вход в `TokenGalleryScreen`) убран отсюда по запросу пользователя
 * (2026-09-21). Сам экран-галерея и его маршрут остаются в коде и навграфе, но из UI больше
 * недостижимы.
 *
 * P13.T2 (сверка с мокапом Claude Design) убрала отсюда два пункта:
 * - «Мой профиль» — раньше этот экран был вкладкой таб-бара и открывал профиль сам, теперь
 *   наоборот: [com.aniko.app.feature.profile.ProfileScreen] стал вкладкой, а этот экран открывается
 *   ИЗ него (шестерёнка в его `TopAppBar`) — обратная навигация сюда через «Мой профиль» была бы
 *   бессмысленным циклом. Это решение остаётся в силе.
 * - переключатель темы (`AnixThemePicker`) — физически переехал в `ProfileScreen.kt` под мокап
 *   Claude Design. **Живой фидбек пользователя (2026-09-11) развернул именно эту часть решения**:
 *   тема вернулась сюда, на своё место рядом с языком ([languageTag]/[onLanguageTagChange]) —
 *   [themeMode]/[onThemeModeChange] снова параметры этого экрана, `AnixThemePicker` снова
 *   рисуется здесь (см. [SettingsPickerListItem] ниже, тот же паттерн, что у пункта языка).
 *
 * Из-за первого пункта экран больше не таб-рут — теперь это дочерний маршрут со своим `TopAppBar`
 * (заголовок + кнопка «назад» на [onBack]), тем же паттерном, что [NotificationSettingsScreen]/
 * `TokenGalleryScreen`.
 *
 * **Раздел «Воспроизведение» (default-video-quality).** «Качество видео по умолчанию» (Авто/1080p/
 * 720p/480p/360p) пишется прямо в [PlayerPreferencesStore] (тот же приём, что `AppIconStore` ниже:
 * настройка без своей ViewModel-логики). Она применяется при старте воспроизведения, а выбор
 * качества внутри плеера её не перезаписывает.
 *
 * Язык и тема читаются/пишутся через параметры экрана ([languageTag]/[onLanguageTagChange],
 * [themeMode]/[onThemeModeChange]), а не через свой Koin-инжект `LocaleStore`/`ThemeStore` внутри
 * `SettingsViewModel` — экран остаётся тонким прокси без собственного стейта (см. критерий
 * миграции на MVI-контракт в журнале Фазы 5: `SettingsViewModel` НЕ мигрирует).
 */
@Suppress("LongParameterList", "LongMethod") // 8 опциональных колбэков/параметров одного плоского
// экрана без собственного стейта (см. KDoc выше про критерий немиграции на MVI) — группировка
// в data class ради обхода линта добавила бы косвенность без пользы для читаемости; тело —
// линейный плоский список пунктов (ListItem), разбиение на приватную функцию-прокси добавило бы
// косвенность ради счётчика строк (тот же случай, что WatchAndFavoriteRow в ReleaseHeaderSection).
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNotificationsClick: () -> Unit = {},
    onTvPairingClick: () -> Unit = {},
    languageTag: String? = null,
    onLanguageTagChange: (String?) -> Unit = {},
    themeMode: String? = null,
    onThemeModeChange: (String?) -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val strings = LocalStrings.current
    val dimens = AnixThemeTokens.dimens
    val appIconStore = koinInject<AppIconStore>()
    val appIconHelper = koinInject<AppIconHelper>()
    val playerPreferences = koinInject<PlayerPreferencesStore>()
    val preferredQualityHeight by playerPreferences.preferredQualityHeight.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.testTag(AnixTestTags.SETTINGS_SCREEN_ROOT),
        topBar = { SettingsTopBar(onBack = onBack) },
    ) { innerPadding ->
        // Подтверждено на устройстве (Фаза 11, T9): M3 ListItem не сливает headlineContent в свой
        // кликабельный узел (тот же паттерн, что и остальные M3-компоненты этой фазы) —
        // clearAndSetSemantics на каждом пункте, кроме языка (у него нет своего onClick — переключение
        // происходит через AnixLanguagePicker внутри, уже озвученный отдельно).
        // Surface без color заливал бы весь контент `colorScheme.surface` (белым) поверх серого
        // фона страницы — прозрачный, Scaffold под ним уже красит `colorScheme.background`.
        Surface(modifier = Modifier.fillMaxSize().padding(innerPadding), color = Color.Transparent) {
            // Дизайн-leftovers (фазы 14/15): chrome-роуты на desktop не должны растягивать строки
            // на всю ширину окна — повторяем паттерн ProfileScreen: Box(TopCenter) +
            // Column(widthIn(max = contentMaxWidth)).
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = dimens.contentMaxWidth),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                    ) {
                        ListItem(
                            headlineContent = { Text(text = strings.settingsNotificationsSection) },
                            modifier =
                                Modifier
                                    .clickable(onClick = onNotificationsClick)
                                    .clearAndSetSemantics {
                                        contentDescription = strings.settingsNotificationsSection
                                    },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        if (isPhoneTvPairingSupported()) {
                            ListItem(
                                headlineContent = { Text(strings.settingsTvPairing) },
                                supportingContent = {
                                    Text(
                                        text = strings.settingsTvPairingHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                modifier =
                                    Modifier.clickable(onClick = onTvPairingClick).clearAndSetSemantics {
                                        contentDescription = strings.settingsTvPairing
                                    },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                        // Возвращено сюда по запросу пользователя (2026-09-11) — было перенесено на
                        // ProfileScreen в P13.T2, теперь снова стоит рядом с языком, на прежнем месте
                        // (см. KDoc SettingsScreen).
                        SettingsPickerListItem(headline = strings.settingsTheme) {
                            AnixThemePicker(
                                currentMode = themeMode,
                                onSelect = onThemeModeChange,
                                modifier = Modifier.padding(top = dimens.spaceXs),
                            )
                        }
                        SettingsPickerListItem(headline = strings.settingsLanguage) {
                            AnixLanguagePicker(
                                currentTag = languageTag,
                                onSelect = onLanguageTagChange,
                                modifier = Modifier.padding(top = dimens.spaceXs),
                            )
                        }
                        SettingsSectionHeader(text = strings.settingsPlaybackSection)
                        SettingsPickerListItem(headline = strings.settingsDefaultVideoQuality) {
                            DefaultVideoQualityPicker(
                                selectedHeight = preferredQualityHeight,
                                onSelect = playerPreferences::setPreferredQualityHeight,
                            )
                        }
                        AutoSkipOpeningItem(playerPreferences)
                        // P16.T21: секция скрыта, когда платформа не поддерживает несколько иконок
                        // лаунчера (Desktop/iOS — `NoOpAppIconHelper.supportedIcons` пуст).
                        if (appIconHelper.supportedIcons.isNotEmpty()) {
                            val appIconKey by appIconStore.iconKey.collectAsStateWithLifecycle()
                            SettingsPickerListItem(headline = strings.settingsAppIcon) {
                                ChipRow(
                                    items = appIconHelper.supportedIcons,
                                    isSelected = { it == appIconKey },
                                    label = { key ->
                                        when (key) {
                                            "classic" -> strings.appIconClassic
                                            "dream" -> strings.appIconDream
                                            "ice" -> strings.appIconIce
                                            else -> strings.appIconMain
                                        }
                                    },
                                    onClick = { key ->
                                        appIconStore.setIconKey(key)
                                        appIconHelper.apply(key)
                                    },
                                    modifier = Modifier.padding(top = dimens.spaceXs),
                                )
                            }
                        }
                        UpdateSettingsItem()
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = strings.settingsSignOut,
                                    color = AnixThemeTokens.colors.errorText,
                                )
                            },
                            modifier =
                                Modifier
                                    .clickable { viewModel.signOut() }
                                    .clearAndSetSemantics {
                                        contentDescription = strings.settingsSignOut
                                    },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                    // Текущая версия приложения — служебная сноска, прибитая к низу окна вне
                    // прокручиваемого списка (запрос пользователя 2026-09-24: «по низу окна», а не
                    // просто последним пунктом): намеренно некликабельная, самая мелкая и
                    // полупрозрачная — визуально футер, а не пункт настроек. Значение зашито при
                    // сборке (GenerateBuildInfoTask, единый источник — composeApp/build.gradle.kts).
                    ListItem(
                        headlineContent = {
                            Text(
                                text = strings.settingsAppVersion,
                                style = MaterialTheme.typography.labelSmall,
                                color =
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = APP_VERSION_TEXT_ALPHA,
                                    ),
                            )
                        },
                        trailingContent = {
                            Text(
                                text = BuildInfo.APP_VERSION,
                                style = MaterialTheme.typography.labelSmall,
                                color =
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = APP_VERSION_TEXT_ALPHA,
                                    ),
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }
}

/**
 * `TopAppBar` экрана настроек — вынесена из [SettingsScreen] отдельной функцией (detekt
 * `LongMethod`: экран стал дочерним маршрутом со своим `TopAppBar` в P13.T2, тело функции
 * перестало укладываться в лимит).
 *
 * Живой фидбек пользователя (2026-09-11, тот же «белая полоска» баг, что и на `ProfileScreen` —
 * см. KDoc её `TopAppBar`): дефолтный `containerColor` M3 `TopAppBar` (surface) не совпадает с
 * фоном тела экрана (`colorScheme.background`) — явно красим шапку в тот же фон, чтобы она
 * визуально сливалась со страницей.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    val strings = LocalStrings.current
    TopAppBar(
        title = { Text(strings.settingsTitle) },
        navigationIcon = {
            // Подтверждено на устройстве (Фаза 11, T9): IconButton не сливает
            // Icon.contentDescription в свой кликабельный узел.
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = strings.backContentDescription },
            ) {
                AnixIcon(name = "arrow_back", contentDescription = null)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/**
 * Строка настроек «заголовок + чипы выбора» — общий каркас для пунктов темы и языка (та же
 * функция обслуживала пункт темы и до P13.T2, и после её разворота по запросу пользователя
 * 2026-09-11 — см. KDoc [SettingsScreen]). У пункта нет своего `onClick` — переключение
 * происходит внутри [content] (см. `AnixThemePicker`/`AnixLanguagePicker`), поэтому
 * `clearAndSetSemantics` здесь не нужен.
 */
@Composable
private fun SettingsPickerListItem(
    headline: String,
    content: @Composable () -> Unit,
) {
    ListItem(
        headlineContent = { Text(text = headline) },
        supportingContent = content,
        // Дефолтный containerColor M3 ListItem в используемой версии — surface (белый), на серой
        // странице настроек это читается белой простынёй (живой фидбек 2026-09-17) — прозрачный.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/**
 * Заголовок раздела экрана настроек («Воспроизведение»). Помечен как `heading()` — экранные
 * читалки перескакивают по разделам; цвет `primary` — тот же акцент, что у выбранного значения в
 * пикерах плеера, контраст с фоном страницы не ниже AA.
 */
@Composable
private fun SettingsSectionHeader(text: String) {
    val dimens = AnixThemeTokens.dimens
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = dimens.spaceM, end = dimens.spaceM, top = dimens.spaceL, bottom = dimens.spaceXs)
                .semantics { heading() },
    )
}

/**
 * P17.T1 — «Пропускать опенинг автоматически» ([PlayerPreferencesStore.autoSkipOpening]). Вся строка —
 * один переключаемый узел (`toggleable`), а не только `Switch` справа: и попадание пальцем шире, и
 * скринридер озвучивает строку целиком — заголовок + состояние (тот же приём `clearAndSetSemantics`,
 * что у остальных пунктов, см. Фазу 11, T9).
 */
@Composable
private fun AutoSkipOpeningItem(playerPreferences: PlayerPreferencesStore) {
    val strings = LocalStrings.current
    val enabled by playerPreferences.autoSkipOpening.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(text = strings.settingsAutoSkipOpening) },
        supportingContent = {
            Text(
                text = strings.settingsAutoSkipOpeningHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = enabled, onCheckedChange = null) },
        modifier =
            Modifier
                .toggleable(
                    value = enabled,
                    role = Role.Switch,
                    onValueChange = playerPreferences::setAutoSkipOpening,
                ).clearAndSetSemantics {
                    contentDescription = strings.settingsAutoSkipOpening
                    role = Role.Switch
                    toggleableState = ToggleableState(enabled)
                    onClick {
                        playerPreferences.setAutoSkipOpening(!enabled)
                        true
                    }
                },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/**
 * Пикер «качество по умолчанию»: «Авто» + [PREFERRED_QUALITY_HEIGHTS] (1080p/720p/480p/360p) — тот же
 * набор, который знают резолверы источников. `null` ([selectedHeight]) — «Авто»: ничего не
 * переопределяем, играет то, что выберет хост. Подсказка объясняет ближайшее-нижнее правило и то,
 * что ручной выбор в плеере настройку не меняет.
 */
@Composable
private fun DefaultVideoQualityPicker(
    selectedHeight: Int?,
    onSelect: (Int?) -> Unit,
) {
    val strings = LocalStrings.current
    val dimens = AnixThemeTokens.dimens
    Column {
        Text(
            text = strings.settingsDefaultVideoQualityHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow(
            items = listOf<Int?>(null) + PREFERRED_QUALITY_HEIGHTS,
            isSelected = { it == selectedHeight },
            label = { height -> if (height == null) strings.settingsVideoQualityAuto else "${height}p" },
            onClick = onSelect,
            modifier = Modifier.padding(top = dimens.spaceS),
        )
    }
}
