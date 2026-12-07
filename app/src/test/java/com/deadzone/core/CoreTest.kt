package com.deadzone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class StatusTest {
    @Test fun speedBands() {
        assertEquals(Status.GOOD, statusForMbps(8.0))
        assertEquals(Status.FAIR, statusForMbps(7.99))
        assertEquals(Status.FAIR, statusForMbps(3.0))
        assertEquals(Status.WEAK, statusForMbps(2.99))
    }

    @Test fun signalOnlyUsesDbm() {
        val r = Reading(placeId = 1, floor = 0, cell = Cell(0, 0), timeMillis = 0, signalDbm = -84,
            signalKind = SignalKind.CELLULAR, signalOnly = true)
        assertEquals(Status.GOOD, r.status())
        assertNull(verdictsFor(r))
    }

    @Test fun medianOddAndEven() {
        assertEquals(3.0, median(listOf(5.0, 1.0, 3.0)), 1e-9)
        assertEquals(2.5, median(listOf(1.0, 2.0, 3.0, 4.0)), 1e-9)
    }
}

class VerdictTest {
    private fun reading(down: Double, delay: Double, jitter: Double, loss: Double) = Reading(
        placeId = 1, floor = 0, cell = Cell(0, 0), timeMillis = 0,
        downMbps = down, delayMs = delay, jitterMs = jitter, lossPct = loss,
    )

    @Test fun goodConnectionIsGoodForVideo() {
        val v = verdictsFor(reading(11.0, 38.0, 6.0, 0.0))!!
        assertEquals(Status.GOOD, v.first { it.activity == Activity.VOICE_CALL }.status)
        assertEquals(Status.GOOD, v.first { it.activity == Activity.VIDEO_CLASS }.status)
        assertEquals(Status.FAIR, v.first { it.activity == Activity.LARGE_DOWNLOAD }.status)
        assertEquals("Good for video class", headline(v))
    }

    @Test fun highJitterBreaksGamingAndVoice() {
        val v = verdictsFor(reading(30.0, 40.0, 70.0, 0.0))!!
        assertEquals(Status.WEAK, v.first { it.activity == Activity.GAMING }.status)
        assertEquals(Status.WEAK, v.first { it.activity == Activity.VOICE_CALL }.status)
    }

    @Test fun slowSpotIsWeakForMostTasks() {
        val v = verdictsFor(reading(0.8, 300.0, 90.0, 6.0))!!
        assertEquals(Status.WEAK, v.first { it.activity == Activity.VIDEO_CLASS }.status)
        assertEquals("Weak for most tasks", headline(v))
    }
}

class HeatMapTest {
    private val grid = FloorGrid(5, 1)

    @Test fun measuredCellsKeepTheirValue() {
        val map = HeatMap.fill(grid, mapOf(Cell(0, 0) to 10.0, Cell(4, 0) to 2.0))
        assertEquals(10.0, map[0][0]!!.value, 1e-9)
        assertTrue(map[0][0]!!.measured)
        assertTrue(!map[0][2]!!.measured)
    }

    @Test fun estimateLiesBetweenNeighbours() {
        val map = HeatMap.fill(grid, mapOf(Cell(0, 0) to 10.0, Cell(4, 0) to 2.0))
        val mid = map[0][2]!!.value
        assertEquals(6.0, mid, 1e-9) // equal distance from both readings
        assertTrue(map[0][1]!!.value > map[0][3]!!.value)
    }

    @Test fun emptyMapHasNoEstimate() {
        assertNull(HeatMap.fill(grid, emptyMap())[0][0])
    }

    @Test fun wallPullsEstimateAwayFromReadingBehindIt() {
        val walled = FloorGrid(5, 1, walls = listOf(Wall(3.5, -1.0, 3.5, 1.0)))
        val readings = mapOf(Cell(0, 0) to 10.0, Cell(4, 0) to 2.0)
        val open = HeatMap.fill(grid, readings)[0][2]!!.value
        val behind = HeatMap.fill(walled, readings)[0][2]!!.value
        assertTrue("the wall should lower the weight of the reading behind it", behind > open)
    }

    @Test fun wallCounting() {
        val g = FloorGrid(5, 5, walls = listOf(Wall(2.5, -1.0, 2.5, 6.0), Wall(3.5, -1.0, 3.5, 6.0)))
        assertEquals(2, wallsBetween(g, Cell(0, 2), Cell(4, 2)))
        assertEquals(0, wallsBetween(g, Cell(0, 2), Cell(2, 2)))
    }

    @Test fun bestCell() {
        val map = HeatMap.fill(grid, mapOf(Cell(0, 0) to 10.0, Cell(4, 0) to 2.0))
        assertEquals(Cell(0, 0), HeatMap.best(map))
    }
}

class RouterPlacementTest {
    private val grid = FloorGrid(6, 6)

