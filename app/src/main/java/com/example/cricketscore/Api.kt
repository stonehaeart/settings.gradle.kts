package com.example.cricketscore

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Inning(val teamId: Int, val label: String, val score: Int, val wickets: Int, val overs: Double)

data class Match(
    val id: Int,
    val local: String,
    val visitor: String,
    val localId: Int,
    val visitorId: Int,
    val status: String,
    val note: String,
    val innings: List<Inning>
) {
    val title get() = "$local v $visitor"

    private val last get() = innings.lastOrNull()

    fun teamCode(teamId: Int) = if (teamId == localId) local else visitor

    val shortScore get() = last?.let { "${it.score}/${it.wickets}" } ?: "--"

    val summary: String
        get() {
            val l = last ?: return status
            val base = "${teamCode(l.teamId)} ${l.score}/${l.wickets} (${l.overs} ov)"
            return if (note.isNotBlank()) "$base • $note" else "$base • $status"
        }
}

object Api {
    private const val BASE = "https://cricket.sportmonks.com/api/v2.0/livescores"

    fun fetchLive(token: String): List<Match> {
        val url = URL("$BASE?api_token=$token&include=localteam,visitorteam,runs")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        try {
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code: ${body.take(200)}")
            val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
            return (0 until data.length()).map { parse(data.getJSONObject(it)) }
        } finally {
            c.disconnect()
        }
    }

    private fun unwrap(o: JSONObject?): JSONObject? = o?.optJSONObject("data") ?: o

    private fun list(o: JSONObject, key: String): JSONArray {
        o.optJSONArray(key)?.let { return it }
        return o.optJSONObject(key)?.optJSONArray("data") ?: JSONArray()
    }

    private fun parse(o: JSONObject): Match {
        val lt = unwrap(o.optJSONObject("localteam"))
        val vt = unwrap(o.optJSONObject("visitorteam"))
        val runs = list(o, "runs")
        val innings = (0 until runs.length()).map {
            val r = runs.getJSONObject(it)
            Inning(
                r.optInt("team_id"),
                r.optString("inning"),
                r.optInt("score"),
                r.optInt("wickets"),
                r.optDouble("overs", 0.0)
            )
        }.sortedBy { it.label }
        fun name(t: JSONObject?) = t?.optString("code")?.takeIf { it.isNotBlank() && it != "null" }
            ?: t?.optString("name") ?: "?"
        return Match(
            id = o.optInt("id"),
            local = name(lt),
            visitor = name(vt),
            localId = o.optInt("localteam_id"),
            visitorId = o.optInt("visitorteam_id"),
            status = o.optString("status"),
            note = o.optString("note").let { if (it == "null") "" else it },
            innings = innings
        )
    }
}
