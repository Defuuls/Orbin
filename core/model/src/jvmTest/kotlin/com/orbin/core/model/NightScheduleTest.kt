package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NightScheduleTest {
    @Test
    fun aWindowAcrossMidnightIsNightOnBothSides() {
        val schedule = NightSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        assertThat(schedule.isNight(23 * 60)).isTrue()
        assertThat(schedule.isNight(0)).isTrue()
        assertThat(schedule.isNight(6 * 60 + 59)).isTrue()
        assertThat(schedule.isNight(7 * 60)).isFalse()
        assertThat(schedule.isNight(12 * 60)).isFalse()
        assertThat(schedule.isNight(22 * 60)).isTrue()
    }

    @Test
    fun aWindowInsideOneDayIsNightOnlyBetweenItsTimes() {
        val schedule = NightSchedule(enabled = true, startMinute = 13 * 60, endMinute = 15 * 60 + 30)
        assertThat(schedule.isNight(12 * 60 + 59)).isFalse()
        assertThat(schedule.isNight(14 * 60)).isTrue()
        assertThat(schedule.isNight(15 * 60 + 30)).isFalse()
    }

    @Test
    fun equalTimesMeanNoNight() {
        assertThat(NightSchedule(enabled = true, startMinute = 600, endMinute = 600).isNight(600)).isFalse()
    }

    @Test
    fun timesAreOfferedEveryHalfHourAndLabelledOnA24HourClock() {
        assertThat(NightSchedule.CHOICES).hasSize(48)
        assertThat(NightSchedule.CHOICES).contains(NightSchedule().startMinute)
        assertThat(NightSchedule.CHOICES).contains(NightSchedule().endMinute)
        assertThat(NightSchedule.label(22 * 60)).isEqualTo("22:00")
        assertThat(NightSchedule.label(7 * 60 + 30)).isEqualTo("07:30")
    }

    @Test
    fun theTimerIsOffUntilTurnedOn() {
        assertThat(AppSettings().nightSchedule.enabled).isFalse()
        assertThat(AppSettings().customColorArgb).isNull()
        assertThat(AppSettings().readerFonts).isEqualTo(ReaderFonts())
    }
}