    /** Readings generated from a router in the corner, as the user would have measured them. */
    private fun cornerReadings(): Map<Cell, Double> {
        val router = Cell(5, 5)
        return listOf(Cell(0, 0), Cell(2, 1), Cell(1, 4), Cell(4, 4), Cell(5, 2), Cell(3, 3), Cell(0, 5), Cell(5, 0))
            .associateWith { c -> 14.0 * Math.exp(-0.4 * distance(c, router)) }
    }

    @Test fun tooFewReadingsGivesNoAdvice() {
        assertNull(RouterPlacement.suggest(grid, mapOf(Cell(0, 0) to 5.0, Cell(1, 1) to 4.0), Cell(5, 5)))
    }

    @Test fun movingTheRouterFromTheCornerToTheMiddleHelps() {
        val result = RouterPlacement.suggest(grid, cornerReadings(), Cell(5, 5))
        assertNotNull(result)
        result!!
        assertTrue("weak spots should go down", result.weakAfter < result.weakBefore)
        assertTrue(distance(result.suggested, Cell(2, 2)) <= 1.5 || distance(result.suggested, Cell(3, 3)) <= 1.5)
    }

    @Test fun allowedSpotsAreRespected() {
        val allowed = setOf(Cell(5, 5), Cell(0, 0))
        val result = RouterPlacement.suggest(grid, cornerReadings(), Cell(5, 5), allowed)!!
        assertTrue(result.suggested in allowed)
    }

    @Test fun keepsRouterWhenItAlreadySitsInTheBestSpot() {
        val router = Cell(2, 2)
        val readings = listOf(Cell(0, 0), Cell(4, 4), Cell(1, 3), Cell(3, 1), Cell(5, 5))
            .associateWith { 14.0 * Math.exp(-0.2 * distance(it, router)) }
        val result = RouterPlacement.suggest(grid, readings, router)!!
        assertTrue(distance(result.suggested, router) <= 1.5)
    }
}

class WhyWeakTest {
    private val grid = FloorGrid(6, 6, walls = listOf(Wall(2.5, -1.0, 2.5, 7.0), Wall(3.5, -1.0, 3.5, 7.0)))

    private fun input(
        spot: Cell = Cell(0, 3), router: Cell? = Cell(5, 3), spotDbm: Int? = -82, best: Int? = -48,
        same: Int? = 2, hourly: List<HourSample> = emptyList(),
    ) = WhyInput(grid, spot, router, spotDbm, best, same, hourly)

    @Test fun farAndWalledSpotListsBothAsLikely() {
        val causes = WhyWeak.explain(input())
        assertEquals(Confidence.LIKELY, causes.first { it.type == CauseType.FAR_FROM_ROUTER }.confidence)
        assertEquals(Confidence.LIKELY, causes.first { it.type == CauseType.WALLS }.confidence)
    }

    @Test fun noEvidenceMeansNoCause() {
        val causes = WhyWeak.explain(input(spot = Cell(5, 2), spotDbm = -50, best = -48, same = 1))
        assertTrue(causes.isEmpty())
    }

    @Test fun crowdedChannel() {
        val causes = WhyWeak.explain(input(spot = Cell(5, 2), spotDbm = -50, same = 9))
        assertEquals(Confidence.LIKELY, causes.single().confidence)
        assertEquals(CauseType.CROWDED_CHANNEL, causes.single().type)
    }

    @Test fun eveningSlowdownNeedsSlowHoursThatBunchTogether() {
        val evening = listOf(8, 9, 10, 9).map { HourSample(it + 12, 1.0) } + listOf(16, 17, 12).map { HourSample(it, 10.0) }
        val c = WhyWeak.explain(input(spot = Cell(5, 2), spotDbm = -50, hourly = evening))
        assertEquals(CauseType.EVENING_SLOWDOWN, c.single().type)
        assertEquals(Confidence.LIKELY, c.single().confidence)

        val scattered = listOf(HourSample(3, 1.0), HourSample(11, 1.0), HourSample(15, 9.0), HourSample(18, 9.0))
        assertTrue(WhyWeak.explain(input(spot = Cell(5, 2), spotDbm = -50, hourly = scattered)).isEmpty())
    }

    @Test fun likelyCausesComeFirst() {
        val causes = WhyWeak.explain(input(same = 5))
        assertTrue(causes.indexOfFirst { it.confidence == Confidence.POSSIBLE } > causes.indexOfLast { it.confidence == Confidence.LIKELY })
    }
}

class BestTimeTest {
    private val hourly = mapOf(16 to 11.0, 17 to 10.0, 18 to 9.0, 19 to 6.0, 20 to 1.0, 21 to 1.0, 22 to 3.0)

