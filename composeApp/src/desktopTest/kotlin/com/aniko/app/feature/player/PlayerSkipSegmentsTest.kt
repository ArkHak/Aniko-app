package com.aniko.app.feature.player

import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSkipSegmentsTest {
    private val op = SkipSegment(SkipSegmentKind.OPENING, 3_000, 93_000)
    private val ed = SkipSegment(SkipSegmentKind.ENDING, 1_417_000, 1_507_000)
    private val segments = listOf(op, ed)
    private val duration = 1_510_000L

    @Test
    fun nothingIsTrustedUntilDurationIsKnown() {
        assertNull(activeSkipSegment(segments, currentMs = 10_000, durationMs = null))
        assertFalse(isEndingStarted(segments, currentMs = 1_450_000, durationMs = null))
    }

    @Test
    fun openingIsActiveInsideItsInterval() {
        assertNull(activeSkipSegment(segments, currentMs = 2_000, durationMs = duration))
        assertEquals(op, activeSkipSegment(segments, currentMs = 3_000, durationMs = duration))
        assertEquals(op, activeSkipSegment(segments, currentMs = 60_000, durationMs = duration))
    }

    @Test
    fun lastSecondOfSegmentHidesButton() {
        assertNull(activeSkipSegment(segments, currentMs = 92_500, durationMs = duration))
        assertNull(activeSkipSegment(segments, currentMs = 93_000, durationMs = duration))
    }

    @Test
    fun segmentPastEndOfVideoIsIgnored() {
        val shortVideo = 1_400_000L
        assertNull(activeSkipSegment(segments, currentMs = 1_420_000, durationMs = shortVideo))
        assertFalse(isEndingStarted(segments, currentMs = 1_420_000, durationMs = shortVideo))
        // Опенинг этого же списка при этом остаётся валидным.
        assertEquals(op, activeSkipSegment(segments, currentMs = 10_000, durationMs = shortVideo))
    }

    @Test
    fun smallOverrunWithinToleranceIsAccepted() {
        assertTrue(isEndingStarted(segments, currentMs = 1_420_000, durationMs = 1_503_000))
    }

    @Test
    fun endingStartedFromItsStartOnwards() {
        assertFalse(isEndingStarted(segments, currentMs = 1_416_999, durationMs = duration))
        assertTrue(isEndingStarted(segments, currentMs = 1_417_000, durationMs = duration))
        assertTrue(isEndingStarted(segments, currentMs = 1_509_000, durationMs = duration))
    }

    @Test
    fun differentVideoUnderSameEpisodeIsIgnored() {
        // Таймкоды сняты с 25-минутной серии, а играет 3-минутный спин-офф.
        val fromFullEpisode = op.copy(episodeLengthMs = 1_440_000)
        assertNull(activeSkipSegment(listOf(fromFullEpisode), currentMs = 60_000, durationMs = 180_000))
    }

    @Test
    fun episodeLengthWithinToleranceIsTrusted() {
        val fromSlightlyLongerCut = op.copy(episodeLengthMs = duration + 60_000)
        assertEquals(
            fromSlightlyLongerCut,
            activeSkipSegment(listOf(fromSlightlyLongerCut), currentMs = 60_000, durationMs = duration),
        )
    }

    @Test
    fun openingOnlyHasNoEnding() {
        assertFalse(isEndingStarted(listOf(op), currentMs = 1_500_000, durationMs = duration))
    }

    @Test
    fun aniSkipEpisodeComesFromEpisodeNameNotPosition() {
        // Sibnet нумерует `position` с 0: «1 серия» — position 0, AniSkip нужна серия 1.
        assertEquals(1, aniSkipEpisodeNumber(episodeName = "1 серия", position = 0))
        assertEquals(2, aniSkipEpisodeNumber(episodeName = "2 серия", position = 1))
        // Kodik — с 1, номер совпадает.
        assertEquals(12, aniSkipEpisodeNumber(episodeName = "12 серия", position = 12))
        assertEquals(5, aniSkipEpisodeNumber(episodeName = "2 сезон 5 серия", position = 4))
    }

    @Test
    fun aniSkipEpisodeFallsBackToPositionWithoutNumberInName() {
        assertEquals(5, aniSkipEpisodeNumber(episodeName = null, position = 5))
        assertEquals(5, aniSkipEpisodeNumber(episodeName = "Фильм", position = 5))
    }
}
