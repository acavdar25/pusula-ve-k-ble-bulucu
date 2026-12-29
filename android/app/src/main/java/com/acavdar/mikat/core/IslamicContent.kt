package com.acavdar.mikat.core

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

data class DailyInspiration(
    val text: String,
    val source: String,
    val type: String // "Ayet" veya "Hadis"
)

data class ReligiousDay(
    val name: String,
    val description: String,
    val hijriLabel: String,
    val date: LocalDate,
    val daysUntil: Long
)

data class ZikirPreset(
    val id: String,
    val title: String,
    val arabic: String,
    val meaning: String,
    val defaultTarget: Int
)

enum class KazaKey(val titleTr: String) {
    SABAH("Sabah"),
    OGLE("Öğle"),
    IKINDI("İkindi"),
    AKSAM("Akşam"),
    YATSI("Yatsı"),
    VITIR("Vitir")
}

object IslamicContent {

    val zikirPresets: List<ZikirPreset> = listOf(
        ZikirPreset("subhanallah", "Sübhanallah", "سُبْحَانَ اللّٰهِ", "Allah her türlü eksiklikten münezzehtir", 33),
        ZikirPreset("elhamdulillah", "Elhamdülillah", "اَلْحَمْدُ لِلّٰهِ", "Hamd yalnızca Allah’a mahsustur", 33),
        ZikirPreset("allahuekber", "Allahu Ekber", "اَللّٰهُ أَكْبَرُ", "Allah en büyüktür", 33),
        ZikirPreset("kelimeitevhid", "Lâ ilâhe illallah", "لَا إِلٰهَ إِلَّا اللّٰهُ", "Allah’tan başka ilah yoktur", 100),
        ZikirPreset("istigfar", "Estağfirullah", "أَسْتَغْفِرُ اللّٰهَ", "Allah’tan bağışlanma dilerim", 100),
        ZikirPreset("salavat", "Allahümme salli alâ Muhammed", "اَللّٰهُمَّ صَلِّ عَلٰى مُحَمَّدٍ", "Allah’ım, Efendimiz Muhammed’e salât eyle", 100),
        ZikirPreset("hasbunallah", "Hasbünallahu ve ni’mel vekîl", "حَسْبُنَا اللّٰهُ وَنِعْمَ الْوَكِيلُ", "Allah bize yeter, O ne güzel vekildir", 33)
    )

    val dailyInspirations: List<DailyInspiration> = listOf(
        DailyInspiration("Yaratan Rabbinin adıyla oku!", "Alak Suresi, 1", "Ayet"),
        DailyInspiration("Şüphesiz namaz, müminler üzerine vakitleri belirlenmiş bir farzdır.", "Nisâ Suresi, 103", "Ayet"),
        DailyInspiration("Bilesiniz ki, kalpler ancak Allah’ı anmakla huzur bulur.", "Ra’d Suresi, 28", "Ayet"),
        DailyInspiration("Şüphesiz zorlukla beraber bir kolaylık vardır.", "İnşirah Suresi, 5", "Ayet"),
        DailyInspiration("Rabbim! İlmimi artır.", "Tâhâ Suresi, 114", "Ayet"),
        DailyInspiration("Bana dua edin, duanıza icabet edeyim.", "Mü’min Suresi, 60", "Ayet"),
        DailyInspiration("Sabır ve namaz ile Allah’tan yardım isteyin.", "Bakara Suresi, 45", "Ayet"),
        DailyInspiration("Allah hiçbir kimseye güç yetireceğinden fazlasını yüklemez.", "Bakara Suresi, 286", "Ayet"),
        DailyInspiration("Nerede olursanız olun, O sizinle beraberdir.", "Hadîd Suresi, 4", "Ayet"),
        DailyInspiration("İyilikle kötülük bir olmaz. Kötülüğü en güzel bir şekilde sav.", "Fussilet Suresi, 34", "Ayet"),
        DailyInspiration("Ey iman edenler! Allah’ı çokça zikredin.", "Ahzâb Suresi, 41", "Ayet"),
        DailyInspiration("Şükrederseniz elbette size nimetimi artırırım.", "İbrahim Suresi, 7", "Ayet"),
        DailyInspiration("Kullarım sana beni sorduğunda, bilsinler ki ben çok yakınım.", "Bakara Suresi, 186", "Ayet"),
        DailyInspiration("Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver.", "Bakara Suresi, 201", "Ayet"),
        DailyInspiration("Ameller ancak niyetlere göredir.", "Buhârî, Bed’ü’l-Vahy, 1", "Hadis"),
        DailyInspiration("Sizin en hayırlınız, Kur’an’ı öğrenen ve öğretendir.", "Buhârî, Fezâilü’l-Kur’ân, 21", "Hadis"),
        DailyInspiration("Kolaylaştırınız, zorlaştırmayınız; müjdeleyiniz, nefret ettirmeyiniz.", "Buhârî, İlim, 11", "Hadis"),
        DailyInspiration("Temizlik imanın yarısıdır.", "Müslim, Tahâret, 1", "Hadis"),
        DailyInspiration("Güzel söz sadakadır.", "Buhârî, Edeb, 34", "Hadis"),
        DailyInspiration("İnsanların en hayırlısı, insanlara faydalı olandır.", "Taberânî, el-Mu’cemü’l-Evsat", "Hadis"),
        DailyInspiration("Namaz dinin direğidir.", "Tirmizî, Îmân, 8", "Hadis"),
        DailyInspiration("Kulun Rabbine en yakın olduğu an, secde halidir.", "Müslim, Salât, 215", "Hadis"),
        DailyInspiration("İki nimet vardır ki insanların çoğu bunda aldanmıştır: Sağlık ve boş vakit.", "Buhârî, Rikâk, 1", "Hadis"),
        DailyInspiration("Mümin, elinden ve dilinden insanların güvende olduğu kimsedir.", "Tirmizî, Îmân, 12", "Hadis"),
        DailyInspiration("Merhamet etmeyene merhamet olunmaz.", "Buhârî, Edeb, 18", "Hadis"),
        DailyInspiration("Allah’a en sevimli amel, az da olsa devamlı olanıdır.", "Buhârî, Rikâk, 18", "Hadis"),
        DailyInspiration("Tebessüm etmek sadakadır.", "Tirmizî, Birr, 36", "Hadis"),
        DailyInspiration("İlim talep etmek her Müslümana farzdır.", "İbn Mâce, Mukaddime, 17", "Hadis"),
        DailyInspiration("Dua, ibadetin özüdür.", "Tirmizî, Deavât, 1", "Hadis"),
        DailyInspiration("Kim bir hayra vesile olursa, onu yapan gibi sevap alır.", "Müslim, İmâre, 133", "Hadis")
    )

