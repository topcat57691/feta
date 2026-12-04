package uk.co.feta.widget

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
internal fun JSONObject.items(key: String) = (optJSONArray(key) ?: JSONArray()).objects()

internal object Api {
    const val BASE = "https://feta.topcat57691.workers.dev"
    private val client = OkHttpClient.Builder().callTimeout(2800, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).build()
    fun call(path: String, method: String = "GET", data: JSONObject? = null): JSONObject {
        val request = Request.Builder().url(BASE + path).header("x-feta-date", LocalDate.now().toString())
            .method(method, data?.toString()?.toRequestBody("application/json".toMediaType())).build()
        return client.newCall(request).execute().use {
            if (!it.isSuccessful) error("FETA returned HTTP " + it.code)
            JSONObject(it.body?.string() ?: error("Empty response"))
        }
    }
    fun state() = call("/api/household")
    fun auth(id: String, pin: String) = call("/api/auth/person", "POST", JSONObject().put("personId", id).put("pin", pin)).optBoolean("ok")
    fun person(id: String, key: String, value: Int) = call("/api/people/" + id, "PATCH", JSONObject().put(key, value))
    fun health(id: String) = call("/api/people/" + id + "/daily", "POST", JSONObject().put("key", "feelingOkay"))
    fun laundry(id: String, person: String, action: String) = call("/api/laundry/" + id + "/transition", "POST", JSONObject().put("personId", person).put("action", action))
    fun createLaundry(person: String) = call("/api/laundry", "POST", JSONObject().put("personId", person))
    fun dishes(person: String) = call("/api/flows/dishwasher/advance", "POST", JSONObject().put("personId", person))
}
