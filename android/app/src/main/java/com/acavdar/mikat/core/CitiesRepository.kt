package com.acavdar.mikat.core

import kotlin.math.cos
import kotlin.math.sqrt

data class CityLocation(
    val name: String,
    val country: String,
    val lat: Double,
    val lng: Double,
    val timeZoneId: String = "Europe/Istanbul",
    val popular: Boolean = false,
    val isGps: Boolean = false
)

object CitiesRepository {
    val cities: List<CityLocation> = listOf(
        // Türkiye — 81 İl
        CityLocation("Adana", "Türkiye", 37.0000, 35.3213),
        CityLocation("Adıyaman", "Türkiye", 37.7648, 38.2786),
        CityLocation("Afyonkarahisar", "Türkiye", 38.7507, 30.5567),
        CityLocation("Ağrı", "Türkiye", 39.7191, 43.0503),
        CityLocation("Aksaray", "Türkiye", 38.3687, 34.0370),
        CityLocation("Amasya", "Türkiye", 40.6499, 35.8353),
        CityLocation("Ankara", "Türkiye", 39.9334, 32.8597, popular = true),
        CityLocation("Antalya", "Türkiye", 36.8969, 30.7133, popular = true),
        CityLocation("Ardahan", "Türkiye", 41.1105, 42.7022),
        CityLocation("Artvin", "Türkiye", 41.1828, 41.8183),
        CityLocation("Aydın", "Türkiye", 37.8560, 27.8416),
        CityLocation("Balıkesir", "Türkiye", 39.6484, 27.8826),
        CityLocation("Bartın", "Türkiye", 41.6344, 32.3375),
        CityLocation("Batman", "Türkiye", 37.8812, 41.1351),
        CityLocation("Bayburt", "Türkiye", 40.2552, 40.2249),
        CityLocation("Bilecik", "Türkiye", 40.0567, 30.0665),
        CityLocation("Bingöl", "Türkiye", 38.8854, 40.4983),
        CityLocation("Bitlis", "Türkiye", 38.4006, 42.1095),
        CityLocation("Bolu", "Türkiye", 40.7392, 31.6089),
        CityLocation("Burdur", "Türkiye", 37.7204, 30.2908),
        CityLocation("Bursa", "Türkiye", 40.1885, 29.0610, popular = true),
        CityLocation("Çanakkale", "Türkiye", 40.1553, 26.4142),
        CityLocation("Çankırı", "Türkiye", 40.6013, 33.6134),
        CityLocation("Çorum", "Türkiye", 40.5506, 34.9556),
        CityLocation("Denizli", "Türkiye", 37.7765, 29.0864),
        CityLocation("Diyarbakır", "Türkiye", 37.9144, 40.2306, popular = true),
        CityLocation("Düzce", "Türkiye", 40.8438, 31.1565),
        CityLocation("Edirne", "Türkiye", 41.6818, 26.5623),
        CityLocation("Elazığ", "Türkiye", 38.6810, 39.2264),
        CityLocation("Erzincan", "Türkiye", 39.7500, 39.5000),
        CityLocation("Erzurum", "Türkiye", 39.9000, 41.2700),
        CityLocation("Eskişehir", "Türkiye", 39.7767, 30.5206),
        CityLocation("Gaziantep", "Türkiye", 37.0662, 37.3833, popular = true),
        CityLocation("Giresun", "Türkiye", 40.9128, 38.3895),
        CityLocation("Gümüşhane", "Türkiye", 40.4386, 39.5086),
        CityLocation("Hakkâri", "Türkiye", 37.5833, 43.7333),
        CityLocation("Hatay", "Türkiye", 36.2023, 36.1613),
        CityLocation("Iğdır", "Türkiye", 39.9237, 44.0450),
        CityLocation("Isparta", "Türkiye", 37.7648, 30.5566),
        CityLocation("İstanbul", "Türkiye", 41.0082, 28.9784, popular = true),
        CityLocation("İzmir", "Türkiye", 38.4237, 27.1428, popular = true),
        CityLocation("Kahramanmaraş", "Türkiye", 37.5858, 36.9371),
        CityLocation("Karabük", "Türkiye", 41.2061, 32.6204),
        CityLocation("Karaman", "Türkiye", 37.1759, 33.2287),
        CityLocation("Kars", "Türkiye", 40.6167, 43.1000),
        CityLocation("Kastamonu", "Türkiye", 41.3887, 33.7827),
        CityLocation("Kayseri", "Türkiye", 38.7312, 35.4787),
        CityLocation("Kırıkkale", "Türkiye", 39.8468, 33.5153),
        CityLocation("Kırklareli", "Türkiye", 41.7333, 27.2167),
        CityLocation("Kırşehir", "Türkiye", 39.1425, 34.1709),
        CityLocation("Kilis", "Türkiye", 36.7184, 37.1212),
        CityLocation("Kocaeli", "Türkiye", 40.8533, 29.8815),
        CityLocation("Konya", "Türkiye", 37.8746, 32.4932, popular = true),
        CityLocation("Kütahya", "Türkiye", 39.4167, 29.9833),
        CityLocation("Malatya", "Türkiye", 38.3552, 38.3095),
        CityLocation("Manisa", "Türkiye", 38.6191, 27.4289),
        CityLocation("Mardin", "Türkiye", 37.3212, 40.7245),
        CityLocation("Mersin", "Türkiye", 36.8121, 34.6415),
        CityLocation("Muğla", "Türkiye", 37.2153, 28.3636),
        CityLocation("Muş", "Türkiye", 38.7432, 41.5064),
        CityLocation("Nevşehir", "Türkiye", 38.6244, 34.7239),
        CityLocation("Niğde", "Türkiye", 37.9667, 34.6833),
        CityLocation("Ordu", "Türkiye", 40.9839, 37.8764),
        CityLocation("Osmaniye", "Türkiye", 37.0742, 36.2478),
        CityLocation("Rize", "Türkiye", 41.0201, 40.5234),
        CityLocation("Sakarya", "Türkiye", 40.7569, 30.3781),
        CityLocation("Samsun", "Türkiye", 41.2867, 36.3300),
        CityLocation("Siirt", "Türkiye", 37.9333, 41.9500),
        CityLocation("Sinop", "Türkiye", 42.0231, 35.1531),
        CityLocation("Sivas", "Türkiye", 39.7477, 37.0179),
        CityLocation("Şanlıurfa", "Türkiye", 37.1674, 38.7955),
        CityLocation("Şırnak", "Türkiye", 37.5164, 42.4611),
        CityLocation("Tekirdağ", "Türkiye", 40.9833, 27.5167),
        CityLocation("Tokat", "Türkiye", 40.3167, 36.5500),
        CityLocation("Trabzon", "Türkiye", 41.0015, 39.7178, popular = true),
        CityLocation("Tunceli", "Türkiye", 39.1079, 39.5401),
        CityLocation("Uşak", "Türkiye", 38.6823, 29.4082),
        CityLocation("Van", "Türkiye", 38.5012, 43.3730),
        CityLocation("Yalova", "Türkiye", 40.6500, 29.2667),
        CityLocation("Yozgat", "Türkiye", 39.8181, 34.8147),
        CityLocation("Zonguldak", "Türkiye", 41.4564, 31.7987),

        // Önemli İlçeler & Dünya Şehirleri
        CityLocation("Alanya", "Antalya, Türkiye", 36.5444, 31.9954),
        CityLocation("Bodrum", "Muğla, Türkiye", 37.0344, 27.4305),
        CityLocation("Fethiye", "Muğla, Türkiye", 36.6220, 29.1164),
        CityLocation("Gebze", "Kocaeli, Türkiye", 40.8028, 29.4307),
        CityLocation("Üsküdar", "İstanbul, Türkiye", 41.0234, 29.0152),
        CityLocation("Kadıköy", "İstanbul, Türkiye", 40.9903, 29.0293),
        CityLocation("Mekke", "Suudi Arabistan", 21.4225, 39.8262, "Asia/Riyadh", popular = true),
        CityLocation("Medine", "Suudi Arabistan", 24.4672, 39.6111, "Asia/Riyadh"),
        CityLocation("Kudüs", "Filistin", 31.7683, 35.2137, "Asia/Jerusalem"),
        CityLocation("Lefkoşa", "KKTC", 35.1856, 33.3823, "Asia/Nicosia"),
        CityLocation("Bakü", "Azerbaycan", 40.4093, 49.8671, "Asia/Baku"),
        CityLocation("Saraybosna", "Bosna Hersek", 43.8563, 18.4131, "Europe/Sarajevo"),
        CityLocation("Berlin", "Almanya", 52.5200, 13.4050, "Europe/Berlin"),
        CityLocation("Münih", "Almanya", 48.1351, 11.5820, "Europe/Berlin"),
        CityLocation("Köln", "Almanya", 50.9375, 6.9603, "Europe/Berlin"),
        CityLocation("Viyana", "Avusturya", 48.2082, 16.3738, "Europe/Vienna"),
        CityLocation("Amsterdam", "Hollanda", 52.3676, 4.9041, "Europe/Amsterdam"),
        CityLocation("Paris", "Fransa", 48.8566, 2.3522, "Europe/Paris"),
        CityLocation("Londra", "Birleşik Krallık", 51.5074, -0.1278, "Europe/London"),
        CityLocation("New York", "ABD", 40.7128, -74.0060, "America/New_York"),
        CityLocation("Toronto", "Kanada", 43.6532, -79.3832, "America/Toronto"),
        CityLocation("Dubai", "BAE", 25.2048, 55.2708, "Asia/Dubai"),
        CityLocation("Tokyo", "Japonya", 35.6762, 139.6503, "Asia/Tokyo")
    )

