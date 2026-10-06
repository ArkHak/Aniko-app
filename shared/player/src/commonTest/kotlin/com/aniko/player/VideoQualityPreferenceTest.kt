package com.aniko.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Выбор качества под настройку «по умолчанию»: точное → ближайшее нижнее → ближайшее верхнее;
 * «Авто» (`null`) ничего не переопределяет. Плюс однократное применение к хостовому меню
 * (Android/iOS) — [PreferredQualityApplier].
 */
class VideoQualityPreferenceTest {
    @Test
    fun qualityHeightOf_parsesLabelsWithOrWithoutSuffix() {
        assertEquals(720, qualityHeightOf("720p"))
        assertEquals(1080, qualityHeightOf("1080P"))
        assertEquals(480, qualityHeightOf(" 480 "))
        assertNull(qualityHeightOf("auto"))
        assertNull(qualityHeightOf("HD"))
        assertNull(qualityHeightOf(""))
    }

    @Test
    fun exactMatchWins() {
        assertEquals("720p", pickQualityForPreference(720, listOf("360p", "480p", "720p", "1080p")))
    }

    @Test
    fun missingQuality_fallsBackToNearestLower() {
        // Просили 1080, у источника максимум 720 → берём 720, а не 480.
        assertEquals("720p", pickQualityForPreference(1080, listOf("480p", "720p")))
        // Просили 720, есть 480 и 1080 → нижнее (480), а не «чуть чётче» 1080.
        assertEquals("480p", pickQualityForPreference(720, listOf("480p", "1080p")))
    }

    @Test
    fun noLowerQuality_fallsBackToNearestHigher() {
        // Просили 360, у источника 480 и 720 → ближайшее верхнее (480).
        assertEquals("480p", pickQualityForPreference(360, listOf("720p", "480p")))
    }

    @Test
    fun auto_overridesNothing() {
        assertNull(pickQualityForPreference(null, listOf("360p", "720p")))
    }

    @Test
    fun unparseableOrEmptyList_overridesNothing() {
        assertNull(pickQualityForPreference(720, emptyList()))
        assertNull(pickQualityForPreference(720, listOf("auto", "HD")))
    }

    @Test
    fun originalLabelIsReturnedNotNormalized() {
        // Меню/URL потом ищут по подписи ровно в том виде, в каком её отдал источник.
        assertEquals("720P", pickQualityForPreference(720, listOf("360P", "720P")))
        assertEquals("720", pickQualityForPreference(720, listOf("360", "720")))
    }

    @Test
    fun preferredHeights_areOrderedBestFirst() {
        assertEquals(PREFERRED_QUALITY_HEIGHTS.sortedDescending(), PREFERRED_QUALITY_HEIGHTS)
    }

    // ---- measuredQualityLabel ----

    @Test
    fun measured_mapsFrameHeightToConfidentMenuItem() {
        val menu = listOf("360p", "480p", "720p")
        assertEquals("720p", EmbedVideoState(availableQualities = menu, videoHeightPx = 720).measuredQualityLabel())
        assertEquals("480p", EmbedVideoState(availableQualities = menu, videoHeightPx = 478).measuredQualityLabel())
        assertEquals("360p", EmbedVideoState(availableQualities = menu, videoHeightPx = 360).measuredQualityLabel())
    }

    @Test
    fun measured_frameBetweenTiers_isNull() {
        // Kodik, старый тайтл (живой лог Android 2026-10-06): «720p» и «480p» меню — один файл
        // 1008×570, «360p» — 754×426; «ближайшая» подпись показывала «480p» при любом качестве.
        val menu = listOf("360p", "480p", "720p")
        assertNull(EmbedVideoState(availableQualities = menu, videoHeightPx = 570).measuredQualityLabel())
        assertNull(EmbedVideoState(availableQualities = menu, videoHeightPx = 426).measuredQualityLabel())
    }

    @Test
    fun measured_withoutMenu_usesStandardHeights() {
        assertEquals("480p", EmbedVideoState(videoHeightPx = 480).measuredQualityLabel())
    }

    @Test
    fun measured_noFrame_isNull() {
        assertNull(EmbedVideoState(availableQualities = listOf("720p")).measuredQualityLabel())
    }

    // ---- PreferredQualityApplier ----

    private var clockMs = 0L

    private fun applier(preferred: Int?) = PreferredQualityApplier { clockMs }.apply { setPreferred(preferred) }

    private fun bridgeState(
        found: Boolean = true,
        qualities: List<String> = listOf("360p", "480p", "720p"),
        current: String? = "720p",
        frameHeight: Int? = null,
        ad: Boolean = false,
        durationMs: Long? = 1_440_000L,
    ) = EmbedVideoState(
        isVideoFound = found,
        availableQualities = qualities,
        currentQuality = current,
        videoHeightPx = frameHeight,
        isAdPlaying = ad,
        durationMs = durationMs,
    )

