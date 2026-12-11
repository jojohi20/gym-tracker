package de.trainingslog.app.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** One logged work set. weightKg == 0 means bodyweight. */
data class WorkSet(val weightKg: Double, val reps: Int)

/** One logged session of one exercise. */
data class SessionLog(
    val id: Long,
    val exerciseId: Long,
    val date: LocalDate,
    val createdAt: Long,
    val sets: List<WorkSet>,
)

enum class Metric(val label: String, val unit: String, val caption: String) {
    TOP("Top-Satz", "kg", "Schwerster Satz je Einheit, blaue Zahl = Wiederholungen"),
    E1RM("e1RM", "kg", "Geschätztes 1-Wdh.-Maximum (Epley) aus dem besten Satz"),
    VOLUME("Volumen", "kg", "Gewicht × Wiederholungen, alle Sätze addiert"),
    REPS("Wdh.", "Wdh.", "Wiederholungen gesamt je Einheit"),
}

object Calc {
    /** Heaviest set; ties broken by more reps. Null for an empty list. */
    fun topSet(sets: List<WorkSet>): WorkSet? = sets.fold(null as WorkSet?) { best, s ->
        if (best == null || s.weightKg > best.weightKg || (s.weightKg == best.weightKg && s.reps > best.reps)) s else best
    }

    /** Epley estimate: w × (1 + r/30). */
    fun e1rm(weightKg: Double, reps: Int): Double = weightKg * (1 + reps / 30.0)

    /** Best e1RM of any set in the session. */
    fun bestE1rm(sets: List<WorkSet>): Double = sets.maxOfOrNull { e1rm(it.weightKg, it.reps) } ?: 0.0

    fun volume(sets: List<WorkSet>): Double = sets.sumOf { it.weightKg * it.reps }

    fun totalReps(sets: List<WorkSet>): Int = sets.sumOf { it.reps }

    fun value(log: SessionLog, metric: Metric): Double = when (metric) {
        Metric.TOP -> topSet(log.sets)?.weightKg ?: 0.0
        Metric.E1RM -> bestE1rm(log.sets)
        Metric.VOLUME -> volume(log.sets)
        Metric.REPS -> totalReps(log.sets).toDouble()
    }

    /** Best set across all sessions (weight, then reps) with its date. */
    fun bestSet(logs: List<SessionLog>): Pair<WorkSet, LocalDate>? {
        var best: WorkSet? = null
        var date: LocalDate? = null
        for (l in logs) for (s in l.sets) {
            val b = best
            if (b == null || s.weightKg > b.weightKg || (s.weightKg == b.weightKg && s.reps > b.reps)) {
                best = s; date = l.date
            }
        }
        return if (best != null && date != null) best to date else null
    }

    /** Sparkline metric: e1RM, or total reps if the exercise only has bodyweight sets. */
    fun sparkMetric(logs: List<SessionLog>): Metric =
        if (logs.any { l -> l.sets.any { it.weightKg > 0 } }) Metric.E1RM else Metric.REPS

    /**
     * Default number of set rows from a target like "A+3" (= 3) or "2" (= 2):
     * the number after the last "+", or the plain number. Capped at 8, falls back to 2.
     */
    fun workSetCount(target: String): Int {
        val m = Regex("(\\d+)\\s*$").find(target.trim()) ?: return 2
        val n = m.groupValues[1].toIntOrNull() ?: return 2
        return n.coerceIn(1, 8)
    }

    /**
     * Weight stepper: 1 kg below 15 kg, 2.5 kg from 15 kg.
     * Going down from 15 kg (or less) uses 1 kg, so 15 → 14 and 17,5 → 15.
     */
    fun stepWeight(current: Double, direction: Int): Double {
        val step = if (direction > 0) (if (current < 15.0) 1.0 else 2.5) else (if (current <= 15.0) 1.0 else 2.5)
        return round2(current + step * direction).coerceAtLeast(0.0)
    }

    fun stepReps(current: Int, direction: Int): Int = (current + direction).coerceAtLeast(0)

    /** Change of the top set vs. the previous session, e.g. "+2,5 kg", "−1 Wdh.", "±0". */
    fun delta(prev: WorkSet, last: WorkSet): Pair<String, Boolean> {
        val dw = round2(last.weightKg - prev.weightKg)
        val dr = last.reps - prev.reps
        val up = dw > 0 || (dw == 0.0 && dr > 0)
        val text = when {
            dw != 0.0 -> (if (dw > 0) "+" else "−") + Fmt.num(abs(dw)) + " kg"
            dr != 0 -> (if (dr > 0) "+" else "−") + abs(dr) + " Wdh."
            else -> "±0"
        }
        return text to up
    }

    /** Parse user input; accepts "," or "." as decimal separator. */
    fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

    /** A "nice" step (1, 2, 2.5, 5, 10 × 10^n) at or above x. */
    fun niceStep(x: Double): Double {
        if (x <= 0) return 1.0
        val p = 10.0.pow(floor(log10(x)))
        val n = x / p
        return (if (n <= 1) 1.0 else if (n <= 2) 2.0 else if (n <= 2.5) 2.5 else if (n <= 5) 5.0 else 10.0) * p
    }

    fun round2(x: Double): Double = round(x * 100) / 100
}

object Fmt {
    private val sym = DecimalFormatSymbols(Locale.GERMANY)
    private fun df(p: String) = DecimalFormat(p, sym).apply { isGroupingUsed = false }
    private val two = ThreadLocal.withInitial { df("0.##") }
    private val one = ThreadLocal.withInitial { df("0.#") }
    private val WD = arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    /** German number, up to 2 decimals, no grouping: 22.5 → "22,5". */
    fun num(x: Double): String = two.get()!!.format(x)

    /** German number, up to 1 decimal (for derived values like e1RM). */
    fun num1(x: Double): String = one.get()!!.format(x)

    /** Weight for input fields. */
    fun input(x: Double): String = num(x)

    fun set(s: WorkSet): String = (if (s.weightKg > 0) num(s.weightKg) + " kg" else "Körpergew.") + " × " + s.reps
    fun setShort(s: WorkSet): String = (if (s.weightKg > 0) num(s.weightKg) else "KG") + " × " + s.reps
    fun sets(sets: List<WorkSet>): String = sets.joinToString(" · ") { setShort(it) }

    private fun p2(n: Int) = n.toString().padStart(2, '0')

    /** "06.12." */
    fun dateShort(d: LocalDate): String = p2(d.dayOfMonth) + "." + p2(d.monthValue) + "."

    /** "So, 06.12.2026" */
    fun dateLong(d: LocalDate): String = WD[d.dayOfWeek.value - 1] + ", " + dateShort(d) + d.year
}
