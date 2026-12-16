package com.meapet.mobile.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DeskBuddyCompanionEngineTest {

    @Test
    fun `resolveVisualPhase rotates style and accent when autoSwitch enabled`() {
        val p0 = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = 0L,
            autoSwitchEnabled = true,
            manualStyleOffset = 0,
            clockPinned = false
        )
        val p1 = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = DeskBuddyCompanionEngine.STYLE_SWITCH_INTERVAL_MS,
            autoSwitchEnabled = true,
            manualStyleOffset = 0,
            clockPinned = false
        )
        val p2 = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = DeskBuddyCompanionEngine.STYLE_SWITCH_INTERVAL_MS * 2,
            autoSwitchEnabled = true,
            manualStyleOffset = 0,
            clockPinned = false
        )

        assertEquals(DeskBuddyStyle.VECTOR_SMOOTH, p0.style)
        assertEquals(DeskBuddyAccent.ELECTRIC_CYAN, p0.accent)
        assertEquals(DeskBuddyStyle.PIXEL_OLED, p1.style)
        assertEquals(DeskBuddyAccent.ESP_PERIWINKLE, p1.accent)
        assertEquals(DeskBuddyStyle.ALITA_CYBER_EYES, p2.style)
        assertEquals(DeskBuddyAccent.NEON_MINT, p2.accent)
    }

    @Test
    fun `resolveVisualPhase respects manual offset and clock pin when autoSwitch disabled`() {
        val manual = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = DeskBuddyCompanionEngine.CLOCK_CYCLE_MS - 1_000L,
            autoSwitchEnabled = false,
            manualStyleOffset = 1,
            clockPinned = false
        )
        assertEquals(DeskBuddyStyle.PIXEL_OLED, manual.style)
        assertEquals(DeskBuddyAccent.ESP_PERIWINKLE, manual.accent)
        assertFalse(manual.isClockFocus)

        val pinned = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = 1_000L,
            autoSwitchEnabled = false,
            manualStyleOffset = 0,
            clockPinned = true
        )
        assertTrue(pinned.isClockFocus)
    }

    @Test
    fun `resolveVisualPhase enters periodic clock focus window when autoSwitch enabled`() {
        val insideClockWindow = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = DeskBuddyCompanionEngine.CLOCK_CYCLE_MS - 2_000L,
            autoSwitchEnabled = true,
            manualStyleOffset = 0,
            clockPinned = false
        )
        assertTrue(insideClockWindow.isClockFocus)
    }

    @Test
    fun `format helpers return zero-padded time and localized tags`() {
        val sample = LocalDateTime.of(2026, 12, 15, 9, 7)
        assertEquals("09:07", DeskBuddyCompanionEngine.formatClockHm(sample))
        assertEquals("25:00", DeskBuddyCompanionEngine.formatFocusRemaining(25 * 60))
        assertEquals("00:00", DeskBuddyCompanionEngine.formatFocusRemaining(-5))
        assertEquals("Pixel-LED", DeskBuddyCompanionEngine.styleDisplayTag(DeskBuddyStyle.PIXEL_OLED, "fr"))
        assertEquals("Vector / EMO", DeskBuddyCompanionEngine.styleDisplayTag(DeskBuddyStyle.VECTOR_SMOOTH, "en"))
        assertEquals("漫画机甲", DeskBuddyCompanionEngine.styleDisplayTag(DeskBuddyStyle.ALITA_CYBER_EYES, "zh"))
    }

    @Test
    fun `buildProactiveCheckIn warns on low battery and includes current time`() {
        val dt = LocalDateTime.of(2026, 12, 15, 14, 30)
        val lowBatFr = DeskBuddyCompanionEngine.buildProactiveCheckIn(dt, batteryPct = 12, langCode = "fr") { 0 }
        assertEquals(Live2dEmotion.EMOTION_FATIGUE, lowBatFr.emotion)
        assertTrue(lowBatFr.text.contains("12%"))
        assertTrue(lowBatFr.text.contains("14:30"))

        val lowBatEn = DeskBuddyCompanionEngine.buildProactiveCheckIn(dt, batteryPct = 10, langCode = "en") { 0 }
        assertEquals(Live2dEmotion.EMOTION_FATIGUE, lowBatEn.emotion)
        assertTrue(lowBatEn.text.contains("10%"))
        assertTrue(lowBatEn.text.contains("14:30"))
    }

    @Test
    fun `buildProactiveCheckIn covers day periods and clock announcements`() {
        val periods = listOf(8, 12, 16, 20, 2)
        for (hour in periods) {
            val dt = LocalDateTime.of(2026, 12, 15, hour, 45)
            val line = DeskBuddyCompanionEngine.buildProactiveCheckIn(dt, batteryPct = 85, langCode = "fr") { 0 }
            assertTrue("Expected $hour:45 in '${line.text}'", line.text.contains(String.format("%02d:45", hour)))
            assertTrue(line.emotion.isNotBlank())
        }
    }

    @Test
    fun `shake and pomodoro reactions and Alita prompt produce valid outputs`() {
        val shake = DeskBuddyCompanionEngine.shakeReaction("fr") { 0 }
        assertEquals(Live2dEmotion.EMOTION_SURPRISE, shake.emotion)
        assertTrue(shake.text.isNotBlank())

        val done = DeskBuddyCompanionEngine.pomodoroCompleteReaction("fr")
        assertEquals(Live2dEmotion.EMOTION_JOIE, done.emotion)
        assertTrue(done.switchBriefToAlita)
        assertTrue(done.text.contains("25 min"))

        val prompt = DeskBuddyCompanionEngine.buildAlitaCheckInPrompt(
            now = LocalDateTime.of(2026, 12, 15, 16, 5),
            batteryPct = 77,
            langCode = "fr"
        )
        assertTrue(prompt.contains("16:05"))
        assertTrue(prompt.contains("77%"))
        assertTrue(prompt.contains("[EMOTION:"))
    }

    @Test
    fun `resolveIdleActivity selects time-appropriate activity and yields to clock or speech`() {
        val midCycleMs = 15_000L // inside active window 12_000L..24_000L

        val morning = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 8, 30),
            nowMs = midCycleMs,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = false,
            focusActive = false,
            isClockFocus = false
        )
        assertEquals(DeskBuddyIdleActivity.COFFEE_BREAK, morning)

        val afternoon = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 15, 0),
            nowMs = midCycleMs,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = false,
            focusActive = false,
            isClockFocus = false
        )
        assertEquals(DeskBuddyIdleActivity.MUSIC_HEADPHONES, afternoon)

        val night = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 23, 45),
            nowMs = midCycleMs,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = false,
            focusActive = false,
            isClockFocus = false
        )
        assertEquals(DeskBuddyIdleActivity.COUNTING_SHEEP, night)

        val suppressedByClock = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 8, 30),
            nowMs = midCycleMs,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = false,
            focusActive = true,
            isClockFocus = true
        )
        assertEquals(DeskBuddyIdleActivity.NONE, suppressedByClock)

        val suppressedBySpeaking = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 8, 30),
            nowMs = midCycleMs,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = true,
            focusActive = false,
            isClockFocus = false
        )
        assertEquals(DeskBuddyIdleActivity.NONE, suppressedBySpeaking)

        val focusModeMusic = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = LocalDateTime.of(2026, 12, 16, 2, 0),
            nowMs = 1_000L, // outside idle cycle window
            baseCanonicalEmotion = Live2dEmotion.EMOTION_NORMAL,
            isSpeaking = false,
            focusActive = true,
            isClockFocus = false
        )
        assertEquals(DeskBuddyIdleActivity.MUSIC_HEADPHONES, focusModeMusic)
    }

    @Test
    fun `daily briefing and mic wake produce localized emotion lines`() {
        val dt = LocalDateTime.of(2026, 12, 16, 9, 15)
        val weather = DeskBuddyWeatherInfo(
            temperatureC = 14,
            condition = DeskBuddyWeatherCondition.PARTLY_CLOUDY,
            cityName = "Paris",
            updatedAtMs = 1_000L
        )
        val reminder = DeskBuddyReminder(
            id = "r1",
            title = "Standup",
            timeHm = "10:00"
        )
        val line = DeskBuddyCompanionEngine.buildDailyBriefingLine(
            now = dt,
            batteryPct = 82,
            weather = weather,
            nextReminder = reminder,
            langCode = "fr"
        )
        assertEquals(Live2dEmotion.EMOTION_CURIOSITE, line.emotion)
        assertTrue(line.text.contains("09:15"))
        assertTrue(line.text.contains("Paris"))
        assertTrue(line.text.contains("14°C"))
        assertTrue(line.text.contains("Standup"))

        val prompt = DeskBuddyCompanionEngine.buildDailyBriefingPrompt(
            now = dt,
            batteryPct = 82,
            weather = weather,
            nextReminder = reminder,
            langCode = "en"
        )
        assertTrue(prompt.contains("09:15"))
        assertTrue(prompt.contains("Paris"))
        assertTrue(prompt.contains("Standup"))
        assertTrue(prompt.contains("[EMOTION:"))

        val wake = DeskBuddyCompanionEngine.micWakeReaction("fr") { 0 }
        assertEquals(Live2dEmotion.EMOTION_CURIOSITE, wake.emotion)
        assertTrue(wake.text.isNotBlank())
    }

    @Test
    fun `preferred accent and accessory helpers resolve and cycle cleanly`() {
        assertEquals(DeskBuddyAccent.CYBER_PINK, DeskBuddyAccent.fromPref("cyber_pink"))
        assertEquals(DeskBuddyAccent.AUTO, DeskBuddyAccent.fromPref("unknown"))
        assertEquals(DeskBuddyAccent.ELECTRIC_CYAN, DeskBuddyAccent.next(DeskBuddyAccent.AUTO))
        assertEquals(DeskBuddyAccent.AUTO, DeskBuddyAccent.next(DeskBuddyAccent.CYBER_PINK))

        assertEquals(DeskBuddyAccessory.SUNGLASSES, DeskBuddyAccessory.fromPref("sunglasses"))
        assertEquals(DeskBuddyAccessory.NONE, DeskBuddyAccessory.fromPref("bad"))
        assertEquals(DeskBuddyAccessory.SUNGLASSES, DeskBuddyAccessory.next(DeskBuddyAccessory.NONE))
        assertEquals(DeskBuddyAccessory.NONE, DeskBuddyAccessory.next(DeskBuddyAccessory.CYBER_VISOR))

        val forced = DeskBuddyCompanionEngine.resolveVisualPhase(
            baseStyle = DeskBuddyStyle.VECTOR_SMOOTH,
            nowMs = DeskBuddyCompanionEngine.STYLE_SWITCH_INTERVAL_MS,
            autoSwitchEnabled = true,
            manualStyleOffset = 0,
            clockPinned = false,
            preferredAccent = DeskBuddyAccent.MATRIX_GREEN
        )
        assertEquals(DeskBuddyAccent.MATRIX_GREEN, forced.accent)
    }

    @Test
    fun `wellness manual override beats emotion and speech but yields to clock focus`() {
        val dt = LocalDateTime.of(2026, 12, 16, 15, 0)
        val activeWater = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = dt,
            nowMs = 1_000L,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_JOIE,
            isSpeaking = true,
            focusActive = false,
            isClockFocus = false,
            manualOverride = DeskBuddyIdleActivity.WATER_GLASS
        )
        assertEquals(DeskBuddyIdleActivity.WATER_GLASS, activeWater)

        val suppressedByClock = DeskBuddyCompanionEngine.resolveIdleActivity(
            now = dt,
            nowMs = 1_000L,
            baseCanonicalEmotion = Live2dEmotion.EMOTION_CALME,
            isSpeaking = false,
            focusActive = false,
            isClockFocus = true,
            manualOverride = DeskBuddyIdleActivity.EYE_REST_20
        )
        assertEquals(DeskBuddyIdleActivity.NONE, suppressedByClock)
    }

    @Test
    fun `desk guard and wellness companion lines localize cleanly`() {
        val armed = DeskBuddyCompanionEngine.deskGuardArmedLine("fr")
        assertEquals(Live2dEmotion.EMOTION_SERIEUX, armed.emotion)
        assertTrue(armed.text.contains("Gardien"))

        val alertAudio = DeskBuddyCompanionEngine.deskGuardAlertLine("14:22", isAudioTrigger = true, langCode = "fr")
        assertEquals(Live2dEmotion.EMOTION_COLERE, alertAudio.emotion)
        assertTrue(alertAudio.text.contains("14:22"))

        val alertMotion = DeskBuddyCompanionEngine.deskGuardAlertLine("14:23", isAudioTrigger = false, langCode = "en")
        assertEquals(Live2dEmotion.EMOTION_COLERE, alertMotion.emotion)
        assertTrue(alertMotion.text.contains("14:23"))

        val water = DeskBuddyCompanionEngine.wellnessReminderLine(isHydration = true, langCode = "fr")
        assertEquals(Live2dEmotion.EMOTION_JOIE, water.emotion)
        assertTrue(water.text.contains("eau"))

        val eyes = DeskBuddyCompanionEngine.wellnessReminderLine(isHydration = false, langCode = "fr")
        assertEquals(Live2dEmotion.EMOTION_CALME, eyes.emotion)
        assertTrue(eyes.text.contains("20-20-20"))
    }
}
