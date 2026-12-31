package dev.stride.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WorkoutStartTest {
    private val ready = Snapshot(
        speed = 0.0, incline = 0.0, targetSpeed = 0.0, targetIncline = 0.0,
        distance = 0.0, elapsed = 0.0, calories = 0.0, pulse = 0, fan = 0,
        session = Session.READY, workout = "workout", dmk = false, runawayKph = 0.0,
        ramping = "", phaseLeft = 0.0, boardMode = FitPro.Mode.IDLE,
        avgSpeed = 0.0, maxSpeed = 0.0, avgIncline = 0.0, maxIncline = 0.0,
    )

    @Test fun `key reports require a valid complete record`() {
        val device = FitPro.Dev.TREADMILL
        val field = FitPro.Field.KEY_OBJECT
        val request = FitPro.readWrite(device, listOf(field))
        assertEquals(0, request[3].toInt())
        val response = ByteArray(FitPro.expectedLength(listOf(field)))
        response[0] = device
        response[1] = response.size.toByte()
        response[2] = FitPro.Cmd.READ_WRITE_DATA.toByte()
        response[3] = FitPro.Status.DONE.toByte()
        response[4] = 2
        response[response.lastIndex] = FitPro.checksum(response, response.size)
        assertEquals(2, FitPro.keyObject(response, device)!![0].toInt())
        assertNull(FitPro.keyObject(response, FitPro.Dev.MAIN))
        assertNull(FitPro.keyObject(response.copyOf(5), device))
        response[4] = 3
        assertNull(FitPro.keyObject(response, device))
    }

    @Test fun `a split start advances to speed exactly once after Run is confirmed`() {
        val run = mapOf(FitPro.Field.WORKOUT_MODE to FitPro.Mode.RUNNING.toDouble())
        val pace = mapOf(FitPro.Field.KPH to 3.2, FitPro.Field.GRADE to 0.0)
        val request = run + pace
        val start = FitPro.Write(request)
        assertSame(request, start.request)
        assertEquals(run, start.packet)
        assertNull(start.remaining(FitPro.Mode.RESULTS))
        assertNull(start.remaining(FitPro.Mode.PAUSE))
        assertNull(start.remaining(null))
        val next = FitPro.Write(start.remaining(FitPro.Mode.RUNNING)!!)
        assertEquals(pace, next.packet)
        assertNull(next.remaining(FitPro.Mode.RUNNING))
    }

    @Test fun `warm-up ends only above the displayed pace`() {
        assertEquals(false, Session.aboveWarmupPace(1.6, 3.2, false))
        assertEquals(false, Session.aboveWarmupPace(3.21, 3.2, false))
        assertEquals(false, Session.aboveWarmupPace(3.22, 3.2, false))
        assertEquals(true, Session.aboveWarmupPace(3.38, 3.2, false))
        assertEquals(true, Session.aboveWarmupPace(4.83, 3.2, false))
        assertEquals(false, Session.aboveWarmupPace(3.2, 3.2, true))
        assertEquals(true, Session.aboveWarmupPace(3.3, 3.2, true))
    }

    @Test fun `a console run uses its target from a ready idle or paused board`() {
        for (mode in listOf(FitPro.Mode.IDLE, FitPro.Mode.PAUSE)) {
            val previous = ready.copy(boardMode = mode)
            for (pace in listOf(1.6, 3.22, 8.05, 19.0)) {
                assertEquals(pace, previous.consolePace(FitPro.Mode.RUNNING, pace, 1.6, 19.0))
            }
        }
    }

    @Test fun `only a console pause can be resumed by a fresh controller run`() {
        val paused = ready.copy(session = Session.PAUSED, boardMode = FitPro.Mode.PAUSE)
        assertEquals(1.6, paused.consolePace(FitPro.Mode.RUNNING, 1.6, 0.8, 19.31, true))
        assertNull(paused.consolePace(FitPro.Mode.RUNNING, 1.6, 0.8, 19.31))
        assertNull(paused.copy(dmk = true).consolePace(FitPro.Mode.RUNNING, 1.6, 0.8, 19.31, true))
        assertNull(paused.copy(boardMode = FitPro.Mode.RESULTS)
            .consolePace(FitPro.Mode.RUNNING, 1.6, 0.8, 19.31, true))
        assertNull(paused.consolePace(FitPro.Mode.RUNNING, 0.0, 0.8, 19.31, true))
    }

    @Test fun `stale or unsafe telemetry cannot start a workout`() {
        for (frame in listOf(
            ready.copy(session = Session.WELCOME), ready.copy(session = Session.PAUSED),
            ready.copy(session = Session.SUMMARY), ready.copy(planKind = "session"),
            ready.copy(boardMode = FitPro.Mode.RESULTS), ready.copy(boardMode = FitPro.Mode.RUNNING),
            ready.copy(boardOk = false), ready.copy(boardLocked = true), ready.copy(dmk = true),
            ready.copy(runawayKph = 1.0), ready.copy(beltKph = Session.STOPPED_KPH),
        )) {
            assertNull(frame.consolePace(FitPro.Mode.RUNNING, 3.2, 1.6, 19.0))
        }
        for (pace in listOf(null, 0.0, 1.5, 19.1, Double.NaN)) {
            assertNull(ready.consolePace(FitPro.Mode.RUNNING, pace, 1.6, 19.0))
        }
        assertNull(ready.consolePace(FitPro.Mode.PAUSE, 3.2, 1.6, 19.0))
        assertNull(ready.consolePace(FitPro.Mode.DMK, 3.2, 1.6, 19.0))
    }
}