    val defaultCity: CityLocation = cities.first { it.name == "İstanbul" }

    fun normalizeTr(input: String): String = input
        .replace('İ', 'i')
        .replace('I', 'i')
        .replace('ı', 'i')
        .lowercase()
        .replace('â', 'a')
        .replace('ç', 'c')
        .replace('ğ', 'g')
        .replace('ö', 'o')
        .replace('ş', 's')
        .replace('ü', 'u')
        .trim()

    fun search(query: String, limit: Int = 25): List<CityLocation> {
        val q = normalizeTr(query)
        if (q.isEmpty()) return cities.filter { it.popular }
        return cities.mapNotNull { c ->
            val nName = normalizeTr(c.name)
            val nCountry = normalizeTr(c.country)
            val score = when {
                nName == q -> 100
                nName.startsWith(q) -> 80
                nName.contains(q) -> 50
                nCountry.contains(q) -> 25
                else -> 0
            }
            if (score > 0) c to score else null
        }
            .sortedWith(compareByDescending<Pair<CityLocation, Int>> { it.second }.thenBy { it.first.name })
            .take(limit)
            .map { it.first }
    }

    fun findNearest(lat: Double, lng: Double): CityLocation {
        var best: CityLocation? = null
        var minDistSq = Double.MAX_VALUE
        val cosLat = cos(Math.toRadians(lat))
        for (c in cities) {
            val dLat = c.lat - lat
            val dLng = (c.lng - lng) * cosLat
            val dSq = dLat * dLat + dLng * dLng
            if (dSq < minDistSq) {
                minDistSq = dSq
                best = c
            }
        }
        val distKm = sqrt(minDistSq) * 111.32
        return if (best != null && distKm < 65.0) {
            best.copy(lat = lat, lng = lng, isGps = true)
        } else {
            CityLocation(
                name = "%.3f°, %.3f°".format(lat, lng),
                country = "GPS Konumu",
                lat = lat,
                lng = lng,
                timeZoneId = java.util.TimeZone.getDefault().id,
                isGps = true
            )
        }
    }

