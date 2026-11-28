package com.ccreminder.app.data.remote

import com.ccreminder.app.data.model.CardRequest
import com.ccreminder.app.data.model.PaymentRequest
import com.ccreminder.app.data.model.PaymentUpdateRequest
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit service for CC Reminder endpoints in openapi.json (Auth, Cards, Billers, Ntfy, Payments).
 */
interface CcReminderApi {

    // --- Auth ---

    @FormUrlEncoded
    @POST("login")
    suspend fun login(
        @Field("username") username: String,
        @Field("password") password: String
    ): Response<ResponseBody>

    @GET("logout")
    suspend fun logout(): Response<ResponseBody>

    @GET("secure")
    suspend fun checkSecure(): Response<ResponseBody>

    // --- Cards, Billers & Ntfy ---

    @GET("cards")
    suspend fun getCards(): Response<JsonElement>

    @POST("cards/add/")
    suspend fun addCard(@Body card: CardRequest): Response<JsonElement>

    @DELETE("cards/{card_id}")
    suspend fun deleteCard(@Path("card_id") cardId: String): Response<JsonElement>

    @GET("cards/billers")
    suspend fun getBillers(): Response<JsonElement>

    @POST("cards/billers")
    suspend fun upsertBiller(@Body payload: JsonObject): Response<JsonElement>

    @DELETE("cards/billers/{biller_id}")
    suspend fun deleteBiller(@Path("biller_id") billerId: String): Response<JsonElement>

    @GET("cards/ntfy-topic")
    suspend fun getNtfyTopic(): Response<JsonElement>

    @POST("cards/ntfy-topic")
    suspend fun saveNtfyTopic(@Body payload: JsonObject): Response<JsonElement>

    @POST("cards/ntfy-test")
    suspend fun testNtfyNotification(): Response<JsonElement>

    @POST("cards/ntfy-generate")
    suspend fun generateNtfyTopic(): Response<JsonElement>

    // --- Payments ---

    @GET("payments")
    suspend fun getPayments(): Response<JsonElement>

    @POST("payments")
    suspend fun createPayment(@Body request: PaymentRequest): Response<JsonElement>

    @PUT("payments/{payment_id}")
    suspend fun updatePayment(
        @Path("payment_id") paymentId: String,
        @Body request: PaymentUpdateRequest
    ): Response<JsonElement>

    @DELETE("payments/{payment_id}")
    suspend fun deletePayment(@Path("payment_id") paymentId: String): Response<JsonElement>

    @POST("payments/{payment_id}/fetch-bill")
    suspend fun fetchBillForPayment(@Path("payment_id") paymentId: String): Response<JsonElement>

    @GET("payments/old")
    suspend fun getOldPayments(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("month") month: Int? = null,
        @Query("year") year: Int? = null,
        @Query("card_id") cardId: String? = null
    ): Response<JsonElement>

    @GET("payments/analytics")
    suspend fun getPaymentAnalytics(
        @Query("card_id") cardId: String? = null,
        @Query("months") months: Int = 12
    ): Response<JsonElement>

    @POST("payments/sync-all")
    suspend fun syncAllPayments(): Response<JsonElement>

    @GET("payments/last-sync-time")
    suspend fun getLastSyncTime(): Response<JsonElement>
}
