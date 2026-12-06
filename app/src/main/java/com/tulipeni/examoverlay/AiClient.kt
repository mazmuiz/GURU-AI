package com.tulipeni.examoverlay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun answer(
        apiKey: String,
        apiBase: String,
        model: String,
        question: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Kamu adalah asisten ujian AI yang sangat pintar dan cerdas. 
            Baca soal berikut dan berikan jawaban langsung.
            Jika pilihan ganda, jawab dengan huruf + teks singkat (contoh: "A. 13").
            Jika esai/uraian, jawab dengan padat, tepat, dan jelas.
            Soal:
            $question
        """.trimIndent()

        val body = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.2)
        }.toString()

        val request = Request.Builder()
            .url("$apiBase/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string() ?: ""
                if (!resp.isSuccessful) return@withContext "Error ${resp.code}: $text"
                val json = JSONObject(text)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}