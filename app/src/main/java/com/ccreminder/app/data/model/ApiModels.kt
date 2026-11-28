package com.ccreminder.app.data.model

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

// --- Request Schemas from openapi.json (CC Reminder) ---

data class CardRequest(
    val last4: String,
    @SerializedName("bank_name") val bankName: String,
    @SerializedName("bill_day") val billDay: Int,
    @SerializedName("due_day") val dueDay: Int,
    @SerializedName("biller_id") val billerId: String? = null,
    @SerializedName("registered_mobile") val registeredMobile: String? = null
)

data class PaymentRequest(
    @SerializedName("card_id") val cardId: String,
    val month: Int,
    val year: Int,
    val amount: Double? = null,
    @SerializedName("min_due") val minDue: Double? = null
)

data class PaymentUpdateRequest(
    @SerializedName("bill_date") val billDate: String? = null,
    @SerializedName("due_date") val dueDate: String? = null,
    @SerializedName("is_paid") val isPaid: Boolean? = null,
    val amount: Double? = null,
    @SerializedName("min_due") val minDue: Double? = null,
    @SerializedName("paid_amount") val paidAmount: Double? = null
)

// --- Error Schemas from openapi.json ---

data class ValidationError(
    val loc: List<Any>,
    val msg: String,
    val type: String
)

data class HTTPValidationError(
    val detail: List<ValidationError>? = null
)

// --- Defensive JSON Extraction Helpers for untyped 200 {} responses ---

object JsonHelpers {
    fun JsonElement?.asObjectOrNull(): JsonObject? =
        if (this != null && this.isJsonObject) this.asJsonObject else null

    fun JsonElement?.asArrayOrNull(): JsonArray? =
        if (this != null && this.isJsonArray) this.asJsonArray else null

    /**
     * Extracts a list of JsonObjects whether the API returns a raw JSON array [...]
     * or an object wrapping an array under common keys (data, items, cards, payments, etc.).
     */
    fun JsonElement?.extractObjectList(vararg preferredKeys: String): List<JsonObject> {
        if (this == null || this.isJsonNull) return emptyList()
        if (this.isJsonArray) {
            return this.asJsonArray.mapNotNull { it.asObjectOrNull() }
        }
        if (this.isJsonObject) {
            val obj = this.asJsonObject
            val keys = preferredKeys.toList() + listOf(
                "data", "items", "results", "records", "list",
                "cards", "payments", "billers", "operators"
            )
            for (k in keys) {
                val elem = obj.get(k)
                if (elem != null && elem.isJsonArray) {
                    return elem.asJsonArray.mapNotNull { it.asObjectOrNull() }
                }
            }
        }
        return emptyList()
    }

    fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val v = get(k)
            if (v != null && !v.isJsonNull && v.isJsonPrimitive) {
                return v.asString
            }
        }
        return null
    }

    fun JsonObject.extractId(vararg extraKeys: String): String? {
        val keys = extraKeys.toList() + listOf("_id", "id", "payment_id", "card_id")
        for (k in keys) {
            val v = get(k) ?: continue
            if (v.isJsonNull) continue
            if (v.isJsonPrimitive) return v.asString
            if (v.isJsonObject) {
                val oid = v.asJsonObject.get("\$oid")
                if (oid != null && oid.isJsonPrimitive) return oid.asString
            }
        }
        return null
    }

    fun JsonObject.intVal(vararg keys: String): Int? {
        for (k in keys) {
            val v = get(k)
            if (v != null && !v.isJsonNull && v.isJsonPrimitive) {
                return runCatching { v.asInt }.getOrNull()
                    ?: v.asString.toIntOrNull()
            }
        }
        return null
    }

    fun JsonObject.doubleVal(vararg keys: String): Double? {
        for (k in keys) {
            val v = get(k)
            if (v != null && !v.isJsonNull && v.isJsonPrimitive) {
                return runCatching { v.asDouble }.getOrNull()
                    ?: v.asString.toDoubleOrNull()
            }
        }
        return null
    }

    fun JsonObject.boolVal(vararg keys: String): Boolean? {
        for (k in keys) {
            val v = get(k)
            if (v != null && !v.isJsonNull && v.isJsonPrimitive) {
                val prim = v.asJsonPrimitive
                if (prim.isBoolean) return prim.asBoolean
                if (prim.isString) return prim.asString.equals("true", ignoreCase = true)
                if (prim.isNumber) return prim.asInt != 0
            }
        }
        return null
    }
}
