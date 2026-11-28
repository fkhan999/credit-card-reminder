package com.ccreminder.app

import com.ccreminder.app.data.model.JsonHelpers.boolVal
import com.ccreminder.app.data.model.JsonHelpers.doubleVal
import com.ccreminder.app.data.model.JsonHelpers.extractObjectList
import com.ccreminder.app.data.model.JsonHelpers.intVal
import com.ccreminder.app.data.model.JsonHelpers.str
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiModelsTest {

    @Test
    fun extractObjectList_handlesRawJsonArray() {
        val elem = JsonParser.parseString("""[{"bank_name":"HDFC","last4":"1234","bill_day":15}]""")
        val list = elem.extractObjectList("cards")
        assertEquals(1, list.size)
        assertEquals("HDFC", list[0].str("bank_name"))
        assertEquals("1234", list[0].str("last4"))
        assertEquals(15, list[0].intVal("bill_day"))
    }

    @Test
    fun extractObjectList_handlesWrappedObject() {
        val elem = JsonParser.parseString("""{"payments":[{"amount":4500.5,"is_paid":true}]}""")
        val list = elem.extractObjectList("payments")
        assertEquals(1, list.size)
        assertEquals(4500.5, list[0].doubleVal("amount")!!, 0.001)
        assertEquals(true, list[0].boolVal("is_paid"))
    }

    @Test
    fun extractObjectList_handlesNullAndMissingFields() {
        val elem = JsonParser.parseString("""{"data":[]}""")
        assertTrue(elem.extractObjectList("cards").isEmpty())
        val obj = JsonParser.parseString("""{"title":null}""").asJsonObject
        assertNull(obj.str("title"))
        assertNull(obj.intVal("missing"))
    }
}
