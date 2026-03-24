package com.example.demo

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object OpenAIService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun apiKeyOrError(): String? = System.getenv("OPENAI_API_KEY")

    // ------------------------------------------------------------
    // OPTION 1: Failure Scenarios (ostaje chat/completions)
    // ------------------------------------------------------------
    fun analyzeFailureScenarios(code: String): String {
        val apiKey = apiKeyOrError()
            ?: return "GRESKA: OPENAI_API_KEY nije postavljen"

        val prompt =
            "Analyze the following code as a senior engineer.\n\n" +
                    "TASK:\n" +
                    "- Identify realistic failure scenarios and edge-cases\n" +
                    "- Focus on logical/architectural and misuse risks\n" +
                    "- Do NOT refactor the code\n\n" +
                    "FORMAT (repeat per item):\n" +
                    "Title:\nTrigger:\nSymptom:\nMitigation:\n\n" +
                    "CODE:\n" +
                    "--------------------------------\n" +
                    code + "\n" +
                    "--------------------------------"

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "You are a senior software engineer and code reviewer."))
            .put(JSONObject().put("role", "user").put("content", prompt))

        val bodyJson = JSONObject()
            .put("model", "gpt-4o-mini")
            .put("messages", messages)
            .put("temperature", 0.2)

        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return "OpenAI greska: HTTP ${response.code}\n$raw"
            }

            val json = JSONObject(raw)
            return json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    // ------------------------------------------------------------
    // OPTION 2: Rewrite / Compact (STABILNO: chat/completions)
    // - vraća SAMO kod (skida ``` blokove ako ih model ipak pošalje)
    // ------------------------------------------------------------

    fun functionFlowGraph(code: String): String {
        val apiKey = System.getenv("OPENAI_API_KEY")
            ?: return "ERROR: OPENAI_API_KEY not set"

        val prompt =
            "Create a function/method call graph from the code below.\n" +
                    "Output MUST be Mermaid code only (no markdown fences, no explanation).\n" +
                    "Use: flowchart TD\n" +
                    "Node names: short (Function) or Class.method.\n" +
                    "Only include calls that are evident from the snippet.\n\n" +
                    "CODE:\n" +
                    "--------------------------------\n" +
                    code + "\n" +
                    "--------------------------------\n"

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "You output Mermaid diagrams."))
            .put(JSONObject().put("role", "user").put("content", prompt))

        val bodyJson = JSONObject()
            .put("model", "gpt-4o-mini")
            .put("messages", messages)
            .put("temperature", 0.1)

        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) return "OpenAI error: HTTP ${response.code}\n$raw"

            val json = JSONObject(raw)
            val content = json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")

            return content.trim()
                .removePrefix("```mermaid").removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
    }








    fun rewriteCode(code: String): String {
        val apiKey = apiKeyOrError()
            ?: return "ERROR: OPENAI_API_KEY not set"

        val prompt =
            "Rewrite the following code to be shorter and more concise while preserving EXACT behavior.\n" +
                    "Rules:\n" +
                    "- Do NOT change logic\n" +
                    "- Do NOT change public APIs (method names/signatures)\n" +
                    "- Do NOT add comments\n" +
                    "- Reduce duplication / boilerplate\n" +
                    "- Output ONLY the rewritten code (no explanation)\n\n" +
                    "CODE:\n" +
                    "--------------------------------\n" +
                    code + "\n" +
                    "--------------------------------"

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "You are a senior software engineer."))
            .put(JSONObject().put("role", "user").put("content", prompt))

        val bodyJson = JSONObject()
            .put("model", "gpt-4o-mini")
            .put("messages", messages)
            .put("temperature", 0.2)

        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return "OpenAI greska: HTTP ${response.code}\n$raw"
            }

            val json = JSONObject(raw)
            val content = json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")

            return stripMarkdownCodeFences(content).trim()
        }
    }

    // Ako model vrati ```java ... ``` ili ``` ... ```, ovo čisti.
    private fun stripMarkdownCodeFences(s: String): String {
        var t = s.trim()
        if (t.startsWith("```")) {
            // skini prvi fence + eventualni jezik
            t = t.removePrefix("```").trimStart()
            // ako počinje sa "java" ili "kotlin" ili slično – skini do prve nove linije
            val firstNl = t.indexOf('\n')
            if (firstNl != -1) {
                val firstLine = t.substring(0, firstNl).trim()
                if (firstLine.length <= 12 && firstLine.all { it.isLetter() }) {
                    t = t.substring(firstNl + 1)
                }
            }
            // skini završni fence
            if (t.trimEnd().endsWith("```")) {
                t = t.trimEnd().dropLast(3)
            }
        }
        return t
    }
}