    /**
     * Open-Meteo Geocoding API ile dünyadaki herhangi bir şehir, ilçe veya kasabayı
     * kesin enlem/boylam ve yerel IANA saat dilimiyle birlikte çevrimiçi arar.
     */
    fun searchWorldwideOnline(query: String, langCode: String = "tr"): List<CityLocation> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        return runCatching {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            val url = java.net.URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=12&language=$langCode&format=json")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "IkraAndroid/3.0.0")
            }
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val results = org.json.JSONObject(body).optJSONArray("results") ?: return emptyList()
            val out = ArrayList<CityLocation>(results.length())
            for (i in 0 until results.length()) {
                val o = results.getJSONObject(i)
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                val admin1 = o.optString("admin1", "").trim()
                val country = o.optString("country", "").trim()
                val countryLabel = listOf(admin1, country).filter { it.isNotEmpty() && !it.equals(name, ignoreCase = true) }.joinToString(", ")
                val lat = o.optDouble("latitude", Double.NaN)
                val lng = o.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue
                val tz = o.optString("timezone", "UTC").ifBlank { "UTC" }
                out.add(
                    CityLocation(
                        name = name,
                        country = countryLabel.ifBlank { country.ifBlank { "World" } },
                        lat = lat,
                        lng = lng,
                        timeZoneId = tz,
                        isGps = false
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
