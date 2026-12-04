package com.projectorhome.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * A radio station. [urls] are tried in order. [lookup] is the name to search the
 * Radio Browser directory for, so presets pick up new stream addresses by themselves.
 */
class Station(val name: String, val urls: List<String>, val favicon: String, val lookup: String) {

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("urls", JSONArray(urls))
        .put("favicon", favicon)
        .put("lookup", lookup)

    companion object {
        fun fromJson(o: JSONObject): Station {
            val arr = o.optJSONArray("urls") ?: JSONArray()
            val urls = ArrayList<String>()
            for (i in 0 until arr.length()) urls.add(arr.getString(i))
            return Station(o.optString("name"), urls, o.optString("favicon"), o.optString("lookup"))
        }
    }
}

class FoundStation(val station: Station, val detail: String)

/** Station presets plus search, using the free Radio Browser directory (no account). */
object Radio {

    private val SERVERS = listOf("de1", "de2", "fi1", "at1", "nl1")

    private fun bbc(id: String): String =
        "http://as-hls-ww-live.akamaized.net/pool_904/live/ww/" + id + "/" + id + ".isml/" + id +
            "-audio%3d96000.norewind.m3u8"

    /** UK talk stations. LBC and BBC World Service first. */
    val PRESETS: List<Station> = listOf(
        Station("LBC", listOf("https://media-ssl.musicradio.com/LBCUK"), "", "LBC"),
        Station(
            "BBC World Service",
            listOf(
                "http://stream.live.vc.bbcmedia.co.uk/bbc_world_service",
                "http://as-hls-ww-live.akamaized.net/pool_87948813/live/ww/bbc_world_service/bbc_world_service.isml/bbc_world_service-audio%3d96000.norewind.m3u8",
                bbc("bbc_world_service")
            ),
            "",
            "BBC World Service"
        ),
        Station("LBC News", listOf("https://media-ssl.musicradio.com/LBCNewsUK"), "", "LBC News"),
        Station("BBC Radio 4", listOf(bbc("bbc_radio_fourfm")), "", "BBC Radio 4"),
        Station("BBC Radio 5 Live", listOf(bbc("bbc_radio_five_live")), "", "BBC Radio 5 Live"),
        Station("Times Radio", listOf("https://timesradio.wireless.radio/stream"), "", "Times Radio"),
        Station("talkSPORT", listOf("http://radio.talksport.com/stream"), "", "talkSPORT"),
        Station("talkSPORT 2", listOf("http://radio.talksport.com/stream2"), "", "talkSPORT 2"),
        Station("GB News Radio", emptyList(), "", "GB News Radio"),
        Station("BBC Radio 4 Extra", listOf(bbc("bbc_radio_four_extra")), "", "BBC Radio 4 Extra")
    )

    private fun api(pathAndQuery: String): JSONArray {
        var lastError: Exception? = null
        for (server in SERVERS) {
            try {
                return JSONArray(Http.get("https://" + server + ".api.radio-browser.info" + pathAndQuery))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Radio directory unavailable")
    }

    private fun parse(arr: JSONArray): List<FoundStation> {
        val out = ArrayList<FoundStation>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val url = o.optString("url_resolved").ifEmpty { o.optString("url") }
            val name = o.optString("name").trim()
            if (url.isEmpty() || name.isEmpty()) continue
            val bitrate = o.optInt("bitrate")
            val detail = listOf(
                o.optString("countrycode"),
                o.optString("codec"),
                if (bitrate > 0) "$bitrate kbps" else ""
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            out.add(FoundStation(Station(name, listOf(url), o.optString("favicon"), ""), detail))
        }
        return out
    }

    fun search(query: String): List<FoundStation> {
        val q = URLEncoder.encode(query, "UTF-8")
        return parse(api("/json/stations/search?name=$q&limit=40&hidebroken=true&order=clickcount&reverse=true"))
    }

    /** Finds a UK station with exactly this name, for fresh stream addresses and a logo. */
    fun lookup(name: String): Station? {
        val q = URLEncoder.encode(name, "UTF-8")
        val found = parse(api("/json/stations/search?name=$q&countrycode=GB&limit=20&hidebroken=true&order=votes&reverse=true"))
        return found.firstOrNull { it.station.name.equals(name, ignoreCase = true) }?.station
    }
}