    @Test fun picksTheFastHourAndAvoidsTheSlowOnes() {
        val p = BestTime.plan(hourly, sizeMb = 80.0, fromHour = 16, deadlineHour = 23)!!
        assertEquals(16, p.startHour)
        assertTrue(p.durationMinutes <= 2)
        assertEquals(listOf(20, 21), p.avoidHours)
    }

    @Test fun bigTaskSpansHours() {
        val p = BestTime.plan(mapOf(16 to 2.0, 17 to 2.0, 18 to 2.0), sizeMb = 1000.0, fromHour = 16, deadlineHour = 19)
        assertNotNull("1000 MB at 2 Mbps is about 67 minutes, so it fits", p)
        assertNull(BestTime.plan(mapOf(16 to 2.0, 17 to 2.0, 18 to 2.0), sizeMb = 10000.0, fromHour = 16, deadlineHour = 19))
        val ok = BestTime.plan(mapOf(16 to 2.0, 17 to 2.0, 18 to 2.0), sizeMb = 400.0, fromHour = 16, deadlineHour = 19)!!
        assertEquals(16, ok.startHour)
        assertTrue(ok.durationMinutes in 25..29)
    }

    @Test fun noDataMeansNoPlan() {
        assertNull(BestTime.plan(emptyMap(), 80.0, 16, 23))
    }

    @Test fun deadlinePastMidnight() {
        val p = BestTime.plan(mapOf(23 to 8.0, 0 to 8.0), sizeMb = 100.0, fromHour = 22, deadlineHour = 1)
        assertNotNull(p)
    }
}

class CompareTest {
    private val others = listOf(
        Sample("a", 12.0), Sample("b", 9.0), Sample("c", 10.0), Sample("d", 4.0), Sample("e", 8.0),
    )

    @Test fun rankAndMedian() {
        val c = Compare.compare(11.0, others)!!
        assertEquals(9.0, c.median, 1e-9)
        assertEquals(4, c.fasterThan)
        assertEquals(5, c.total)
    }

    @Test fun lowOutlierIsUnusual() {
        val c = Compare.compare(11.0, others)!!
        assertEquals(setOf("d"), c.unusualIds)
    }

    @Test fun flaggedReadingsAreLeftOut() {
        val c = Compare.compare(11.0, others, flagged = setOf("a", "b"))!!
        assertEquals(3, c.total)
        assertEquals(8.0, c.median, 1e-9)
    }

    @Test fun noOthersNoComparison() {
        assertNull(Compare.compare(11.0, emptyList()))
    }
}

class HealthTest {
    @Test fun congestionLevels() {
        assertEquals(CongestionLevel.LOW, Health.congestion(3.0, 0.0, 1.2))
        assertEquals(CongestionLevel.MEDIUM, Health.congestion(25.0, 1.5, 2.0))
        assertEquals(CongestionLevel.HIGH, Health.congestion(60.0, 6.0, 6.0))
    }

    @Test fun repeatedOutagesOnSameWeekdayAndHour() {
        val zone = ZoneId.of("Asia/Karachi")
        fun t(day: Int, h: Int) = ZonedDateTime.of(2026, 11, day, h, 15, 0, 0, zone).toInstant().toEpochMilli()
        // 3 and 10 November 2026 are Tuesdays; 5 November is a Thursday.
        val found = Health.repeatedOutages(listOf(t(3, 21), t(10, 21), t(5, 21), t(12, 9)), zone)
        assertEquals(1, found.size)
        assertEquals(DayOfWeek.TUESDAY, found.single().day)
        assertEquals(21, found.single().hour)
        assertEquals(2, found.single().count)
    }
}

class SecurityTest {
    @Test fun typesFromCapabilities() {
        assertEquals(SecurityType.WPA2, Security.typeFrom("[WPA2-PSK-CCMP][ESS]"))
        assertEquals(SecurityType.WPA3, Security.typeFrom("[RSN-SAE-CCMP][ESS]"))
        assertEquals(SecurityType.WPA, Security.typeFrom("[WPA-PSK-TKIP][ESS]"))
        assertEquals(SecurityType.WEP, Security.typeFrom("[WEP][ESS]"))
        assertEquals(SecurityType.OPEN, Security.typeFrom("[ESS]"))
        assertEquals(SecurityType.UNKNOWN, Security.typeFrom(""))
    }

    @Test fun sameChannelCountsOthersOnMyFrequency() {
        val scan = listOf(
            AccessPoint("Me", "aa", "", 2437), AccessPoint("N1", "bb", "", 2437),
            AccessPoint("N2", "cc", "", 2437), AccessPoint("N3", "dd", "", 5180),
        )
        assertEquals(2, Security.sameChannelCount(scan, 2437, "AA"))
        assertEquals(0, Security.sameChannelCount(scan, 0, "aa"))
    }

