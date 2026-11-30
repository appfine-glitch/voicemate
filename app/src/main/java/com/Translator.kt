package com.voicemate

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Context-aware English -> everyday Hindi via the Anthropic Messages API. Only the cleaned text is sent, never screenshots. */
object Translator {
    private const val SYSTEM = "Translate English game dialogue into natural, everyday spoken Hindi in Devanagari. " +
        "Translate meaning and tone, not word for word. Keep common English loanwords as people say them " +
        "(science class -> साइंस क्लास, attend -> अटेंड), and keep character names and game terms unchanged. " +
        "Output only the translation."

    fun toHindi(text: String, key: String, model: String): String? = try {
        val body = JSONObject().put("model", model).put("max_tokens", 300).put("system", SYSTEM)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", text)))
        val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = 15000; c.doOutput = true
        c.setRequestProperty("x-api-key", key)
        c.setRequestProperty("anthropic-version", "2023-06-01")
        c.setRequestProperty("content-type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode != 200) null
        else JSONObject(c.inputStream.bufferedReader().readText())
            .getJSONArray("content").getJSONObject(0).getString("text").trim()
    } catch (e: Exception) { null }
}
