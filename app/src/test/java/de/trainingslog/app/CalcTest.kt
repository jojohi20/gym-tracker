package de.trainingslog.app

import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.Metric
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.WorkSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    private fun log(vararg s: WorkSet) = SessionLog(1, 1, LocalDate.of(2026, 12, 6), 0, s.toList())

    @Test fun topSet_picksHeaviest() {
        assertEquals(WorkSet(27.5, 6), Calc.topSet(listOf(WorkSet(25.0, 10), WorkSet(27.5, 6), WorkSet(22.5, 12))))
    }

    @Test fun topSet_tieBrokenByReps() {
        assertEquals(WorkSet(26.0, 9), Calc.topSet(listOf(WorkSet(26.0, 8), WorkSet(26.0, 9), WorkSet(26.0, 7))))
    }

    @Test fun topSet_bodyweightAndEmpty() {
        assertEquals(WorkSet(0.0, 10), Calc.topSet(listOf(WorkSet(0.0, 8), WorkSet(0.0, 10))))
        assertNull(Calc.topSet(emptyList()))
    }

    @Test fun e1rm_epley() {
        assertEquals(100.0, Calc.e1rm(75.0, 10), 1e-9)
        assertEquals(26.0 * (1 + 9 / 30.0), Calc.e1rm(26.0, 9), 1e-9)
        assertEquals(0.0, Calc.e1rm(0.0, 12), 1e-9)
    }

    @Test fun e1rm_bestSetOfSession() {
        // 60 × 5 = 70, 50 × 15 = 75, 62,5 × 2 ≈ 66,7 → the 50 kg set wins although it is not the top set
        val l = log(WorkSet(60.0, 5), WorkSet(50.0, 15), WorkSet(62.5, 2))
        assertEquals(75.0, Calc.value(l, Metric.E1RM), 1e-9)
    }

    @Test fun volume_sumsWeightTimesReps() {
        val l = log(WorkSet(26.0, 9), WorkSet(26.0, 8), WorkSet(22.5, 10))
        assertEquals(26.0 * 9 + 26.0 * 8 + 225.0, Calc.value(l, Metric.VOLUME), 1e-9)
        assertEquals(27.0, Calc.value(l, Metric.REPS), 1e-9)
        assertEquals(26.0, Calc.value(l, Metric.TOP), 1e-9)
        assertEquals(0.0, Calc.volume(listOf(WorkSet(0.0, 10))), 1e-9)
    }

    @Test fun workSetCount_parsesTarget() {
        assertEquals(3, Calc.workSetCount("A+3"))
        assertEquals(2, Calc.workSetCount("A+2"))
        assertEquals(2, Calc.workSetCount("2"))
        assertEquals(4, Calc.workSetCount("A + 4 "))
        assertEquals(3, Calc.workSetCount("A+A+3"))
        assertEquals(2, Calc.workSetCount("A"))
        assertEquals(2, Calc.workSetCount(""))
        assertEquals(8, Calc.workSetCount("12"))
    }

    @Test fun weightStep_1kgBelow15_2_5kgFrom15() {
        assertEquals(9.0, Calc.stepWeight(8.0, 1), 1e-9)
        assertEquals(15.0, Calc.stepWeight(14.0, 1), 1e-9)
        assertEquals(17.5, Calc.stepWeight(15.0, 1), 1e-9)
        assertEquals(25.0, Calc.stepWeight(22.5, 1), 1e-9)
        assertEquals(20.0, Calc.stepWeight(22.5, -1), 1e-9)
        assertEquals(15.0, Calc.stepWeight(17.5, -1), 1e-9)
        assertEquals(14.0, Calc.stepWeight(15.0, -1), 1e-9)
        assertEquals(0.0, Calc.stepWeight(0.0, -1), 1e-9)
        assertEquals(1.0, Calc.stepWeight(0.0, 1), 1e-9)
        assertEquals(0.0, Calc.stepWeight(0.5, -1), 1e-9)
    }

    @Test fun parseNumber_acceptsComma() {
        assertEquals(22.5, Calc.parseNumber("22,5")!!, 1e-9)
        assertEquals(22.5, Calc.parseNumber("22.5")!!, 1e-9)
        assertNull(Calc.parseNumber(""))
    }

    @Test fun delta_andFormatting() {
        assertEquals("+2,5 kg" to true, Calc.delta(WorkSet(22.5, 9), WorkSet(25.0, 6)))
        assertEquals("+1 Wdh." to true, Calc.delta(WorkSet(26.0, 8), WorkSet(26.0, 9)))
        assertEquals("−1 Wdh." to false, Calc.delta(WorkSet(26.0, 9), WorkSet(26.0, 8)))
        assertEquals("±0" to false, Calc.delta(WorkSet(26.0, 9), WorkSet(26.0, 9)))
        assertEquals("26 kg × 9", Fmt.set(WorkSet(26.0, 9)))
        assertEquals("Körpergew. × 8", Fmt.set(WorkSet(0.0, 8)))
        assertEquals("26 × 9 · KG × 8", Fmt.sets(listOf(WorkSet(26.0, 9), WorkSet(0.0, 8))))
        assertEquals("So, 06.12.2026", Fmt.dateLong(LocalDate.of(2026, 12, 6)))
        assertEquals("06.12.", Fmt.dateShort(LocalDate.of(2026, 12, 6)))
    }

    @Test fun niceStep() {
        assertEquals(2.5, Calc.niceStep(2.3), 1e-9)
        assertEquals(5.0, Calc.niceStep(3.0), 1e-9)
        assertEquals(10.0, Calc.niceStep(7.0), 1e-9)
        assertEquals(20.0, Calc.niceStep(12.0), 1e-9)
    }
}
