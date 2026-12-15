package dev.nibir.ciglog

import java.time.*
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class IntelligenceTest {
    private val today = LocalDate.of(2026, 3, 24)
    private val clock = DayClock(ZoneOffset.UTC, 240)
    private inner class Journal {
        val entries = mutableListOf<Entry>()
        val pauses = mutableListOf<Pause>()
        val experiments = mutableListOf<Experiment>()
        fun add(age: Int, minute: Int, tag: String? = null) {
            val at = today.minusDays(age.toLong()).atTime(minuteTime(minute)).toInstant(ZoneOffset.UTC)
            entries.add(Entry(entries.size+1L, at.toEpochMilli(),tag))
        }
        fun pause(age: Int, choice: ActivityChoice, outcome: Outcome) {
            val start = clock.boundary(today.minusDays(age.toLong())) + pauses.size * 600000L
            pauses.add(Pause(pauses.size+1L,start,start+300000,5,choice,outcome))
        }
        fun read(skip: Set<Int> = emptySet()): Tracking {
            val sorted = entries.sortedByDescending { it.millis }
            val logs = clock.logs(sorted).groupBy { it.date }
            val checks = logs.filterKeys { (today.toEpochDay()-it.toEpochDay()).toInt() !in skip }
                .mapValues { dayStamp(it.value) }
            return Tracking(JournalState(sorted,checks=checks,pauses=pauses,experiments=experiments),clock,today)
        }
    }

    private fun bench(seed: Int) {
        val random=Random(seed)
        var total=0
        for (task in listOf("segment","trend","association","activity","experiment")) {
            var fp=0
            var miss=0
            repeat(200) { index ->
                val signal=index<100
                val direction=if(random.nextBoolean()) 1 else -1
                val target=random.nextInt(4)
                val hours=listOf(7,12,17,21)
                val j=Journal()
                val found=when(task) {
                    "segment" -> {
                        val irregular=random.nextInt(1,8)
                        for(i in 1..14) for(h in hours.indices) {
                            val delta=when {
                                h!=target || i>7 -> 0
                                signal -> if(i==irregular) 0 else 2*direction
                                index%2==0 -> if(i==irregular) 9 else 0
                                else -> if(i%2==0) 2 else -2
                            }
                            repeat(3+delta) { j.add(i,hours[h]*60+it*4+random.nextInt(3)) }
                        }
                        j.read().segmentShift()
                    }
                    "trend" -> {
                        val shifts=List(7) { random.nextInt(-50,50) }
                        val step=random.nextInt(7,19)
                        for(i in 1..42) {
                            val week=(42-i)/7
                            val drift=when {
                                signal -> week*step*direction
                                index%2==0 -> if(week==5) 90 else 0
                                else -> if(week%2==0) 30 else -30
                            }
                            j.add(i,600+shifts[i%7]+drift+random.nextInt(-4,5))
                        }
                        j.read().firstTrend()
                    }
                    "association" -> {
                        val tag=contexts.filterNot { it=="Other" }.random(random)
                        for(i in 1..28) {
                            for(slot in hours.indices) {
                                val tagged=if(signal) slot==target && i%9!=0 else index%2==0
                                j.add(i,hours[slot]*60+random.nextInt(20),if(tagged) tag else "Other")
                            }
                        }
                        if(!signal && index%2!=0) repeat(15) { j.add(1,hours[target]*60+20+it*2,"Coffee") }
                        j.read().contextLink()
                    }
                    "activity" -> {
                        for(i in 1..56 step 3) {
                            val better=if(signal) i%10!=0 else i<=28
                            j.pause(i,ActivityChoice.Walk,if(better) Outcome.Passed else Outcome.Logged)
                            j.pause(i,ActivityChoice.None,when {
                                !signal && index%2==0 -> Outcome.Closed
                                better -> Outcome.Logged
                                else -> Outcome.Passed
                            })
                        }
                        j.read().activityLink()
                    }
                    else -> {
                        val e=Experiment(today.minusDays(7),Trial.Later,600)
                        j.experiments.add(e)
                        val shift=random.nextInt(24,70)*direction
                        for(i in 1..14) j.add(i,540+random.nextInt(-4,5)+
                            if(i<=7 && (signal || index%2==0)) shift else 0)
                        j.read(if(!signal && index%2==0) setOf(1,2,3) else emptySet()).evaluateExperiment(e)
                    }
                }
                if(signal) {
                    val expected=if(task in listOf("activity","association")) 1 else direction
                    if(found?.direction!=expected || (task in listOf("segment","association") && found.segment!=target)) miss++
                } else if(found!=null) fp++
            }
            println("seed=$seed task=$task correct=${200-miss-fp}/200 falsePositive=$fp missedOrWrong=$miss")
            assertTrue("$task score",miss+fp<=20)
            total+=200-miss-fp
        }
        println("seed=$seed total=$total/1000")
        assertTrue(total>=950)
    }
    @Test fun development() = bench(42017)
    @Test fun evaluation() = bench(2159928)
    @Test fun freshEvaluation() = bench(3575494)

    @Test fun personalBaselineUsesOnlyEarlierDatesAndBeatsPooledOnUnseenDays() {
        val j=Journal()
        for(i in 1..120) {
            val weekend=today.minusDays(i.toLong()).dayOfWeek.value>=6
            repeat(if(weekend) 8 else 3) { j.add(i,480+it*20) }
        }
        val t=j.read()
        var pooledError=0.0
        var modelError=0.0
        for(i in 1..28) {
            val date=today.minusDays(i.toLong())
            val before=Tracking(t.data,clock,date)
            val b=before.personalBaseline(clock.boundary(date)+12*3600000L)!!
            val y=t.day(date).logs.size
            assertTrue((b.training+b.validation).all { it<date })
            pooledError+=abs(3.0-y)
            modelError+=abs(b.typical-y)
        }
        println("28 unseen days: personalized MAE=${modelError/28} pooled MAE=${pooledError/28}")
        assertTrue(modelError<pooledError)
    }

    @Test fun noClaimsFromSparseOrReopenedHistory() {
        val j=Journal()
        for (i in 1..42) j.add(i,600-i*2)
        val t=j.read()
        assertNotNull(t.firstTrend())
        val invalid=Tracking(t.data.copy(entries=t.data.entries.drop(5)),clock,today)
        assertNull(invalid.firstTrend())
        assertTrue(Tracking(t.data.copy(checks=emptyMap()),clock,today).links.isEmpty())
        assertNull(Tracking(t.data.copy(checks=emptyMap()),clock,today).personalBaseline(clock.boundary(today)))
    }

    @Test fun trialFeedbackAndConflictingEvidenceAffectSuggestion() {
        val j=Journal()
        val e=Experiment(today.minusDays(7),Trial.Later,600)
        j.experiments.add(e)
        for(i in 1..14) j.add(i,if(i<8) 630 else 540)
        assertEquals(Trial.Later,j.read().suggestion({0},{false})?.trial)
        assertNotEquals(Trial.Later,j.read().suggestion({0},{it=="first"})?.trial)
        val reverse=Journal()
        reverse.experiments.add(e)
        for(i in 1..14) reverse.add(i,if(i<8) 540 else 630)
        assertNotEquals(Trial.Later,reverse.read().suggestion({3},{false})?.trial)
    }

    @Test fun singleLateJumpAfterSmallFluctuationsIsNotGradual() {
        val j=Journal()
        val medians=listOf(483,486,489,485,489,544)
        for(i in 1..42) j.add(i,medians[(42-i)/7])
        assertNull(j.read().firstTrend())
    }

    @Test fun unrelatedNoisyHistoryIsUsuallySilent() = checkNoise(698273,42)
    @Test fun newRandomHistoriesAreUsuallySilent() = checkNoise(819113,42)
    @Test fun newShortHistoriesAreUsuallySilent() = checkNoise(623761,14)

    private fun checkNoise(seed: Int,length: Int) {
        val r=Random(seed)
        var segment=0
        var trend=0
        var link=0
        repeat(500) {
            val j=Journal()
            for (age in 1..length) {
                for(h in listOf(7,12,17,21)) repeat(r.nextInt(1,5)) { k ->
                    j.add(age,h*60+k*12+r.nextInt(9),contexts.random(r))
                }
            }
            val t=j.read()
            if(t.segmentShift()!=null) segment++
            if(t.firstTrend()!=null) trend++
            if(t.contextLink()!=null) link++
        }
        println("seed=$seed length=$length 500 random journals: segment=$segment trend=$trend context=$link")
        assertTrue(segment+trend+link<=25)
    }
}
