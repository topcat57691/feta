package uk.co.feta.widget

import org.json.JSONObject

internal data class Job(val id: String, val state: String, val updated: String, val title: String, val subtitle: String) {
    val token get() = listOf(id,state,updated).joinToString("|")
}
internal object Model {
    fun loads(s: JSONObject) = s.items("flowInstances").filter { it.optString("flowId") == "laundry" && it.isNull("completedAt") }
    fun dishes(s: JSONObject) = s.items("flowStates").firstOrNull { it.optString("flowId") == "dishwasher" }
    fun job(s: JSONObject): Job? {
        val jobs = loads(s).mapNotNull {
            val state = it.optString("stateId")
            val title = when(state) {
                "wash-complete" -> "Wash ready"
                "wet" -> "Wet laundry"
                "dryer-complete" -> "Dryer ready"
                "ready-to-put-away" -> "Put away"
                else -> return@mapNotNull null
            }
            Job(it.getString("id"), state, it.optString("updatedAt"), title, it.optString("name","Laundry"))
        }.toMutableList()
        dishes(s)?.takeIf { it.optString("stateId") == "clean" }?.let {
            jobs.add(Job("dishwasher","clean",it.optString("updatedAt"),"Dishes ready","Unload"))
        }
        return jobs.minByOrNull { it.updated }
    }
    fun actions(state: String, dryerBusy: Boolean): List<Pair<String,String>> = when(state) {
        "wash-complete" -> listOf("Unload wet" to "unload-wet", "Hang dry" to "air-dry") + if(dryerBusy) emptyList() else listOf("To dryer" to "transfer-to-dryer")
        "wet" -> listOf("Hang dry" to "air-dry") + if(dryerBusy) emptyList() else listOf("Start dryer" to "start-dryer")
        "dryer-complete" -> listOf("Unload" to "unload-dryer")
        "ready-to-put-away" -> listOf("Put away" to "put-away")
        "clean" -> listOf("Unload" to "dishes")
        else -> emptyList()
    }
    fun snapshot(s: JSONObject, personId: String): JSONObject {
        val p = s.items("people").firstOrNull { it.optString("id") == personId } ?: error("Profile no longer exists")
        val j = job(s)
        return JSONObject().put("health", p.optJSONObject("daily")?.optBoolean("feelingOkay") == true)
            .put("energy",p.optInt("capacity",3)).put("job", j?.title ?: "All clear")
            .put("subtitle", j?.subtitle ?: "No ready jobs").put("token", j?.token ?: "")
            .put("jobState",j?.state ?: "").put("dryerBusy",loads(s).any { it.optString("stateId") in listOf("drying","dryer-complete") })
            .put("washerBusy",loads(s).any { it.optString("stateId") in listOf("washing","wash-complete") })
            .put("dishState",dishes(s)?.optString("stateId") ?: "").put("date",p.optJSONObject("daily")?.optString("date") ?: "")
    }
}