    @Test fun duplicateNamesUseCarefulWording() {
        val scan = listOf(AccessPoint("Hostel", "aa", "[WPA2]"), AccessPoint("Hostel", "bb", "[WPA2]"), AccessPoint("Hostel", "bb", "[WPA2]"))
        val n = Security.sameNameCount(scan, "Hostel")
        assertEquals(2, n)
        assertTrue(Security.duplicateNameNote(n)!!.contains("not proof of an attack"))
        assertNull(Security.duplicateNameNote(1))
    }
}

class ReportTest {
    private val data = ReportData(Audience.WARDEN, Lang.ENGLISH, "Wing B", 10.0, 0.8, 14, 3, "20 November 2026")

    @Test fun englishLetterContainsTheNumbers() {
        val text = Report.letter(data)
        assertTrue(text.startsWith("Dear Hostel Warden,"))
        assertTrue(text.contains("10 Mbps"))
        assertTrue(text.contains("0.8 Mbps"))
        assertTrue(text.contains("14 readings"))
        assertTrue(text.contains("3 time(s)"))
    }

    @Test fun urduLetterContainsTheNumbers() {
        val text = Report.letter(data.copy(lang = Lang.URDU, audience = Audience.PROVIDER))
        assertTrue(text.startsWith("محترم کسٹمر سپورٹ،"))
        assertTrue(text.contains("0.8"))
        assertTrue(text.contains("14"))
    }

    @Test fun noOutagesLineWhenThereAreNone() {
        assertTrue(!Report.letter(data.copy(outages = 0)).contains("dropped"))
    }
}

class WallSpecTest {
    @Test fun parsesAndCountsWalls() {
        val g = FloorGrid(6, 6, WallSpec.parse("V2,V4,H3", 6, 6))
        assertEquals(3, g.walls.size)
        assertEquals(2, wallsBetween(g, Cell(0, 0), Cell(5, 0)))
        assertEquals(1, wallsBetween(g, Cell(0, 0), Cell(0, 5)))
        assertEquals(0, wallsBetween(g, Cell(0, 0), Cell(1, 1)))
    }

    @Test fun toggleAddsAndRemoves() {
        val a = WallSpec.toggle("", "V2")
        assertTrue(WallSpec.has(a, "V2"))
        assertTrue(!WallSpec.has(WallSpec.toggle(a, "V2"), "V2"))
    }

    @Test fun badTokensAreIgnored() {
        assertEquals(0, WallSpec.parse("V0,V9,X1,Vx,,H6", 6, 6).size)
    }
}

class NetworkIdTest {
    @Test fun sameRouterSameIdAnyCase() {
        assertEquals(NetworkId.hash("AA:BB:CC:DD:EE:FF"), NetworkId.hash("aa:bb:cc:dd:ee:ff"))
    }

    @Test fun differentRoutersDiffer() {
        assertTrue(NetworkId.hash("aa:bb:cc:dd:ee:01") != NetworkId.hash("aa:bb:cc:dd:ee:02"))
    }

    @Test fun idDoesNotContainTheAddress() {
        val id = NetworkId.hash("aa:bb:cc:dd:ee:ff")
        assertEquals(16, id.length)
        assertTrue(!id.contains("aa:bb"))
    }

    @Test fun placeholderAddressIsRejected() {
        assertTrue(!NetworkId.isUsable("02:00:00:00:00:00"))
        assertTrue(!NetworkId.isUsable(null))
        assertTrue(NetworkId.isUsable("aa:bb:cc:dd:ee:ff"))
    }
}

class ExportTest {
    private val zone = java.time.ZoneId.of("UTC")
    private fun r(down: Double?, placeId: Long = 1) = Reading(placeId = placeId, floor = 0, cell = Cell(2, 3), timeMillis = 0,
        downMbps = down, delayMs = 40.0, signalDbm = -61)

    @Test fun csvHasHeaderAndOneRowPerReading() {
        val lines = Export.csv(mapOf(1L to "Room"), listOf(r(5.25), r(null)), zone).trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[0].startsWith("place,square_col"))
        assertTrue(lines[1].startsWith("Room,3,4,1970-01-01T00:00,5.3,"))
        assertTrue(lines[1].endsWith(",-61,wifi"))
    }

    @Test fun csvQuotesNamesWithCommas() {
        val text = Export.csv(mapOf(1L to "Hostel, block \"B\""), listOf(r(1.0)), zone)
        assertTrue(text.contains("\"Hostel, block \"\"B\"\"\","))
    }

    @Test fun medianByHour() {
        val m = Hourly.medianByHour(listOf(HourSample(9, 10.0), HourSample(9, 2.0), HourSample(21, 1.0), HourSample(9, 6.0)))
        assertEquals(6.0, m.getValue(9), 1e-9)
        assertEquals(1.0, m.getValue(21), 1e-9)
        assertEquals(listOf(9, 21), m.keys.toList())
    }
}
