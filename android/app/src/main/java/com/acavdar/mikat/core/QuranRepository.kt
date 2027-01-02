package com.acavdar.mikat.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

data class QuranAyah(
    val globalNumber: Int,
    val numberInSurah: Int,
    val surahNumber: Int,
    val surahNameTr: String,
    val juz: Int,
    val page: Int,
    val arabic: String,
    val diyanet: String,
    val yazir: String,
    val vakfi: String,
    val transliteration: String,
    val wordSyncMap: List<Int>? = null
)

data class QuranSurah(
    val number: Int,
    val nameTr: String,
    val nameAr: String,
    val revelationType: String,
    val ayahCount: Int,
    val startJuz: Int,
    val ayahs: List<QuranAyah>
)

data class JuzInfo(
    val juzNumber: Int,
    val startSurah: Int,
    val startAyah: Int,
    val startSurahNameTr: String,
    val startPage: Int
)

enum class MealSource(val titleTr: String, val shortTr: String) {
    DIYANET("Diyanet İşleri Başkanlığı", "Diyanet"),
    YAZIR("Elmalılı Hamdi Yazır", "Elmalılı"),
    VAKFI("Türkiye Diyanet Vakfı", "Diyanet Vakfı"),
    ALL("Üç Meal Birlikte", "3 Meal")
}

enum class QuranReadMode(val titleTr: String, val titleEn: String) {
    MUSHAF("Mealsiz (Mushaf)", "Mushaf Only"),
    MEALLI("Mealli Kur'an", "With Translation")
}

enum class MealLayoutMode(val titleTr: String, val titleEn: String, val shortTr: String) {
    AYAH_BY_AYAH("Ayet Bazında", "Ayah by Ayah", "Ayet Bazında"),
    PAGE_SPLIT("Mushaf + Meal", "Page Split", "Mushaf + Meal"),
    MEAL_ONLY("Akıcı Meal", "Flowing Meal", "Akıcı Meal")
}

enum class QuranThemeMode(val titleTr: String) {
    PAPER("Beyaz"),
    SEPIA("Mushaf"),
    NIGHT("Gece")
}

enum class QuranFontStyle(val titleTr: String, val shortTr: String) {
    HAMDULLAH("Kur'an-ı Kerim Hamdullah (Diyanet)", "Hamdullah"),
    DIYANET_ABAY("Kur'an-ı Kerim Abay (Diyanet)", "Abay"),
    DIYANET_LATIF("Kur'an-ı Kerim Latif (Diyanet)", "Latif"),
    SCHEHERAZADE("Şehrazat Klasik Nesih", "Şehrazat")
}

enum class QuranReciter(
    val id: String,
    val bitrate: Int,
    val titleTr: String,
    val shortTr: String,
    val qdcReciterId: Int? = null
) {
    ALAFASY("ar.alafasy", 128, "Mişari Râşid el-Afâsî", "Mişari", qdcReciterId = 7),
    SUDAIS("ar.abdurrahmaansudais", 192, "Abdurrahman es-Südeys (Kâbe)", "Südeys", qdcReciterId = 3),
    DOSARI("ar.yasseraldossari", 128, "Yâsir ed-Devserî (Kâbe)", "Devserî", qdcReciterId = 97),
    SHURAYM("ar.saoodshuraym", 64, "Suud eş-Şüreyim (Kâbe)", "Şüreyim", qdcReciterId = 10),
    HUSARY("ar.husary", 128, "Mahmud Halil el-Husarî", "Husarî", qdcReciterId = 6),
    MINSHAWI("ar.minshawi", 128, "Muhammed Sıddîk el-Minşâvî", "Minşâvî", qdcReciterId = 9),
    ABDULBASIT("ar.abdulbasitmurattal", 192, "Abdülbâsıt Abdüssamed", "Abdülbâsıt", qdcReciterId = 2),
    SHAATREE("ar.shaatree", 128, "Ebû Bekir eş-Şâtırî", "Şâtırî", qdcReciterId = 4),
    MUAIQLY("ar.mahermuaiqly", 128, "Mahir el-Muaykli (Kâbe)", "Muaykli", qdcReciterId = null);

    val hasWordTimings: Boolean get() = qdcReciterId != null || this == MUAIQLY
}

data class WordTimingSegment(
    val wordIndex1Based: Int,
    val startMs: Long,
    val endMs: Long
)

data class VerseTiming(
    val surahNumber: Int,
    val ayahNumber: Int,
    val timestampFromMs: Long,
    val timestampToMs: Long,
    val segments: List<WordTimingSegment>
)

data class ChapterAudioTiming(
    val reciterId: Int,
    val surahNumber: Int,
    val audioUrl: String,
    val verses: List<VerseTiming>
)

data class CevsenBab(
    val babNumber: Int,
    val arabicLines: List<String>,
    val translitLines: List<String>,
    val turkishLines: List<String>,
    val duaArabic: String,
    val duaTranslit: String,
    val duaTurkish: String
)

enum class SecdeType {
    DIYANET_HANEFI,
    SHAFII_EXTRA
}

data class SecdeAyahInfo(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameTr: String,
    val type: SecdeType,
    val noteTr: String
)

data class RichHadith(
    val text: String,
    val source: String
)

/**
 * Çevrimdışı sıkıştırılmış (.json.gz) Kur'an-ı Kerim (6.236 ayet, 114 sure, 30 cüz),
 * Cevşen-i Kebir (100 Bâb + Hatim Duası) ve 500 Riyâzü's-Sâlihîn sahih hadis deposu.
 */
object QuranRepository {

