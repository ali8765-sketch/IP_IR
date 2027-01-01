package com.v2ray.ang.ui.chapar

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Locale

class TrafficMeterTest {

    private val meter = TrafficMeter()

    @Test
    fun theFirstSampleHasTotalsButNoSpeed() {
        assertEquals(TrafficView(0, 0, downTotal = 900, upTotal = 100), meter.update(100, 900, 0))
    }

    @Test
    fun speedIsTheDifferencePerSecond() {
        meter.update(0, 0, 0)
        assertEquals(TrafficView(2_000, 1_000, 4_000, 2_000), meter.update(2_000, 4_000, 2_000))
    }

    @Test
    fun aSampleRightAfterTheLastIsIgnoredAndItsBytesCountInTheNext() {
        meter.update(0, 0, 0)
        assertNull(meter.update(500, 500, 100))
        assertEquals(1_000, meter.update(1_000, 1_000, 1_000)!!.downPerSecond)
    }

    @Test
    fun aNewStartOrALongPauseNeverShowsAWrongSpeed() {
        meter.update(5_000, 5_000, 0)
        assertEquals(TrafficView(0, 0, 10, 10), meter.update(10, 10, 1_000))
        assertEquals(TrafficView(0, 0, 90_000, 90_000), meter.update(90_000, 90_000, 61_000))
        meter.reset()
        assertEquals(TrafficView(0, 0, 95_000, 95_000), meter.update(95_000, 95_000, 62_000))
    }

    @Test
    fun sizesHaveReadableNumbersAndUnits() {
        val mb = 1024L * 1024
        assertEquals(ByteText("0", ByteUnit.KB), ByteText.of(0, Locale.US))
        assertEquals(ByteText("0", ByteUnit.KB), ByteText.of(-5, Locale.US))
        assertEquals(ByteText("999", ByteUnit.KB), ByteText.of(999 * 1024, Locale.US))
        assertEquals(ByteText("1.0", ByteUnit.MB), ByteText.of(1_000 * 1024, Locale.US))
        assertEquals(ByteText("99.9", ByteUnit.MB), ByteText.of((99.9 * mb).toLong(), Locale.US))
        assertEquals(ByteText("100", ByteUnit.MB), ByteText.of((99.96 * mb).toLong(), Locale.US))
        assertEquals(ByteText("2000", ByteUnit.GB), ByteText.of(2_000 * 1024 * mb, Locale.US))
        assertEquals(ByteText("\u06F1\u066B\u06F5", ByteUnit.MB), ByteText.of(3 * mb / 2, Locale.forLanguageTag("fa")))
    }
}
