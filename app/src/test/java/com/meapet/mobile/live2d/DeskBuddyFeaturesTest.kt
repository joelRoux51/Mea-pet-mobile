package com.meapet.mobile.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskBuddyFeaturesTest {

    @Test
    fun `sound engine generates non-empty clamped PCM buffers for all beep types`() {
        for (type in DeskBuddyBeepType.entries) {
            val pcm = DeskBuddySoundEngine.generateBeepPcm(type)
            assertTrue("Expected non-empty PCM for $type", pcm.isNotEmpty())
            assertTrue("Expected peak amplitude > 0 for $type", pcm.any { it.toInt() != 0 })
        }
    }

    @Test
    fun `sound engine maps canonical emotions to appropriate retro beep types`() {
        assertEquals(DeskBuddyBeepType.WINK, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_CLIN_DOEIL))
        assertEquals(DeskBuddyBeepType.SURPRISE, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_SURPRISE))
        assertEquals(DeskBuddyBeepType.AFFECTION, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_ROUGIR))
        assertEquals(DeskBuddyBeepType.CURIOUS, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_CURIOSITE))
        assertEquals(DeskBuddyBeepType.ANGRY, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_COLERE))
        assertEquals(DeskBuddyBeepType.SLEEPY, DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_FATIGUE))
        assertNull(DeskBuddySoundEngine.beepForEmotion(Live2dEmotion.EMOTION_NORMAL))
    }

    @Test
    fun `weather service parses Open-Meteo geocoding and forecast payloads`() {
        val geoJson = """
            {"results":[{"name":"Lyon","latitude":45.75,"longitude":4.85}]}
        """.trimIndent()
        val coords = DeskBuddyWeatherService.parseGeocoding(geoJson)
        assertNotNull(coords)
        assertEquals("Lyon", coords?.label)
        assertEquals(45.75, coords!!.lat, 0.001)

        val forecastJson = """
            {"current":{"temperature_2m":17.6,"weather_code":61}}
        """.trimIndent()
        val weather = DeskBuddyWeatherService.parseForecast(forecastJson, "Lyon", 123_456L)
        assertNotNull(weather)
        assertEquals(18, weather?.temperatureC)
        assertEquals(DeskBuddyWeatherCondition.RAIN, weather?.condition)
        assertEquals("Lyon", weather?.cityName)
    }

    @Test
    fun `weather service maps WMO codes and resolves timezone defaults`() {
        assertEquals(DeskBuddyWeatherCondition.CLEAR, DeskBuddyWeatherService.mapWmoCode(0))
        assertEquals(DeskBuddyWeatherCondition.PARTLY_CLOUDY, DeskBuddyWeatherService.mapWmoCode(2))
        assertEquals(DeskBuddyWeatherCondition.CLOUDY, DeskBuddyWeatherService.mapWmoCode(3))
        assertEquals(DeskBuddyWeatherCondition.FOG, DeskBuddyWeatherService.mapWmoCode(45))
        assertEquals(DeskBuddyWeatherCondition.SNOW, DeskBuddyWeatherService.mapWmoCode(73))
        assertEquals(DeskBuddyWeatherCondition.STORM, DeskBuddyWeatherService.mapWmoCode(95))
        assertEquals("Paris", DeskBuddyWeatherService.resolveDefaultCoordinates("Europe/Paris").label)
        assertEquals("Tokyo", DeskBuddyWeatherService.resolveDefaultCoordinates("Asia/Tokyo").label)
    }

    @Test
    fun `calendar helper round-trips quick reminders JSON cleanly`() {
        val items = listOf(
            DeskBuddyReminder(id = "1", title = "Call Alex", timeHm = "14:00", fromCalendar = false, done = false),
            DeskBuddyReminder(id = "2", title = "Drink water", timeHm = "", fromCalendar = false, done = true)
        )
        val encoded = DeskBuddyCalendarHelper.encodeReminders(items)
        val decoded = DeskBuddyCalendarHelper.decodeReminders(encoded)
        assertEquals(items, decoded)
        assertTrue(DeskBuddyCalendarHelper.decodeReminders("invalid json").isEmpty())
    }
}