    /**
     * Diyanet İşleri Başkanlığı Resmî Mushafı'nda yer alan 14 tilâvet secdesi ayeti
     * (+ Şâfiî mezhebine göre ayrıca secde edilen Hac 22:77 notu).
     */
    val SECDE_AYAH_LIST: List<SecdeAyahInfo> = listOf(
        SecdeAyahInfo(7, 206, "A'râf", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (1/14)"),
        SecdeAyahInfo(13, 15, "Ra'd", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (2/14)"),
        SecdeAyahInfo(16, 49, "Nahl", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (3/14) • 50. ayetle birlikte okunur"),
        SecdeAyahInfo(17, 107, "İsrâ", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (4/14) • 109. ayete kadar okunur"),
        SecdeAyahInfo(19, 58, "Meryem", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (5/14)"),
        SecdeAyahInfo(22, 18, "Hac", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (6/14)"),
        SecdeAyahInfo(22, 77, "Hac", SecdeType.SHAFII_EXTRA, "Şâfiî mezhebine göre 2. secde ayetidir (Hanefî mezhebinde tilâvet secdesi gerekmez)"),
        SecdeAyahInfo(25, 60, "Furkân", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (7/14)"),
        SecdeAyahInfo(27, 25, "Neml", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (8/14) • 26. ayetle birlikte okunur"),
        SecdeAyahInfo(32, 15, "Secde", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (9/14)"),
        SecdeAyahInfo(38, 24, "Sâd", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (10/14)"),
        SecdeAyahInfo(41, 37, "Fussilet", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (11/14) • 38. ayetle birlikte okunur"),
        SecdeAyahInfo(53, 62, "Necm", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (12/14)"),
        SecdeAyahInfo(84, 21, "İnşikâk", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (13/14)"),
        SecdeAyahInfo(96, 19, "Alak", SecdeType.DIYANET_HANEFI, "Diyanet Mushafı Secde Ayeti (14/14)")
    )

    private val secdeByKey: Map<Pair<Int, Int>, SecdeAyahInfo> =
        SECDE_AYAH_LIST.associateBy { it.surahNumber to it.ayahNumber }

    fun secdeInfoFor(surahNumber: Int, ayahNumber: Int): SecdeAyahInfo? =
        secdeByKey[surahNumber to ayahNumber]

    fun isSecdeAyah(surahNumber: Int, ayahNumber: Int): Boolean =
        secdeByKey.containsKey(surahNumber to ayahNumber)

    fun secdeAyahsOnPage(ayahs: List<QuranAyah>): List<Pair<QuranAyah, SecdeAyahInfo>> =
        ayahs.mapNotNull { a -> secdeInfoFor(a.surahNumber, a.numberInSurah)?.let { a to it } }

    const val TILAVET_SECDESI_GUIDE_TR =
        "• Hüküm: Secde ayetini okuyan veya dinleyen müslümana Hanefî mezhebine göre vacip, diğer mezheplere göre sünnettir.\n" +
            "• Nasıl Yapılır? Abdestli olarak kıbleye dönülür, \"Niyet ettim Allah rızası için tilâvet secdesi yapmaya\" diye niyet edilir.\n" +
            "• Eller kaldırılmadan \"Allâhü Ekber\" diyerek doğrudan secdeye varılır ve secdede 3 defa \"Sübhâne Rabbiye'l-a'lâ\" denir.\n" +
            "• Yine \"Allâhü Ekber\" diyerek ayağa kalkılır ve kalkarken \"Gufrâneke Rabbenâ ve ileyke'l-masîr\" (Rabbimiz, bağışlamanı dileriz; dönüş yalnız Sanadır) okunur.\n" +
            "• Namaz dışında yapılan tilâvet secdesinde oturup teşehhüt okunmaz ve selam verilmez."

    const val SUBHANEKE_REFRAIN_AR = "سُبْحَانَكَ يَا لَٓا اِلٰهَ اِلَّٓا اَنْتَ الْاَمَانَ الْاَمَانَ خَلِّصْنَا مِنَ النَّارِ"
    const val SUBHANEKE_REFRAIN_TR = "Sübhâneke yâ lâ ilâhe illâ ente'l-emâne'l-emâne hallisnâ mine'n-nâr."
    const val SUBHANEKE_REFRAIN_MEAL = "Bütün kusurlardan münezzehsin, Senden başka ilâh yok! Emân ver bize, bizi Cehennem ateşinden kurtar."

    /** Günlük pratik okuma için Küçük Cevşen seçme bâbları (12 faziletli bâb + Hatim Duası) */
    val smallCevsenBabNumbers: List<Int> = listOf(1, 2, 10, 15, 25, 36, 47, 55, 70, 88, 99, 100, 101)

    @Volatile private var surahsCache: List<QuranSurah>? = null
    @Volatile private var juzCache: List<JuzInfo>? = null
    @Volatile private var dailyPoolCache: List<QuranAyah>? = null
    @Volatile private var cevsenCache: List<CevsenBab>? = null
    @Volatile private var hadithsCache: List<RichHadith>? = null

    private fun readJsonAsset(context: Context, jsonPath: String): String {
        val stream = runCatching { context.assets.open(jsonPath) }.getOrNull()
            ?: context.assets.open("$jsonPath.gz")
        java.io.BufferedInputStream(stream).use { bis ->
            bis.mark(2)
            val b0 = bis.read()
            val b1 = bis.read()
            bis.reset()
            val input = if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(bis) else bis
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { br ->
                return br.readText()
            }
        }
    }

    @Synchronized
    fun loadQuran(context: Context): Pair<List<QuranSurah>, List<JuzInfo>> {
        val existingS = surahsCache
        val existingJ = juzCache
        if (existingS != null && existingJ != null) return existingS to existingJ

        val root = JSONObject(readJsonAsset(context, "data/quran_full.json"))
        val sArr = root.getJSONArray("surahs")
        val jArr = root.getJSONArray("juz")

        val surahs = ArrayList<QuranSurah>(sArr.length())
        val pool = ArrayList<QuranAyah>(3500)

        for (i in 0 until sArr.length()) {
            val so = sArr.getJSONObject(i)
            val sNum = so.getInt("n")
            val sTr = so.getString("tr")
            val sAr = so.getString("ar")
            val rev = so.getString("rev")
            val sJuz = so.getInt("juz")
            val aArr = so.getJSONArray("a")
            val ayahs = ArrayList<QuranAyah>(aArr.length())
            for (j in 0 until aArr.length()) {
                val item = aArr.getJSONArray(j)
                val syncArr = if (item.length() > 9) item.optJSONArray(9) else null
                val syncMap = if (syncArr != null && syncArr.length() > 0) {
                    List(syncArr.length()) { k -> syncArr.getInt(k) }
                } else null
                val ayah = QuranAyah(
                    globalNumber = item.getInt(0),
                    numberInSurah = item.getInt(1),
                    surahNumber = sNum,
                    surahNameTr = sTr,
                    juz = item.getInt(2),
                    page = item.getInt(3),
                    arabic = item.getString(4),
                    diyanet = item.getString(5),
                    yazir = item.getString(6),
                    vakfi = item.getString(7),
                    transliteration = item.getString(8),
                    wordSyncMap = syncMap
                )
                ayahs.add(ayah)
                if (ayah.diyanet.length in 35..240) {
                    pool.add(ayah)
                }
            }
            surahs.add(
                QuranSurah(
                    number = sNum,
                    nameTr = sTr,
                    nameAr = sAr,
                    revelationType = rev,
                    ayahCount = ayahs.size,
                    startJuz = sJuz,
                    ayahs = ayahs
                )
            )
        }

        val juzList = ArrayList<JuzInfo>(jArr.length())
        for (i in 0 until jArr.length()) {
            val jo = jArr.getJSONObject(i)
            juzList.add(
                JuzInfo(
                    juzNumber = jo.getInt("j"),
                    startSurah = jo.getInt("s"),
                    startAyah = jo.getInt("a"),
                    startSurahNameTr = jo.getString("tr"),
                    startPage = jo.getInt("p")
                )
            )
        }

        surahsCache = surahs
        juzCache = juzList
        dailyPoolCache = pool
        return surahs to juzList
    }

    fun ayahsForJuz(context: Context, juzNumber: Int): List<QuranAyah> {
        val (surahs, _) = loadQuran(context)
        val out = ArrayList<QuranAyah>(250)
        for (s in surahs) {
            for (a in s.ayahs) {
                if (a.juz == juzNumber) out.add(a)
            }
        }
        return out
    }

    private fun nextShuffledIndex(context: Context, keyPrefix: String, poolSize: Int): Int {
        if (poolSize <= 1) return 0
        val sp = context.applicationContext.getSharedPreferences("ikra_daily_deck", Context.MODE_PRIVATE)
        var seed = sp.getLong("${keyPrefix}_seed", 0L)
        var cursor = sp.getInt("${keyPrefix}_cursor", -1)
        if (seed == 0L || cursor < 0 || cursor >= poolSize) {
            seed = System.nanoTime() xor (System.currentTimeMillis() shl 13) xor keyPrefix.hashCode().toLong()
            if (seed == 0L) seed = 1337L
            cursor = 0
        }
        // Deterministik tam-döngü permütasyonu (Fisher-Yates yerine O(1) bellekli aralarında asal adım + LCG karıştırma)
        val stride = findCoprimeStride(poolSize, seed)
        val start = (((seed ushr 16) % poolSize.toLong()).toInt() + poolSize) % poolSize
        val idx = ((start.toLong() + cursor.toLong() * stride.toLong()) % poolSize.toLong()).toInt()
        sp.edit()
            .putLong("${keyPrefix}_seed", seed)
            .putInt("${keyPrefix}_cursor", cursor + 1)
            .apply()
        return idx
    }

    private fun findCoprimeStride(n: Int, seed: Long): Int {
        if (n <= 2) return 1
        var candidate = (((seed xor (seed ushr 17)) % (n - 2).toLong()).toInt().let { kotlin.math.abs(it) }) + 2
        if (candidate % 2 == 0) candidate++
        while (gcd(candidate, n) != 1) {
            candidate += 2
            if (candidate >= n) candidate = 1
            if (candidate == 1) break
        }
        return candidate
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }

    fun dailyVerseFor(context: Context, date: LocalDate, offset: Int = 0): QuranAyah? {
        runCatching { loadQuran(context) }
        val pool = dailyPoolCache ?: return null
        if (pool.isEmpty()) return null
        val idx = nextShuffledIndex(context, "verse", pool.size)
        return pool[idx]
    }

    fun mealTextFor(ayah: QuranAyah, source: MealSource): Pair<String, String> = when (source) {
        MealSource.DIYANET -> ayah.diyanet to "Diyanet İşleri"
        MealSource.YAZIR -> ayah.yazir to "Elmalılı Hamdi Yazır"
        MealSource.VAKFI -> ayah.vakfi to "Türkiye Diyanet Vakfı"
        MealSource.ALL -> ayah.diyanet to "Diyanet İşleri"
    }

    fun audioUrlForAyah(reciter: QuranReciter, globalAyahNumber: Int): String =
        "https://cdn.islamic.network/quran/audio/${reciter.bitrate}/${reciter.id}/$globalAyahNumber.mp3"

    fun audioUrlForAyah(reciter: QuranReciter, ayah: QuranAyah): String = when (reciter) {
        QuranReciter.DOSARI -> String.format(
            java.util.Locale.US,
            "https://everyayah.com/data/Yasser_Ad-Dussary_128kbps/%03d%03d.mp3",
            ayah.surahNumber,
            ayah.numberInSurah
        )
        QuranReciter.MUAIQLY -> String.format(
            java.util.Locale.US,
            "https://everyayah.com/data/MaherAlMuaiqly128kbps/%03d%03d.mp3",
            ayah.surahNumber,
            ayah.numberInSurah
        )
        else -> audioUrlForAyah(reciter, ayah.globalNumber)
    }

    private val chapterTimingCache = ConcurrentHashMap<Pair<Int, Int>, ChapterAudioTiming>()
    @Volatile private var muaiqlyRootCache: JSONArray? = null

    private const val MUAIQLY_LOCAL_RECITER_ID = -102

    /**
     * Seçili hafız + sure için GERÇEK milisaniye bazlı kelime-kelime ses zamanlama (segments)
     * verisini getirir:
     * - Mahir el-Muaykli: Yerel sıkıştırılmış assets/data/timings_muaiqly.json.gz (114 sure, 6.236 ayet,
     *   EveryAyah MaherAlMuaiqly128kbps MP3'leriyle milisaniye hizalı + nefes tekrarlı, çevrimdışı).
     * - Diğer 8 hafız: Quran.com QDC API üzerinden sure bazında önbellekli stüdyo segmentleri.
     */
    fun fetchChapterAudioTiming(
        reciter: QuranReciter,
        surahNumber: Int,
        context: Context? = null
    ): ChapterAudioTiming? {
        if (surahNumber !in 1..114) return null
        if (reciter == QuranReciter.MUAIQLY) {
            val ctx = context ?: return null
            return loadMuaiqlyChapterTiming(ctx, surahNumber)
        }
        val qdcId = reciter.qdcReciterId ?: return null
        val cacheKey = qdcId to surahNumber
        chapterTimingCache[cacheKey]?.let { return it }

        return runCatching {
            val url = URL("https://api.qurancdn.com/api/qdc/audio/reciters/$qdcId/audio_files?chapter=$surahNumber&segments=true")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 9000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                parseChapterAudioTiming(qdcId, surahNumber, body)?.also { parsed ->
                    chapterTimingCache[cacheKey] = parsed
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    @Synchronized
    private fun loadMuaiqlyChapterTiming(context: Context, surahNumber: Int): ChapterAudioTiming? {
        val cacheKey = MUAIQLY_LOCAL_RECITER_ID to surahNumber
        chapterTimingCache[cacheKey]?.let { return it }
        return runCatching {
            val root = muaiqlyRootCache ?: JSONArray(readJsonAsset(context, "data/timings_muaiqly.json")).also {
                muaiqlyRootCache = it
            }
            val surahArr = root.optJSONArray(surahNumber - 1) ?: return@runCatching null
            parseMuaiqlySurahArray(surahNumber, surahArr)?.also { parsed ->
                chapterTimingCache[cacheKey] = parsed
            }
        }.getOrNull()
    }

    internal fun parseMuaiqlySurahArray(surahNumber: Int, surahArr: JSONArray): ChapterAudioTiming? {
        val verses = ArrayList<VerseTiming>(surahArr.length())
        for (aIdx in 0 until surahArr.length()) {
            val ayArr = surahArr.optJSONArray(aIdx) ?: continue
            val count = ayArr.length()
            if (count == 0) continue
            val starts = ArrayList<Pair<Int, Long>>(count)
            val firstElem = ayArr.opt(0)
            if (firstElem is JSONArray) {
                for (k in 0 until count) {
                    val pair = ayArr.optJSONArray(k) ?: continue
                    if (pair.length() < 2) continue
                    val wIdx = pair.optInt(0, -1)
                    val sMs = pair.optLong(1, -1L)
                    if (wIdx >= 1 && sMs >= 0L) starts.add(wIdx to sMs)
                }
            } else {
                for (k in 0 until count) {
                    val sMs = ayArr.optLong(k, -1L)
                    if (sMs >= 0L) starts.add((k + 1) to sMs)
                }
            }
            if (starts.isEmpty()) continue
            verses.add(buildMuaiqlyVerseTiming(surahNumber, aIdx + 1, starts))
        }
        if (verses.isEmpty()) return null
        return ChapterAudioTiming(
            reciterId = MUAIQLY_LOCAL_RECITER_ID,
            surahNumber = surahNumber,
            audioUrl = "everyayah://MaherAlMuaiqly128kbps",
            verses = verses
        )
    }

    internal fun buildMuaiqlyVerseTiming(
        surahNumber: Int,
        ayahNumber: Int,
        starts: List<Pair<Int, Long>>
    ): VerseTiming {
        val segments = ArrayList<WordTimingSegment>(starts.size)
        for (k in starts.indices) {
            val (wIdx, sMs) = starts[k]
            val nextStart = starts.getOrNull(k + 1)?.second
            val eMs = if (nextStart != null && nextStart > sMs) nextStart else (sMs + 15_000L)
            segments.add(WordTimingSegment(wIdx, sMs, eMs))
        }
        val toMs = segments.lastOrNull()?.endMs ?: 0L
        return VerseTiming(
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            timestampFromMs = 0L,
            timestampToMs = toMs,
            segments = segments
        )
    }

    internal fun parseChapterAudioTiming(reciterId: Int, surahNumber: Int, jsonBody: String): ChapterAudioTiming? {
        val root = JSONObject(jsonBody)
        val files = root.optJSONArray("audio_files") ?: return null
        if (files.length() == 0) return null
        val fileObj = files.getJSONObject(0)
        val audioUrl = fileObj.optString("audio_url", "").trim()
        if (audioUrl.isBlank()) return null
        val vtArr = fileObj.optJSONArray("verse_timings") ?: return null
        val verses = ArrayList<VerseTiming>(vtArr.length())
        for (i in 0 until vtArr.length()) {
            val vObj = vtArr.getJSONObject(i)
            val keyParts = vObj.optString("verse_key", "").split(":")
            val sNum = keyParts.getOrNull(0)?.toIntOrNull() ?: surahNumber
            val aNum = keyParts.getOrNull(1)?.toIntOrNull() ?: (i + 1)
            val fromMs = vObj.optDouble("timestamp_from", 0.0).toLong().coerceAtLeast(0L)
            val toMs = vObj.optDouble("timestamp_to", fromMs.toDouble()).toLong().coerceAtLeast(fromMs)
            val segArr = vObj.optJSONArray("segments")
            val segments = ArrayList<WordTimingSegment>(segArr?.length() ?: 0)
            if (segArr != null) {
                for (j in 0 until segArr.length()) {
                    val sItem = segArr.optJSONArray(j) ?: continue
                    if (sItem.length() < 3) continue
                    val wordIdx = sItem.optInt(0, -1)
                    val sMs = sItem.optDouble(1, -1.0).toLong()
                    val eMs = sItem.optDouble(2, -1.0).toLong()
                    if (wordIdx >= 1 && sMs >= 0L && eMs >= sMs) {
                        segments.add(WordTimingSegment(wordIdx, sMs, eMs))
                    }
                }
            }
            verses.add(
                VerseTiming(
                    surahNumber = sNum,
                    ayahNumber = aNum,
                    timestampFromMs = fromMs,
                    timestampToMs = toMs,
                    segments = segments
                )
            )
        }
        if (verses.isEmpty()) return null
        return ChapterAudioTiming(
            reciterId = reciterId,
            surahNumber = surahNumber,
            audioUrl = audioUrl,
            verses = verses
        )
    }

    /**
     * Tek ayetlik (0ms'den başlayan) MP3 ses dosyasının o anki milisaniye konumuna (relativePosMs)
     * karşılık gelen GERÇEK 1-tabanlı kelime numarasını döndürür.
     * Seek kayması sıfır olduğu için ayet her zaman tam başından (0.000s) başlar.
     */
    fun findActiveWordInVerse(verse: VerseTiming, relativePosMs: Long): Int? {
        if (relativePosMs < 0L || verse.segments.isEmpty()) return null
        val originMs = minOf(verse.timestampFromMs, verse.segments.first().startMs)
        val absPosMs = originMs + relativePosMs
        for (seg in verse.segments) {
            if (absPosMs >= seg.startMs && absPosMs <= seg.endMs) {
                return seg.wordIndex1Based
            }
        }
        var lastPassed: WordTimingSegment? = null
        for (seg in verse.segments) {
            if (seg.startMs <= absPosMs) lastPassed = seg else break
        }
        return lastPassed?.wordIndex1Based
            ?: verse.segments.firstOrNull()?.takeIf { absPosMs >= it.startMs - 120L }?.wordIndex1Based
    }

    /**
     * Çalan sure sesinin o anki milisaniye konumuna (positionMs) karşılık gelen
     * GERÇEK (ayetNumarası, 1-tabanlı kelimeNumarası?) çiftini döndürür.
     */
    fun findActiveVerseAndWord(timing: ChapterAudioTiming, positionMs: Long): Pair<Int, Int?>? {
        if (positionMs < 0L || timing.verses.isEmpty()) return null
        val first = timing.verses.first()
        if (positionMs < first.timestampFromMs) return null

        var activeVerse: VerseTiming? = null
        for (v in timing.verses) {
            if (positionMs >= v.timestampFromMs && positionMs < v.timestampToMs) {
                activeVerse = v
                break
            }
        }
        if (activeVerse == null) {
            val last = timing.verses.last()
            if (positionMs >= last.timestampToMs) {
                activeVerse = last
            } else {
                for (v in timing.verses) {
                    if (v.timestampFromMs <= positionMs) activeVerse = v else break
                }
            }
        }
        val verse = activeVerse ?: return null
        if (verse.segments.isEmpty()) return verse.ayahNumber to null

        for (seg in verse.segments) {
            if (positionMs >= seg.startMs && positionMs <= seg.endMs) {
                return verse.ayahNumber to seg.wordIndex1Based
            }
        }
        var lastPassed: WordTimingSegment? = null
        for (seg in verse.segments) {
            if (seg.startMs <= positionMs) lastPassed = seg else break
        }
        val wordIdx = lastPassed?.wordIndex1Based
            ?: verse.segments.firstOrNull()?.takeIf { positionMs >= it.startMs - 120L }?.wordIndex1Based
        return verse.ayahNumber to wordIdx
    }

    const val BISMILLAH_DISPLAY = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّح۪يمِ"

    private val ARABIC_TASHKEEL_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D4\u06D6-\u06ED\u200C]")
    private val STANDALONE_WAQF_REGEX = Regex("^[\u06D4\u06D6-\u06ED\u0610-\u061A\u0640\u06DE\u06E9\\s]+$")
    private val LAFZATULLAH_FORMS = setOf(
        "الله", "لله", "بالله", "تالله", "فالله", "والله",
        "فلله", "ولله", "وتالله", "اللهم", "أبالله", "ابالله",
        "ءالله", "وبالله", "فبالله", "أفبالله", "افبالله", "آلله", "االله"
    )

    private const val PH_IMALE = "\uE001"
    private const val PH_ISHMAM = "\uE002"
    private const val PH_TESHIL = "\uE003"
    private const val PH_LOWMEEM = "\uE004"

    /**
     * Diyanet Türkiye Mushafı kelime indeksini (0-tabanlı) QDC / Muaykli ses takip slotuna eşler.
     * Pozitif k: birebir k. QDC kelimesi. Negatif -k: k ve k+1 QDC kelimelerini kapsayan birleşik kelime.
     */
    fun resolveQdcWordSlot(wordSyncMap: List<Int>?, displayWordIndex0Based: Int): Int {
        if (displayWordIndex0Based < 0) return 1
        return wordSyncMap?.getOrNull(displayWordIndex0Based) ?: (displayWordIndex0Based + 1)
    }

    /** Gösterilen bir kelimenin slotu aktif ses takip indeksine denk geliyor mu? */
    fun matchesActiveWordSlot(slot: Int?, activeWord1Based: Int?): Boolean {
        if (slot == null || activeWord1Based == null) return false
        return if (slot > 0) {
            slot == activeWord1Based
        } else {
            val start = -slot
            activeWord1Based == start || activeWord1Based == start + 1
        }
    }

    private val BIND_TO_NEXT_WORDS = setOf(
        "يا", "ويا", "فيا", "ها", "اي", "أي",
        "من", "في", "فى", "لا", "ما", "عن",
        "ان", "أن", "إن", "قد", "بل", "لم", "لن",
        "او", "أو", "ام", "أم", "اذ", "إذ", "لو", "هل",
        "كل", "ذو", "ذا", "ذي", "ذى"
    )

    /**
     * Cevşen ve Kur'an satır kırmalarında tek heceli nida/edat kelimelerinin
     * (يَا، وَيَا، لَا، مِنْ، فِي، هَٓا vb.) satır sonunda tek başına kalıp sonraki kelimeden
     * kopmasını engellemek için sonraki kelimeye bağlanması gerekip gerekmediğini döner.
     */
    fun shouldBindToNextWord(token: String): Boolean {
        val norm = normalizeArabicForMatch(token).trim()
        return norm.isNotEmpty() && norm in BIND_TO_NEXT_WORDS
    }

    /** Tek başına durak/vakıf işaretlerini (ۖ ۗ ۚ ۙ ۛ ۜ ۔) gerçek kelime sayımından hariç tutar. */
    fun isStandaloneWaqfToken(token: String): Boolean =
        token.isBlank() || STANDALONE_WAQF_REGEX.matches(token)

    fun normalizeArabicForMatch(word: String): String =
        ARABIC_TASHKEEL_REGEX.replace(word, "").replace('ٱ', 'ا')

    /**
     * Diyanet İşleri Başkanlığı Resmî Türkiye Mushafı metnini seçili hata göre kusursuz biçimlendirir:
     * - HAMDULLAH (Shaikh Hamdullah Mushaf): Diyanet metniyle %100 doğal uyumludur; tüm Türkiye
     *   secâvendleri (ط م ج ز ص ق لا ع قف), çeker (dik esre), sekte, imâle, işmâm ve teshîl doğrudan çizilir.
     * - DIYANET_ABAY / DIYANET_LATIF / SCHEHERAZADE (standart Unicode hatlar): Harf veya harekelere
     *   dokunmadan yalnızca Diyanet-Hamdullah özel işaret kodlarını standart Unicode karşılıklarına
     *   (çeker U+0656, ط U+0615, م U+06D8, imâle/işmâm/teshîl) eşler; eksik glif/yanlış şekil sıfırlanır.
     */
    fun formatTurkishMushafArabic(
        text: String,
        fontStyle: QuranFontStyle = QuranFontStyle.HAMDULLAH
    ): String {
        val base = text
            .replace('\u0671', '\u0627')
            .replace("\u06E9", "")
            .replace("\u06DE", "")
        if (fontStyle == QuranFontStyle.HAMDULLAH) {
            return base
        }
        return base
            .replace("\u06ED\u06D9", PH_IMALE)
            .replace("\u06ED\u06D6", PH_ISHMAM)
            .replace("\u06ED\u06D8", PH_TESHIL)
            .replace("\u06ED\u06D7", PH_LOWMEEM)
            .replace('\u06EA', '\u0656') // Diyanet çeker -> standart Unicode dik esre
            .replace('\u06DC', '\u0615') // Diyanet ط -> standart Unicode küçük ط
            .replace("\u06D8", "")       // Diyanet ز (standart Unicode'da م olduğu için önce temizlenir)
            .replace('\u06E2', '\u06D8') // Diyanet م -> standart Unicode vakf-ı lâzım م
            .replace("\u06DF", "")       // Hamdullah özel ع
            .replace("\u06E0", "")       // Hamdullah özel قف
            .replace("\u06EB", "")       // Hamdullah özel med noktası
            .replace("\u06EC", "")       // Hamdullah özel kasr noktası
            .replace("\u06D4", "")       // Hamdullah özel sekte
            .replace("\u06E8", "")       // Hamdullah özel geçiş nûn-u kutnî (Abay'da eksik)
            .replace(PH_IMALE, "\u06EA")
            .replace(PH_ISHMAM, "\u06EB")
            .replace(PH_TESHIL, "\u06EC")
            .replace(PH_LOWMEEM, "\u06ED")
    }

    /**
     * Kelimenin Kur'an'da geçen gerçek bir Lafzatullah (اللّٰه / لِلّٰه / اللّٰهُمَّ vb.) olup olmadığını
     * sıfır yanlış eşleşme ile kontrol eder (ör. خلله / ظلله / اللهو gibi kelimeleri hariç tutar).
     */
    fun isLafzatullahWord(word: String): Boolean =
        normalizeArabicForMatch(word) in LAFZATULLAH_FORMS

    /**
     * Unicode hareke/şedde sıralamasından bağımsız olarak (tüm 113 Besmeleli surede %100 doğru)
     * 1. ayetin başındaki Besmeleyi güvenli biçimde ayırır veya Diyanet metninde Besmele zaten
     * ayrıysa üstte tek satır Besmele gösterilmesini bildirir.
     * Tevbe (9) hariç tüm surelerde (Fâtiha dahil) Besmele ayrı ve üstte tek satırda gösterilir.
     */
    fun stripLeadingBismillah(surahNumber: Int, ayahNumberInSurah: Int, arabic: String): Pair<Boolean, String> {
        if (ayahNumberInSurah != 1 || surahNumber == 9) return false to arabic
        val tokens = arabic.trim().split(Regex("\\s+"))
        if (tokens.size >= 4) {
            val w0 = normalizeArabicForMatch(tokens[0])
            val w1 = normalizeArabicForMatch(tokens[1])
            val w2 = normalizeArabicForMatch(tokens[2])
            val w3 = normalizeArabicForMatch(tokens[3])
            if (w0 == "بسم" && w1 == "الله" && w2 == "الرحمن" && w3 == "الرحيم") {
                if (surahNumber == 1) {
                    // Fâtiha'nın 1. ayeti Besmele'nin kendisidir; üstte tek satır olarak ayrı çizilecek
                    return true to tokens.take(4).joinToString(" ")
                }
                val rest = tokens.drop(4).joinToString(" ").trim()
                return if (rest.isNotEmpty()) true to rest else true to arabic
            }
        }
        // Diyanet Mushafı verisinde 2..114. surelerin 1. ayetleri Besmele'den ayrı tutulur;
        // Tevbe (9) hariç her sure başında Besmele başlığı gösterilmelidir.
        return true to arabic
    }

    fun ayahsForPage(surahs: List<QuranSurah>, pageNumber: Int): List<QuranAyah> {
        val out = ArrayList<QuranAyah>(24)
        for (s in surahs) {
            for (a in s.ayahs) {
                if (a.page == pageNumber) out.add(a)
            }
        }
        return out
    }

    /** İshak Danış sesinden bâb bâb Cevşen-i Kebir (001.mp3..101.mp3) çevrimiçi akış URL'si */
    fun cevsenAudioUrl(babNumber: Int): String {
        val padded = babNumber.coerceIn(1, 101).toString().padStart(3, '0')
        return "https://cdn.jsdelivr.net/gh/saidsamiryilmaz/cevsen-ses@main/ses/$padded.mp3"
    }

    /** Çevrimiçiyken Süleyman Ateş, Suat Yıldırım, Ali Bulaç ve İngilizce Sahih International meallerini çeker */
    fun fetchExtraMealsOnline(surah: Int, ayah: Int): List<Pair<String, String>> {
        return runCatching {
            val url = URL("https://api.alquran.cloud/v1/ayah/$surah:$ayah/editions/tr.ates,tr.yildirim,tr.bulac,en.sahih")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "IkraAndroid/3.0.0")
            }
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).getJSONArray("data")
            val result = ArrayList<Pair<String, String>>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val ed = item.getJSONObject("edition")
                val name = when (ed.optString("identifier")) {
                    "tr.ates" -> "Prof. Dr. Süleyman Ateş"
                    "tr.yildirim" -> "Prof. Dr. Suat Yıldırım"
                    "tr.bulac" -> "Ali Bulaç"
                    "en.sahih" -> "Sahih International (English)"
                    else -> ed.optString("name", "Meal")
                }
                result.add(name to item.optString("text", "").trim())
            }
            result
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun loadCevsen(context: Context): List<CevsenBab> {
        cevsenCache?.let { return it }
        val arr = JSONArray(readJsonAsset(context, "data/cevsen_full.json"))
        val out = ArrayList<CevsenBab>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                CevsenBab(
                    babNumber = o.getInt("b"),
                    arabicLines = jsonStrList(o.getJSONArray("ar")),
                    translitLines = jsonStrList(o.getJSONArray("tr")),
                    turkishLines = jsonStrList(o.getJSONArray("me")),
                    duaArabic = o.optString("da", ""),
                    duaTranslit = o.optString("dt", ""),
                    duaTurkish = o.optString("dm", "")
                )
            )
        }
        cevsenCache = out
        return out
    }

    @Synchronized
    fun loadHadiths(context: Context): List<RichHadith> {
        hadithsCache?.let { return it }
        val arr = JSONArray(readJsonAsset(context, "data/hadiths_full.json"))
        val out = ArrayList<RichHadith>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(RichHadith(text = o.getString("t"), source = o.getString("s")))
        }
        hadithsCache = out
        return out
    }

    fun dailyHadithFor(context: Context, date: LocalDate, offset: Int = 0): RichHadith? {
        val list = runCatching { loadHadiths(context) }.getOrNull() ?: return null
        if (list.isEmpty()) return null
        val idx = nextShuffledIndex(context, "hadith", list.size)
        return list[idx]
    }

    @Volatile private var tesbihatCache: Map<String, List<TesbihatEntry>>? = null

    @Synchronized
    fun loadTesbihat(context: Context, key: String): List<TesbihatEntry> {
        val cache = tesbihatCache ?: run {
            val root = JSONObject(readJsonAsset(context, "data/tesbihat_full.json"))
            val map = HashMap<String, List<TesbihatEntry>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = root.getJSONArray(k)
                val list = ArrayList<TesbihatEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        TesbihatEntry(
                            id = o.optString("id", "step_$i"),
                            title = o.optString("title", ""),
                            note = o.optString("note", ""),
                            arabic = o.optString("ar", ""),
                            translit = o.optString("tr", ""),
                            meaning = o.optString("me", ""),
                            targetCount = o.optInt("count", 1)
                        )
                    )
                }
                map[k] = list
            }
            tesbihatCache = map
            map
        }
        return cache[key] ?: cache["sabah"] ?: emptyList()
    }

    @Volatile private var buyukCevsenCache: List<BuyukCevsenBookSection>? = null

    @Synchronized
    fun loadBuyukCevsen(context: Context): List<BuyukCevsenBookSection> {
        buyukCevsenCache?.let { return it }
        val arr = JSONArray(readJsonAsset(context, "data/buyuk_cevsen_full.json"))
        val out = ArrayList<BuyukCevsenBookSection>(arr.length())
        for (i in 0 until arr.length()) {
            val so = arr.getJSONObject(i)
            val pArr = so.getJSONArray("pages")
            val pages = ArrayList<BuyukCevsenPage>(pArr.length())
            for (j in 0 until pArr.length()) {
                val po = pArr.getJSONObject(j)
                val iArr = po.getJSONArray("items")
                val rows = ArrayList<BuyukCevsenRow>(iArr.length())
                for (k in 0 until iArr.length()) {
                    val ro = iArr.getJSONObject(k)
                    rows.add(
                        BuyukCevsenRow(
                            arabic = ro.optString("ar", ""),
                            translit = ro.optString("tr", ""),
                            meaning = ro.optString("me", ""),
                            isHeader = ro.optInt("h", 0) == 1
                        )
                    )
                }
                pages.add(BuyukCevsenPage(pageNumber = po.optInt("p", j + 1), rows = rows))
            }
            out.add(
                BuyukCevsenBookSection(
                    id = so.optString("id", "sec_$i"),
                    title = so.optString("title", ""),
                    subtitle = so.optString("sub", ""),
                    pages = pages
                )
            )
        }
        buyukCevsenCache = out
        return out
    }

    private fun jsonStrList(arr: JSONArray): List<String> {
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) list.add(arr.getString(i))
        return list
    }

    /**
     * Cevşenü'l-Kebîr nakaratında (Sübhâneke yâ lâ ilâhe illâ ente'l-emâne'l-emâne ... mine'n-nâr)
     * bâblara göre değişen kelimenin (خَلِّصْنَا / اَجِرْنَا / نَجِّنَا) olup olmadığını belirler.
     */
    fun isCevsenRefrainDiffWord(token: String): Boolean {
        val norm = normalizeArabicForMatch(token)
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .trim { !it.isLetter() }
        return norm == "خلصنا" || norm == "اجرنا" || norm == "نجنا"
    }

    private fun spokenArabicLetterWeight(text: String): Double {
        val clean = normalizeArabicForMatch(text)
        var count = 0
        for (ch in clean) {
            if (ch in '\u0621'..'\u064A') count++
        }
        return count.coerceAtLeast(1).toDouble()
    }

    /**
     * İshak Danış Cevşenü'l-Kebîr (001.mp3..101.mp3) canlı sesli takip slotunu hesaplar:
     * - `-2`: 1. Bâb başındaki Besmele-i Şerîfe (0..6.1 sn)
     * - `0..arabicLines.lastIndex`: okunan fıkra/satır
     * - `arabicLines.size`: Bâb sonundaki Sübhâneke nakaratı (~son 9.5 sn)
     */
    fun computeCevsenTrackedSlot(bab: CevsenBab, positionMs: Long, durationMs: Long): Int {
        val lines = bab.arabicLines
        if (lines.isEmpty()) return 0
        if (durationMs <= 1500L) return if (bab.babNumber == 1) -2 else 0
        val pos = positionMs.coerceIn(0L, durationMs)

        // 1. Bâb: İshak Danış 001.mp3 (33.96 sn) birebir ölçümlenmiş zaman sınırları:
        // 0..6.1s Besmele | 6.1..11.6s Allahümme innî... | 11.6..13.8s Yâ Allâh | 13.8..23.6s 9 esmâ | 23.6..33.96s Sübhâneke
        if (bab.babNumber == 1 && lines.size >= 11) {
            val scale = durationMs.toDouble() / 33959.0
            val bismillahEnd = (6100.0 * scale).toLong()
            val introEnd = (11600.0 * scale).toLong()
            val yaAllahEnd = (13800.0 * scale).toLong()
            val refrainStart = (23600.0 * scale).toLong()
            return when {
                pos < bismillahEnd -> -2
                pos < introEnd -> 0
                pos < yaAllahEnd -> 1
                pos >= refrainStart -> lines.size
                else -> {
                    val remCount = (lines.size - 2).coerceAtLeast(1)
                    val frac = ((pos - yaAllahEnd).toDouble() / (refrainStart - yaAllahEnd).coerceAtLeast(1L)).coerceIn(0.0, 0.9999)
                    (2 + (frac * remCount).toInt()).coerceIn(2, lines.lastIndex)
                }
            }
        }

        // 101. Bâb (Hatim Duası): paragraf harf yoğunluğuna göre ağırlıklı dağılım
        if (bab.babNumber == 101) {
            val startMs = 300L
            val span = (durationMs - startMs).coerceAtLeast(1000L)
            val weights = lines.map { spokenArabicLetterWeight(it) + 8.0 }
            val totalW = weights.sum().coerceAtLeast(1.0)
            val targetW = ((pos - startMs).coerceAtLeast(0L).toDouble() / span) * totalW
            var acc = 0.0
            for (i in lines.indices) {
                acc += weights[i]
                if (targetW < acc) return i
            }
            return lines.lastIndex
        }

        // 2..100. Bâblar: Nakarat (Sübhâneke...) sonda ~9.5 sn sürer; fıkralar harf ağırlığına göre ilerler
        val refrainMs = minOf(9500L, (durationMs * 0.31).toLong())
        val bodyStartMs = 250L
        val bodyEndMs = (durationMs - refrainMs).coerceAtLeast(bodyStartMs + 1000L)
        if (pos >= bodyEndMs) return lines.size

        val weights = lines.mapIndexed { idx, line ->
            val base = spokenArabicLetterWeight(line) + 5.0
            if (idx == lines.lastIndex) base * 1.15 else base
        }
        val totalW = weights.sum().coerceAtLeast(1.0)
        val bodySpan = (bodyEndMs - bodyStartMs).coerceAtLeast(1L)
        val targetW = ((pos - bodyStartMs).coerceAtLeast(0L).toDouble() / bodySpan) * totalW
        var acc = 0.0
        for (i in lines.indices) {
            acc += weights[i]
            if (targetW < acc) return i
        }
        return lines.lastIndex
    }
}

data class BuyukCevsenRow(
    val arabic: String,
    val translit: String,
    val meaning: String,
    val isHeader: Boolean = false
)

data class BuyukCevsenPage(
    val pageNumber: Int,
    val rows: List<BuyukCevsenRow>
)

data class BuyukCevsenBookSection(
    val id: String,
    val title: String,
    val subtitle: String,
    val pages: List<BuyukCevsenPage>
)

data class TesbihatEntry(
    val id: String,
    val title: String,
    val note: String,
    val arabic: String,
    val translit: String,
    val meaning: String,
    val targetCount: Int = 1
)
