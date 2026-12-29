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

/**
 * Doğrulanmış çevrimdışı içerik arşivi:
 * - Kur'an-ı Kerim Ayetleri: Diyanet İşleri Başkanlığı Meali
 * - Hadis-i Şerifler: Kütüb-i Sitte (Sahîh-i Buhârî, Sahîh-i Müslim, Sünen-i Tirmizî, İbn Mâce)
 */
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

    val dailyVerses: List<DailyInspiration> = listOf(
        DailyInspiration("Yaratan Rabbinin adıyla oku!", "Alak Suresi, 1 • Diyanet Meali", "Ayet"),
        DailyInspiration("Şüphesiz namaz, müminler üzerine vakitleri belirlenmiş bir farzdır.", "Nisâ Suresi, 103 • Diyanet Meali", "Ayet"),
        DailyInspiration("Bilesiniz ki, kalpler ancak Allah’ı anmakla huzur bulur.", "Ra’d Suresi, 28 • Diyanet Meali", "Ayet"),
        DailyInspiration("Şüphesiz zorlukla beraber bir kolaylık vardır.", "İnşirah Suresi, 5 • Diyanet Meali", "Ayet"),
        DailyInspiration("Rabbim! İlmimi artır.", "Tâhâ Suresi, 114 • Diyanet Meali", "Ayet"),
        DailyInspiration("Bana dua edin, duanıza icabet edeyim.", "Mü’min Suresi, 60 • Diyanet Meali", "Ayet"),
        DailyInspiration("Sabır ve namaz ile Allah’tan yardım isteyin.", "Bakara Suresi, 45 • Diyanet Meali", "Ayet"),
        DailyInspiration("Allah, bir kimseyi ancak gücünün yettiği şeyle yükümlü kılar.", "Bakara Suresi, 286 • Diyanet Meali", "Ayet"),
        DailyInspiration("Nerede olursanız olun, O sizinle beraberdir.", "Hadîd Suresi, 4 • Diyanet Meali", "Ayet"),
        DailyInspiration("İyilikle kötülük bir olmaz. Kötülüğü en güzel bir şekilde sav.", "Fussilet Suresi, 34 • Diyanet Meali", "Ayet"),
        DailyInspiration("Ey iman edenler! Allah’ı çokça zikredin.", "Ahzâb Suresi, 41 • Diyanet Meali", "Ayet"),
        DailyInspiration("Eğer şükrederseniz, elbette size (nimetimi) artırırım.", "İbrahim Suresi, 7 • Diyanet Meali", "Ayet"),
        DailyInspiration("Kullarım, beni senden sorarlarsa, (bilsinler ki) gerçekten ben (onlara çok) yakınım.", "Bakara Suresi, 186 • Diyanet Meali", "Ayet"),
        DailyInspiration("Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.", "Bakara Suresi, 201 • Diyanet Meali", "Ayet"),
        DailyInspiration("Namazı dosdoğru kılın, zekâtı verin ve rükû edenlerle birlikte rükû edin.", "Bakara Suresi, 43 • Diyanet Meali", "Ayet"),
        DailyInspiration("Şüphesiz Allah, sabredenlerle beraberdir.", "Bakara Suresi, 153 • Diyanet Meali", "Ayet"),
        DailyInspiration("Muhakkak ki namaz, hayâsızlıktan ve kötülükten alıkoyar.", "Ankebût Suresi, 45 • Diyanet Meali", "Ayet"),
        DailyInspiration("Öyleyse siz beni anın ki ben de sizi anayım. Bana şükredin, nankörlük etmeyin.", "Bakara Suresi, 152 • Diyanet Meali", "Ayet"),
        DailyInspiration("Kim Allah’a tevekkül ederse, O kendisine yeter.", "Talâk Suresi, 3 • Diyanet Meali", "Ayet"),
        DailyInspiration("Şüphesiz Allah, adaleti, iyilik yapmayı ve yakınlara yardım etmeyi emreder.", "Nahl Suresi, 90 • Diyanet Meali", "Ayet")
    )

    val dailyHadiths: List<DailyInspiration> = listOf(
        DailyInspiration("Ameller ancak niyetlere göredir. Herkese niyet ettiği şey vardır.", "Sahîh-i Buhârî, Bed’ü’l-Vahy, 1", "Hadis"),
        DailyInspiration("Sizin en hayırlınız, Kur’an’ı öğrenen ve öğretendir.", "Sahîh-i Buhârî, Fezâilü’l-Kur’ân, 21", "Hadis"),
        DailyInspiration("Kolaylaştırınız, zorlaştırmayınız; müjdeleyiniz, nefret ettirmeyiniz.", "Sahîh-i Buhârî, İlim, 11", "Hadis"),
        DailyInspiration("Temizlik imanın yarısıdır.", "Sahîh-i Müslim, Tahâret, 1", "Hadis"),
        DailyInspiration("Güzel söz sadakadır.", "Sahîh-i Buhârî, Edeb, 34", "Hadis"),
        DailyInspiration("Namaz dinin direğidir.", "Sünen-i Tirmizî, Îmân, 8", "Hadis"),
        DailyInspiration("Kulun Rabbine en yakın olduğu an, secde halidir. O halde secdede çok dua ediniz.", "Sahîh-i Müslim, Salât, 215", "Hadis"),
        DailyInspiration("İki nimet vardır ki insanların çoğu bunda aldanmıştır: Sağlık ve boş vakit.", "Sahîh-i Buhârî, Rikâk, 1", "Hadis"),
        DailyInspiration("Mümin, insanların canları ve malları konusunda kendisinden emin oldukları kimsedir.", "Sünen-i Tirmizî, Îmân, 12", "Hadis"),
        DailyInspiration("Merhamet etmeyene merhamet olunmaz.", "Sahîh-i Buhârî, Edeb, 18", "Hadis"),
        DailyInspiration("Allah’a en sevimli amel, az da olsa devamlı olanıdır.", "Sahîh-i Buhârî, Rikâk, 18", "Hadis"),
        DailyInspiration("Kardeşinin yüzüne tebessüm etmen senin için bir sadakadır.", "Sünen-i Tirmizî, Birr, 36", "Hadis"),
        DailyInspiration("İlim talep etmek her Müslümana farzdır.", "Sünen-i İbn Mâce, Mukaddime, 17", "Hadis"),
        DailyInspiration("Dua, ibadetin özüdür.", "Sünen-i Tirmizî, Deavât, 1", "Hadis"),
        DailyInspiration("Kim bir hayra vesile olursa, onu yapan gibi sevap alır.", "Sahîh-i Müslim, İmâre, 133", "Hadis"),
        DailyInspiration("Hiçbiriniz kendisi için istediğini mümin kardeşi için de istemedikçe kâmil iman etmiş olmaz.", "Sahîh-i Buhârî, Îmân, 7", "Hadis"),
        DailyInspiration("Müslüman, dilinden ve elinden diğer Müslümanların güvende olduğu kimsedir.", "Sahîh-i Buhârî, Îmân, 4", "Hadis"),
        DailyInspiration("Beş vakit namaz ve bir cuma diğer cumaya kadar, büyük günahlardan kaçınıldıkça aradaki günahlara kefarettir.", "Sahîh-i Müslim, Tahâret, 16", "Hadis"),
        DailyInspiration("Allah’ım! Faydasız ilimden, ürpermeyen kalpten, doymayan nefisten ve kabul olunmayan duadan sana sığınırım.", "Sahîh-i Müslim, Zikir, 73", "Hadis"),
        DailyInspiration("Kıyamet gününde müminin mizanında güzel ahlaktan daha ağır hiçbir şey bulunmayacaktır.", "Sünen-i Tirmizî, Birr, 62", "Hadis")
    )

    val dailyInspirations: List<DailyInspiration> = dailyVerses + dailyHadiths

    fun verseForDate(date: LocalDate, offset: Int = 0): DailyInspiration {
        val idx = ((date.dayOfYear + offset) % dailyVerses.size + dailyVerses.size) % dailyVerses.size
        return dailyVerses[idx]
    }

    fun hadithForDate(date: LocalDate, offset: Int = 0): DailyInspiration {
        val idx = ((date.dayOfYear + offset) % dailyHadiths.size + dailyHadiths.size) % dailyHadiths.size
        return dailyHadiths[idx]
    }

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