    fun inspirationForDate(date: LocalDate, offset: Int = 0): DailyInspiration {
        val idx = ((date.dayOfYear + offset) % dailyInspirations.size + dailyInspirations.size) % dailyInspirations.size
        return dailyInspirations[idx]
    }

    /**
     * Hicrî takvim üzerinden önümüzdeki 370 gün içindeki tüm önemli dini günleri (kandiller, Ramazan, bayramlar) hesaplar.
     */
    fun upcomingReligiousDays(fromDate: LocalDate = LocalDate.now()): List<ReligiousDay> {
        data class HijriEventSpec(val month: Int, val day: Int, val name: String, val desc: String, val hijriText: String)

        val specs = listOf(
            HijriEventSpec(1, 1, "Hicrî Yılbaşı", "Yeni Hicrî yılın başlangıcı", "1 Muharrem"),
            HijriEventSpec(1, 10, "Aşure Günü", "Muharrem ayının 10. günü", "10 Muharrem"),
            HijriEventSpec(3, 12, "Mevlid Kandili", "Peygamber Efendimizin (s.a.v.) veladet gecesi", "12 Rebiülevvel"),
            HijriEventSpec(7, 1, "Üç Ayların Başlangıcı", "Recep, Şaban ve Ramazan mevsimi", "1 Recep"),
            HijriEventSpec(7, 27, "Miraç Kandili", "İsrâ ve Miraç mucizesi gecesi", "27 Recep"),
            HijriEventSpec(8, 15, "Berat Kandili", "Şaban ayının 15. gecesi", "15 Şaban"),
            HijriEventSpec(9, 1, "Ramazan Başlangıcı", "On bir ayın sultanı Ramazan-ı Şerif", "1 Ramazan"),
            HijriEventSpec(9, 27, "Kadir Gecesi", "Bin aydan hayırlı mübarek gece", "27 Ramazan"),
            HijriEventSpec(10, 1, "Ramazan Bayramı (1. Gün)", "Ramazan Bayramı başlangıcı", "1 Şevval"),
            HijriEventSpec(12, 9, "Arefe Günü", "Kurban Bayramı arifesi", "9 Zilhicce"),
            HijriEventSpec(12, 10, "Kurban Bayramı (1. Gün)", "Kurban Bayramı başlangıcı", "10 Zilhicce")
        )

        val found = mutableListOf<ReligiousDay>()
        val seenKeys = mutableSetOf<String>()
        // Regaib Kandili: Recep ayının ilk Perşembesini Cumaya bağlayan gece (Perşembe günü)
        for (i in 0L..375L) {
            val d = fromDate.plusDays(i)
            val h = runCatching { HijrahDate.from(d) }.getOrNull() ?: continue
            val hm = h.get(ChronoField.MONTH_OF_YEAR)
            val hd = h.get(ChronoField.DAY_OF_MONTH)
            val hy = h.get(ChronoField.YEAR)

            if (hm == 7 && hd in 1..7 && d.dayOfWeek.value == 4) {
                val key = "regaib_$hy"
                if (seenKeys.add(key)) {
                    found.add(
                        ReligiousDay(
                            name = "Regaib Kandili",
                            description = "Recep ayının ilk Cuma gecesi",
                            hijriLabel = "$hd Recep $hy",
                            date = d,
                            daysUntil = ChronoUnit.DAYS.between(fromDate, d)
                        )
                    )
                }
            }

            for (spec in specs) {
                if (hm == spec.month && hd == spec.day) {
                    val key = "${spec.month}_${spec.day}_$hy"
                    if (seenKeys.add(key)) {
                        found.add(
                            ReligiousDay(
                                name = spec.name,
                                description = spec.desc,
                                hijriLabel = "${spec.hijriText} $hy",
                                date = d,
                                daysUntil = ChronoUnit.DAYS.between(fromDate, d)
                            )
                        )
                    }
                }
            }
        }
        return found.sortedBy { it.daysUntil }
    }
}
