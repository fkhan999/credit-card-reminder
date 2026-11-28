package com.ccreminder.app

import com.ccreminder.app.data.model.CardRequest
import com.ccreminder.app.data.model.PaymentRequest
import com.ccreminder.app.data.model.PaymentUpdateRequest
import com.ccreminder.app.data.remote.CcReminderApi
import com.google.gson.Gson
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class CcReminderApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: CcReminderApi

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
            .create(CcReminderApi::class.java)
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun login_postsFormUrlEncoded() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        val res = api.login("alice", "secret")
        assertTrue(res.isSuccessful)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/login", req.path)
        assertTrue(req.getHeader("Content-Type")?.contains("application/x-www-form-urlencoded") == true)
        assertTrue(req.body.readUtf8().contains("username=alice"))
    }

    @Test
    fun addCard_postsToCardsAddTrailingSlash() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
        val res = api.addCard(CardRequest(last4 = "4321", bankName = "ICICI", billDay = 10, dueDay = 28))
        assertTrue(res.isSuccessful)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/cards/add/", req.path)
    }

    @Test
    fun getOldPayments_sendsQueryParameters() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""[]"""))
        val res = api.getOldPayments(page = 2, limit = 10, month = 11, year = 2026, cardId = "c1")
        assertTrue(res.isSuccessful)
        val req = server.takeRequest()
        assertEquals("/payments/old?page=2&limit=10&month=11&year=2026&card_id=c1", req.path)
    }

    @Test
    fun paymentLifecycle_matchesOpenApiPaths() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{}"""))

        api.createPayment(PaymentRequest(cardId = "c1", month = 11, year = 2026, amount = 1200.0))
        api.updatePayment("p1", PaymentUpdateRequest(isPaid = true, paidAmount = 1200.0))
        api.fetchBillForPayment("p1")

        assertEquals("/payments", server.takeRequest().path)
        assertEquals("/payments/p1", server.takeRequest().path)
        assertEquals("/payments/p1/fetch-bill", server.takeRequest().path)
    }
}