    @Test
    fun applier_switchesOnceWhenVideoFoundAndMenuKnown() {
        val applier = applier(480)

        assertEquals("480p", applier.onState(bridgeState(frameHeight = 720)))
        // Повторные сообщения моста (раз в 500 мс) до проверки ничего не шлют.
        assertNull(applier.onState(bridgeState(frameHeight = 720)))
        clockMs += 6_000
        // Кадр встал на цель — применено, дальше молчим.
        assertNull(applier.onState(bridgeState(current = "480p", frameHeight = 480)))
        clockMs += 60_000
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = 720)))
    }

    @Test
    fun applier_hostLabelLies_retriesUntilFrameMatches() {
        val applier = applier(720)
        // Подпись меню хоста «720p», а реальный кадр — 480: живой баг 2026-10-06.
        assertEquals("720p", applier.onState(bridgeState(current = "720p", frameHeight = 480)))
        clockMs += 6_000
        assertEquals("720p", applier.onState(bridgeState(current = "720p", frameHeight = 480)))
        clockMs += 6_000
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = 720)))
    }

    @Test
    fun applier_noFrameYet_doesNotTrustHostLabel() {
        val applier = applier(720)
        // Живой лог iOS: до первого кадра меню уже «720p» — это ещё не подтверждение.
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = null)))
        assertEquals("720p", applier.onState(bridgeState(current = "720p", frameHeight = 360)))
    }

    @Test
    fun applier_ambiguousFrame_trustsMatchingHostLabel() {
        val applier = applier(720)
        // Кадр 570 не различает ярусы 720/480 (у Kodik это один файл) — подпись хоста «720p»
        // принимается как подтверждение, лишних кликов и ретраев нет.
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = 570)))
        clockMs += 60_000
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = 570)))
    }

    @Test
    fun applier_ambiguousFrame_clicksWhenHostLabelDiffers() {
        val applier = applier(720)
        assertEquals("720p", applier.onState(bridgeState(current = "480p", frameHeight = 570)))
        clockMs += 6_000
        // После клика хост подтвердил ярус подписью — кадр тот же (570), считаем применённым.
        assertNull(applier.onState(bridgeState(current = "720p", frameHeight = 570)))
    }

    @Test
    fun applier_givesUpAfterMaxAttempts() {
        val applier = applier(720)
        repeat(3) {
            assertEquals("720p", applier.onState(bridgeState(frameHeight = 480)))
            clockMs += 6_000
        }
        assertNull(applier.onState(bridgeState(frameHeight = 480)))
        clockMs += 6_000
        assertNull(applier.onState(bridgeState(frameHeight = 480)))
    }

    @Test
    fun applier_waitsForVideoMenuMetadataAndAdEnd() {
        val applier = applier(480)

        assertNull(applier.onState(bridgeState(found = false)))
        assertNull(applier.onState(bridgeState(qualities = emptyList())))
        assertNull(applier.onState(bridgeState(durationMs = null)))
        assertNull(applier.onState(bridgeState(ad = true)))
        // Раньше ничего не «сгорело» — как только всё готово, применяется.
        assertEquals("480p", applier.onState(bridgeState(frameHeight = 720)))
    }

    @Test
    fun applier_auto_neverSwitches() {
        assertNull(applier(null).onState(bridgeState(frameHeight = 360)))
    }

    @Test
    fun applier_alreadyOnPreferredQuality_doesNothing() {
        assertNull(applier(720).onState(bridgeState(current = "720p", frameHeight = 720)))
    }

    @Test
    fun applier_manualSelection_stopsAutoApply() {
        val applier = applier(720)
        assertEquals("720p", applier.onState(bridgeState(frameHeight = 480)))
        applier.onManualSelection()
        clockMs += 6_000
        assertNull(applier.onState(bridgeState(current = "360p", frameHeight = 360)))
    }

    @Test
    fun applier_resetOnNewSource_appliesAgain() {
        val applier = applier(480)
        assertEquals("480p", applier.onState(bridgeState(frameHeight = 720)))

        applier.reset()

        assertEquals("480p", applier.onState(bridgeState(frameHeight = 720)))
    }

    @Test
    fun applier_preferenceChangedMidEpisode_keepsOriginalTarget() {
        val applier = applier(480)
        assertEquals("480p", applier.onState(bridgeState(frameHeight = 720)))

        applier.setPreferred(360)
        clockMs += 6_000

        // Смена настройки посреди серии цель текущего просмотра не меняет — только следующий источник.
        assertNull(applier.onState(bridgeState(current = "480p", frameHeight = 480)))
    }

    @Test
    fun applier_picksClosestWhenPreferredMissingInMenu() {
        assertEquals("720p", applier(1080).onState(bridgeState(current = "480p", frameHeight = 480)))
    }
}
