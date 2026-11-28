package com.ccreminder.app

import com.ccreminder.app.notifications.BillNotificationHelper
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BillReminderTest {

    @Test
    fun filterBillsForReminder_allUnpaidWhenToggleOff() {
        val payments = listOf(
            JsonParser.parseString("""{"_id":"1","is_paid":false,"due_date":"2026-12-20"}""").asJsonObject,
            JsonParser.parseString("""{"_id":"2","is_paid":true,"due_date":"2026-11-29"}""").asJsonObject
        )
        val today = LocalDate.of(2026, 11, 28)
        val result = BillNotificationHelper.filterBillsForReminder(payments, onlyDueUnder3Days = false, today = today)
        assertEquals(1, result.size)
        assertEquals("1", result[0].get("_id").asString)
    }

    @Test
    fun filterBillsForReminder_onlyDueUnder3Days() {
        val payments = listOf(
            JsonParser.parseString("""{"_id":"overdue","is_paid":false,"due_date":"2026-11-27"}""").asJsonObject,
            JsonParser.parseString("""{"_id":"due1","is_paid":false,"due_date":"2026-11-29"}""").asJsonObject,
            JsonParser.parseString("""{"_id":"due2","is_paid":false,"due_date":"30-11-2026"}""").asJsonObject,
            JsonParser.parseString("""{"_id":"due3","is_paid":false,"due_date":"2026-12-01"}""").asJsonObject,
            JsonParser.parseString("""{"_id":"paid","is_paid":true,"due_date":"2026-11-29"}""").asJsonObject
        )
        val today = LocalDate.of(2026, 11, 28)
        val result = BillNotificationHelper.filterBillsForReminder(payments, onlyDueUnder3Days = true, today = today)
        val ids = result.map { it.get("_id").asString }
        assertEquals(listOf("overdue", "due1", "due2"), ids)
    }
}
