package com.acavdar.mikat.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

data class TesbihatStep(
    val title: String,
    val arabic: String,
    val translit: String,
    val meaning: String,
    val targetCount: Int = 1
)

data class EsmaItem(
    val id: Int,
    val arabic: String,
    val nameTr: String,
    val meaningTr: String,
    val zikirCount: Int
)

data class DuaCardItem(
    val id: String,
    val category: String,
    val title: String,
    val arabic: String,
    val translit: String,
    val meaning: String,
    val source: String
)

data class IlmihalTopic(
    val id: String,
    val title: String,
    val summary: String,
    val points: List<String>
)

data class SunnahFastStatus(
    val isRamadan: Boolean,
    val hijriMonth: Int,
    val hijriDay: Int,
    val todayLabel: String?,
    val nextRecommendedText: String
)

/**
 * Namaz Tesbihatı (Kısa & Uzun 5 Vakit), Esmâü'l-Hüsnâ (99 İsim),
 * Hisnü'l-Müslim Vakte Göre Akıllı Dualar, Pratik İlmihal ve Sünnet Oruç Rehberi.
 */
object SpiritualLibrary {

    private val ayetelKursi = TesbihatStep(
        title = "Âyetel Kürsî (Bakara 255)",
        arabic = "اَللّٰهُ لَٓا اِلٰهَ اِلَّا هُوَ الْحَىُّ الْقَيُّومُۚ لَا تَاْخُذُهُ سِنَةٌ وَلَا نَوْمٌؕ لَهُ مَا فِى السَّمٰوَاتِ وَمَا فِى الْاَرْضِؕ مَنْ ذَا الَّذ۪ى يَشْفَعُ عِنْدَهُٓ اِلَّا بِاِذْنِه۪ؕ يَعْلَمُ مَا بَيْنَ اَيْد۪يهِمْ وَمَا خَلْفَهُمْۚ وَلَا يُح۪يطُونَ بِشَىْءٍ مِنْ عِلْمِه۪ٓ اِلَّا بِمَا شَٓاءَۚ وَسِعَ كُرْسِيُّهُ السَّمٰوَاتِ وَالْاَرْضَۚ وَلَا يَؤُ۫دُهُ حِفْظُهُمَاۚ وَهُوَ الْعَلِىُّ الْعَظ۪يمُ",
        translit = "Allâhü lâ ilâhe illâ hüvel hayyül kayyûm. Lâ te'huzühû sinetün ve lâ nevm. Lehû mâ fis-semâvâti ve mâ fil ard. Men zellezî yeşfeu indehû illâ bi-iznih. Ya'lemü mâ beyne eydîhim ve mâ halfehüm ve lâ yühîtûne bi-şey'in min ilmihî illâ bimâ şâe. Vesia kürsiyyühüs-semâvâti vel ard. Ve lâ yeûdühû hıfzuhümâ ve hüvel aliyyül azîm.",
        meaning = "Allah, kendisinden başka hiçbir ilâh olmayandır. Diridir, kayyumdur. O'nu ne bir uyuklama tutabilir, ne de bir uyku. Göklerdeki her şey, yerdeki her şey O'nundur. İzni olmaksızın O'nun katında şefaatte bulunacak kimdir? O, kulların önlerindekileri ve arkalarındakileri bilir. Onlar O'nun ilminden, kendisinin dilediği kadarından başka bir şey kavrayamazlar. O'nun kürsüsü bütün gökleri ve yeri kaplayıp kuşatmıştır. Gökleri ve yeri koruyup gözetmek O'na güç gelmez. O, yücedir, büyüktür."
    )

    private val hasrSonUc = TesbihatStep(
        title = "Haşr Suresi Son 3 Ayet (Hüvallâhüllezî)",
        arabic = "هُوَ اللّٰهُ الَّذ۪ى لَٓا اِلٰهَ اِلَّا هُوَۚ عَالِمُ الْغَيْبِ وَالشَّهَادَةِۚ هُوَ الرَّحْمٰنُ الرَّح۪يمُ ۝ هُوَ اللّٰهُ الَّذ۪ى لَٓا اِلٰهَ اِلَّا هُوَۚ اَلْمَلِكُ الْقُدُّوسُ السَّلَامُ الْمُؤْمِنُ الْمُهَيْمِنُ الْعَز۪يزُ الْجَبَّارُ الْمُتَكَبِّرُؕ سُبْحَانَ اللّٰهِ عَمَّا يُشْرِكُونَ ۝ هُوَ اللّٰهُ الْخَالِقُ الْبَارِئُ الْمُصَوِّرُ لَهُ الْاَسْمَٓاءُ الْحُسْنٰىؕ يُسَبِّحُ لَهُ مَا فِى السَّمٰوَاتِ وَالْاَرْضِۚ وَهُوَ الْعَز۪يزُ الْحَك۪يمُ",
        translit = "Hüvallâhüllezî lâ ilâhe illâ hû. Âlimül gaybi veş-şehâdeti hüver-rahmânür-rahîm. Hüvallâhüllezî lâ ilâhe illâ hû. El-melikül kuddûsüs-selâmül mü'minül müheyminül azîzül cebbârül mütekebbir. Sübhânallâhi ammâ yüşrikûn. Hüvallâhül hâlikul bâriül musavviru lehül esmâül hüsnâ. Yüsebbihu lehû mâ fis-semâvâti vel ard. Ve hüvel azîzül hakîm.",
        meaning = "O, kendisinden başka hiçbir ilâh bulunmayan Allah'tır. Gaybı da görünen âlemi de bilendir. O Rahmân'dır, Rahîm'dir. O Melik, Kuddûs, Selâm, Mü'min, Müheymin, Azîz, Cebbâr ve Mütekebbir'dir. O yaratan, yoktan var eden, şekil veren Allah'tır. En güzel isimler O'nundur."
    )

    private val amenerrasulu = TesbihatStep(
        title = "Âmenerrasûlü (Bakara 285–286)",
        arabic = "اٰمَنَ الرَّسُولُ بِمَٓا اُنْزِلَ اِلَيْهِ مِنْ رَبِّه۪ وَالْمُؤْمِنُونَؕ كُلٌّ اٰمَنَ بِاللّٰهِ وَمَلٰٓئِكَتِه۪ وَكُتُبِه۪ وَرُسُلِه۪ؕ لَا نُفَرِّقُ بَيْنَ اَحَدٍ مِنْ رُسُلِه۪۠ وَقَالُوا سَمِعْنَا وَاَطَعْنَا غُفْرَانَكَ رَبَّنَا وَاِلَيْكَ الْمَص۪يرُ ۝ لَا يُكَلِّفُ اللّٰهُ نَفْساً اِلَّا وُسْعَهَاؕ لَهَا مَا كَسَبَتْ وَعَلَيْهَا مَا اكْتَسَبَتْؕ رَبَّنَا لَا تُؤَاخِذْنَٓا اِنْ نَس۪ينَٓا اَوْ اَخْطَاْنَاۚ رَبَّنَا وَلَا تَحْمِلْ عَلَيْنَٓا اِصْراً كَمَا حَمَلْتَهُ عَلَى الَّذ۪ينَ مِنْ قَبْلِنَاۚ رَبَّنَا وَلَا تُحَمِّلْنَا مَا لَا طَاقَةَ لَنَا بِه۪ۚ وَاعْفُ عَنَّا۠ وَاغْفِرْ لَنَا۠ وَارْحَمْنَا۠ اَنْتَ مَوْلٰينَا فَانْصُرْنَا عَلَى الْقَوْمِ الْكَافِر۪ينَ",
        translit = "Âmener-rasûlü bimâ ünzile ileyhi min rabbihî vel mü'minûn. Küllün âmene billâhi ve melâiketihî ve kütübihî ve rusülih... Lâ yükellifullâhü nefsen illâ vüs'ahâ... Rabbenâ lâ tüâhıznâ in nesînâ ev ahta'nâ... Va'fü annâ vağfir lenâ verhamnâ ente mevlânâ fensurnâ alel kavmil kâfirîn.",
        meaning = "Peygamber, Rabbinden kendisine indirilene iman etti, mü'minler de... Allah, bir kimseyi ancak gücünün yettiği şeyle yükümlü kılar. Rabbimiz! Unutur ya da yanılırsak bizi sorumlu tutma! Bizi affet, bizi bağışla, bize merhamet et! Sen bizim Mevlâmızsın."
    )

    val shortTesbihat: List<TesbihatStep> = listOf(
        TesbihatStep(
            title = "1. Selamdan Sonra",
            arabic = "اَللّٰهُمَّ اَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْاِكْرَامِ",
            translit = "Allâhümme entes-selâmü ve minkes-selâm, tebârekte yâ zel-celâli vel-ikrâm.",
            meaning = "Allah'ım! Sen Selâm'sın, esenlik ve kurtuluş Sendendir. Ey celâl ve ikram sahibi Rabbim, Sen yücesin."
        ),
        TesbihatStep(
            title = "2. Salâten Tüncînâ / Resûl'e Salavat",
            arabic = "عَلٰى رَسُولِنَا صَلَوَاتٌ ۝ اَللّٰهُمَّ صَلِّ عَلٰى سَيِّدِنَا مُحَمَّدٍ وَعَلٰى اٰلِ سَيِّدِنَا مُحَمَّدٍ",
            translit = "Alâ rasûlinâ salavât: Allâhümme salli alâ seyyidinâ Muhammedin ve alâ âli seyyidinâ Muhammed.",
            meaning = "Peygamberimiz Hz. Muhammed'e ve âline salât ve selâm olsun."
        ),
        ayetelKursi,
        TesbihatStep(
            title = "4. Sübhânallâh (33 Defa)",
            arabic = "سُبْحَانَ اللّٰهِ",
            translit = "Sübhânallâh",
            meaning = "Allah bütün noksan sıfatlardan münezzehtir.",
            targetCount = 33
        ),
        TesbihatStep(
            title = "5. Elhamdülillâh (33 Defa)",
            arabic = "اَلْحَمْدُ لِلّٰهِ",
            translit = "Elhamdülillâh",
            meaning = "Bütün hamd ve övgüler Allah'a mahsustur.",
            targetCount = 33
        ),
        TesbihatStep(
            title = "6. Allâhü Ekber (33 Defa)",
            arabic = "اَللّٰهُ اَكْبَرُ",
            translit = "Allâhü Ekber",
            meaning = "Allah en büyüktür.",
            targetCount = 33
        ),
        TesbihatStep(
            title = "7. Yüzüncü Kelime-i Tevhid",
            arabic = "لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُۚ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلٰى كُلِّ شَىْءٍ قَد۪يرٌ",
            translit = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehül mülkü ve lehül hamdü ve hüve alâ külli şey'in kadîr.",
            meaning = "Allah'tan başka ilâh yoktur; O birdir, ortağı yoktur. Mülk de hamd de O'nundur; O her şeye gücü yetendir."
        ),
        TesbihatStep(
            title = "8. Kısa Namaz Duası",
            arabic = "رَبَّنَٓا اٰتِنَا فِى الدُّنْيَا حَسَنَةً وَفِى الْاٰخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ ۝ اٰم۪ينَ",
            translit = "Rabbenâ âtinâ fid-dünyâ haseneten ve fil-âhireti haseneten ve kınâ azâben-nâr. Birahmetike yâ erhamer-râhimîn. El-Fâtiha.",
            meaning = "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru. Âmin."
        )
    )

    fun longTesbihatFor(prayer: PrayerKey): List<TesbihatStep> {
        val list = mutableListOf<TesbihatStep>()
        list.add(
            TesbihatStep(
                title = "1. Selamdan Sonra İstiğfar & Selâm",
                arabic = "اَسْتَغْفِرُ اللّٰهَ الْعَظ۪يمَ (3) ۝ اَللّٰهُمَّ اَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْاِكْرَامِ",
                translit = "Estağfirullâhel azîm (3 defa). Allâhümme entes-selâmü ve minkes-selâm, tebârekte yâ zel-celâli vel-ikrâm.",
                meaning = "Yüce Allah'tan bağışlanma dilerim. Allah'ım, esenlik Sendendir; ey celâl ve ikram sahibi Rabbim, Sen yücesin.",
                targetCount = 3
            )
        )
        if (prayer == PrayerKey.IMSAK || prayer == PrayerKey.AKSAM) {
            list.add(
                TesbihatStep(
                    title = "2. Sabah & Akşam 10'lu Tevhid (10 Defa)",
                    arabic = "لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُۚ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ يُحْي۪ى وَيُم۪يتُ وَهُوَ عَلٰى كُلِّ شَىْءٍ قَد۪يرٌ",
                    translit = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehül mülkü ve lehül hamdü yuhyî ve yümîtü ve hüve alâ külli şey'in kadîr.",
                    meaning = "Allah'tan başka ilâh yoktur; ortağı yoktur. Dirilten ve öldüren O'dur; O her şeye kadirdir. (Sabah ve akşam namazlarından sonra 10 defa okunur.)",
                    targetCount = 10
                )
            )
            list.add(
                TesbihatStep(
                    title = "3. Cehennemden Sığınma — Ecirnâ (7 Defa)",
                    arabic = "اَللّٰهُمَّ اَجِرْنَا مِنَ النَّارِ",
                    translit = "Allâhümme ecirnâ mine'n-nâr.",
                    meaning = "Allah'ım, bizi Cehennem ateşinden koru! (Sabah ve akşam namazlarından sonra 7 defa okunması sünnettir.)",
                    targetCount = 7
                )
            )
        }
        list.add(
            TesbihatStep(
                title = "Salavat & Sübhânallâhi Velhamdülillâh",
                arabic = "سُبْحَانَ اللّٰهِ وَالْحَمْدُ لِلّٰهِ وَلَٓا اِلٰهَ اِلَّا اللّٰهُ وَاللّٰهُ اَكْبَرُ وَلَا حَوْلَ وَلَا قُوَّةَ اِلَّا بِاللّٰهِ الْعَلِىِّ الْعَظ۪يمِ",
                translit = "Sübhânallâhi velhamdülillâhi ve lâ ilâhe illallâhü vallâhü ekber, ve lâ havle ve lâ kuvvete illâ billâhil aliyyil azîm.",
                meaning = "Allah noksanlardan münezzehtir, hamd Allah'adır, Allah'tan başka ilâh yoktur, Allah en büyüktür; güç ve kuvvet ancak Yüce Allah'ındır."
            )
        )
        list.add(ayetelKursi)
        list.add(TesbihatStep("Sübhânallâh (33 Defa)", "سُبْحَانَ اللّٰهِ", "Sübhânallâh", "Allah tüm noksanlıklardan münezzehtir.", 33))
        list.add(TesbihatStep("Elhamdülillâh (33 Defa)", "اَلْحَمْدُ لِلّٰهِ", "Elhamdülillâh", "Hamd yalnızca Allah'a mahsustur.", 33))
        list.add(TesbihatStep("Allâhü Ekber (33 Defa)", "اَللّٰهُ اَكْبَرُ", "Allâhü Ekber", "Allah her şeyden yücedir.", 33))
        list.add(
            TesbihatStep(
                title = "100. Tevhid & Dua Hazırlığı",
                arabic = "لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُۚ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلٰى كُلِّ شَىْءٍ قَد۪يرٌ",
                translit = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehül mülkü ve lehül hamdü ve hüve alâ külli şey'in kadîr.",
                meaning = "Allah'tan başka ilâh yoktur, O birdir, ortağı yoktur. Mülk O'nundur, hamd O'nadır."
            )
        )
        list.add(
            TesbihatStep(
                title = "Fa'lem Ennehû Lâ ilâhe illallâh (33 Defa)",
                arabic = "فَاعْلَمْ اَنَّهُ لَٓا اِلٰهَ اِلَّا اللّٰهُ",
                translit = "Fa'lem ennehû lâ ilâhe illallâh (33 defa: Lâ ilâhe illallâh, sonunda Muhammedür-Rasûlullâh).",
                meaning = "Bil ki Allah'tan başka hiçbir ilâh yoktur. (33 defa tevhid çekilir.)",
                targetCount = 33
            )
        )
        list.add(
            TesbihatStep(
                title = "İsm-i Âzam Duası (Şâh-ı Nakşibend / Esmâ-i Hüsnâ)",
                arabic = "يَا جَم۪يلُ يَا اَللّٰهُ ٭ يَا قَر۪يبُ يَا اَللّٰهُ ٭ يَا مُج۪يبُ يَا اَللّٰهُ ٭ يَا حَب۪يبُ يَا اَللّٰهُ ٭ يَا رَؤُ۫فُ يَا اَللّٰهُ ٭ يَا عَطُوفُ يَا اَللّٰهُ ٭ يَا مَعْرُوفُ يَا اَللّٰهُ ٭ يَا لَط۪يفُ يَا اَللّٰهُ ٭ يَا عَظ۪يمُ يَا اَللّٰهُ ٭ يَا حَنَّانُ يَا اَللّٰهُ ٭ يَا مَنَّانُ يَا اَللّٰهُ",
                translit = "Yâ Cemîlü yâ Allâh, yâ Karîbü yâ Allâh, yâ Mücîbü yâ Allâh, yâ Habîbü yâ Allâh, yâ Raûfü yâ Allâh, yâ Atûfü yâ Allâh, yâ Ma'rûfü yâ Allâh, yâ Latîfü yâ Allâh, yâ Azîmü yâ Allâh, yâ Hannânü yâ Allâh, yâ Mennânü yâ Allâh, yâ Deyyânü yâ Allâh, yâ Sübhânü yâ Allâh, yâ Emânü yâ Allâh, yâ Bürhânü yâ Allâh, yâ Sultânü yâ Allâh, yâ Müsteânü yâ Allâh, yâ Muhsinü yâ Allâh, yâ Rahmânü yâ Allâh, yâ Rahîmü yâ Allâh, yâ Kerîmü yâ Allâh!",
                meaning = "Ey Cemîl, Karîb, Mücîb, Habîb, Raûf, Latîf, Azîm, Hannân, Mennân, Rahmân ve Rahîm olan Allah'ım! Bu güzel isimlerinin hakkı için dualarımızı kabul buyur."
            )
        )
        when (prayer) {
            PrayerKey.IMSAK, PrayerKey.AKSAM -> list.add(hasrSonUc)
            PrayerKey.YATSI -> list.add(amenerrasulu)
            PrayerKey.OGLE -> list.add(
                TesbihatStep(
                    title = "Öğle Vakti Aşr-ı Şerif (Fetih Suresi 27–29)",
                    arabic = "مُحَمَّدٌ رَسُولُ اللّٰهِؕ وَالَّذ۪ينَ مَعَهُٓ اَشِدَّٓاءُ عَلَى الْكُفَّارِ رُحَمَٓاءُ بَيْنَهُمْ تَرٰيهُمْ رُكَّعاً سُجَّداً يَبْتَغُونَ فَضْلاً مِنَ اللّٰهِ وَرِضْوَاناً",
                    translit = "Muhammedür-rasûlullâh. Vellezîne meahû eşiddâü alel küffâri ruhamâü beynehüm terâhüm rükkean sücceden yebteğûne fadlen minallâhi ve rıdvânâ...",
                    meaning = "Muhammed Allah'ın elçisidir. Onunla beraber olanlar inkârcılara karşı çetin, birbirlerine karşı merhametlidirler. (Tamamını Kur'an sekmesinden Fetih Suresi 27–29'dan okuyabilirsiniz.)"
                )
            )
            PrayerKey.IKINDI -> list.add(
                TesbihatStep(
                    title = "İkindi Vakti Aşr-ı Şerif (Nebe Suresi)",
                    arabic = "عَمَّ يَتَسَٓاءَلُونَ ۝ عَنِ النَّبَاِ الْعَظ۪يمِ ۝ اَلَّذ۪ى هُمْ ف۪يهِ مُخْتَلِفُونَ",
                    translit = "Amme yetesâelûn. Anin-nebeil azîm. Ellezî hüm fîhi muhtelifûn... (İkindi namazından sonra Nebe / Amme Suresi okunması güzel bir âdettir.)",
                    meaning = "Birbirlerine neyi soruyorlar? Büyük haberi mi? (Tamamını Kur'an sekmesinden 78. Nebe Suresi olarak okuyabilirsiniz.)"
                )
            )
            else -> list.add(hasrSonUc)
        }
        list.add(
            TesbihatStep(
                title = "Kapsamlı Namaz Duası & Fatiha",
                arabic = "اَللّٰهُمَّ تَقَبَّلْ مِنَّا صَلَاتَنَا وَدُعَٓاءَنَا ۝ رَبَّنَٓا اٰتِنَا فِى الدُّنْيَا حَسَنَةً وَفِى الْاٰخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ ۝ وَالْحَمْدُ لِلّٰهِ رَبِّ الْعَالَم۪ينَ",
                translit = "Allâhümme tekabbel minnâ salâtenâ ve duâenâ. Rabbenâ âtinâ fid-dünyâ haseneten ve fil-âhireti haseneten ve kınâ azâben-nâr. Sübhâne rabbike rabbil izzeti ammâ yesıfûn, ve selâmün alel mürselîn, velhamdülillâhi rabbil âlemîn. El-Fâtiha.",
                meaning = "Allah'ım namazımızı ve duamızı kabul buyur; bize dünyada ve ahirette iyilik ver. Âlemlerin Rabbi Allah'a hamdolsun."
            )
        )
        return list
    }

    /** Esmâü'l-Hüsnâ — Tam 99 İsim */
    val esmaulHusna: List<EsmaItem> = listOf(
        EsmaItem(1, "اَللّٰهُ", "Allah", "Eşi ve benzeri olmayan, bütün kemal sıfatları kendinde toplayan tek İlâh", 66),
        EsmaItem(2, "اَلرَّحْمٰنُ", "er-Rahmân", "Dünyada bütün yaratılmışlara merhamet edip nimet veren", 298),
        EsmaItem(3, "اَلرَّحِيمُ", "er-Rahîm", "Ahirette yalnızca mü'minlere sonsuz rahmet ve ikram eden", 258),
        EsmaItem(4, "اَلْمَلِكُ", "el-Melik", "Bütün kâinatın gerçek sahibi ve mutlak hükümdarı", 90),
        EsmaItem(5, "اَلْقُدُّوسُ", "el-Kuddûs", "Her türlü eksiklikten ve kusurdan tamamen münezzeh olan", 170),
        EsmaItem(6, "اَلسَّلَامُ", "es-Selâm", "Her türlü tehlikeden esenliğe çıkaran, barış ve huzur kaynağı", 131),
        EsmaItem(7, "اَلْمُؤْمِنُ", "el-Mü'min", "Gönüllerde iman ışığı yakan, güven ve emniyet veren", 136),
        EsmaItem(8, "اَلْمُهَيْمِنُ", "el-Müheymin", "Bütün varlıkları görüp gözeten, koruyup kontrol altında tutan", 145),
        EsmaItem(9, "اَلْعَزِيزُ", "el-Azîz", "Mutlak güç ve izzet sahibi, asla mağlup edilemeyen", 94),
        EsmaItem(10, "اَلْجَبَّارُ", "el-Cebbâr", "Dilediğini yapan, kırılan kalpleri ve bozulan işleri onaran", 206),
        EsmaItem(11, "اَلْمُتَكَبِّرُ", "el-Mütekebbir", "Büyüklük ve azamet yalnızca kendisine yakışan", 662),
        EsmaItem(12, "اَلْخَالِقُ", "el-Hâlık", "Her şeyi yoktan, eşsiz bir ölçüyle yaratan", 731),
        EsmaItem(13, "اَلْبَارِئُ", "el-Bâri'", "Varlıkları kusursuz ve birbirine uyumlu olarak inşa eden", 213),
        EsmaItem(14, "اَلْمُصَوِّرُ", "el-Musavvir", "Her varlığa en güzel şekil ve sûreti veren", 336),
        EsmaItem(15, "اَلْغَفَّارُ", "el-Gaffâr", "Günahları tekrar tekrar örten ve çokça bağışlayan", 1281),
        EsmaItem(16, "اَلْقَهَّارُ", "el-Kahhâr", "Her şeye galip gelen, zalimlere boyun eğdiren", 306),
        EsmaItem(17, "اَلْوَهَّابُ", "el-Vehhâb", "Karşılıksız olarak bol bol lütuf ve nimet bağışlayan", 14),
        EsmaItem(18, "اَلرَّزَّاقُ", "er-Rezzâk", "Bütün canlıların rızkını kesintisiz yaratan ve ulaştıran", 308),
        EsmaItem(19, "اَلْفَتَّاحُ", "el-Fettâh", "Her türlü kapalı kapıyı ve hayır yolunu açan", 489),
        EsmaItem(20, "اَلْعَلِيمُ", "el-Alîm", "Gizli ve açık her şeyi bütün incelikleriyle bilen", 150),
        EsmaItem(21, "اَلْقَابِضُ", "el-Kâbıd", "Dilediğinde hikmetle daraltan, ruhları kabzeden", 903),
        EsmaItem(22, "اَلْبَاسِطُ", "el-Bâsıt", "Rızkı, gönülleri ve rahmeti genişletip ferahlık veren", 72),
        EsmaItem(23, "اَلْخَافِضُ", "el-Hâfıd", "Kibirli ve zalimleri alçaltan", 1481),
        EsmaItem(24, "اَلرَّافِعُ", "er-Râfi'", "Mü'minleri ve hak edenleri derecelerle yükselten", 351),
        EsmaItem(25, "اَلْمُعِزُّ", "el-Mu'iz", "Dilediğine izzet, şeref ve üstünlük bahşeden", 117),
        EsmaItem(26, "اَلْمُذِلُّ", "el-Müzil", "Dilediğini zillete düşüren", 770),
        EsmaItem(27, "اَلسَّمِيعُ", "es-Semî'", "En gizli fısıltıyı ve her duayı işiten", 180),
        EsmaItem(28, "اَلْبَصِيرُ", "el-Basîr", "Her şeyi en ince ayrıntısına kadar gören", 302),
        EsmaItem(29, "اَلْحَكَمُ", "el-Hakem", "Mutlak hüküm sahibi, hakkı batıldan ayıran", 68),
        EsmaItem(30, "اَلْعَدْلُ", "el-Adl", "Mutlak adalet sahibi, asla zulmetmeyen", 104),
        EsmaItem(31, "اَللَّطِيفُ", "el-Latîf", "En ince işleri bilen, kullarına sezdirmeden lütufta bulunan", 129),
        EsmaItem(32, "اَلْخَبِيرُ", "el-Habîr", "Her şeyin iç yüzünden ve gizli sırlarından haberdar olan", 812),
        EsmaItem(33, "اَلْحَلِيمُ", "el-Halîm", "Cezalandırmada acele etmeyen, yumuşak ve sabırlı olan", 88),
        EsmaItem(34, "اَلْعَظِيمُ", "el-Azîm", "Büyüklüğü ve yüceliği akılların sınırını aşan", 1020),
        EsmaItem(35, "اَلْغَفُورُ", "el-Gafûr", "Bağışlaması ve mağfireti sınırsız olan", 1286),
        EsmaItem(36, "اَلشَّكُورُ", "eş-Şekûr", "Az bir iyiliğe bile kat kat karşılık veren", 526),
        EsmaItem(37, "اَلْعَلِيُّ", "el-Aliyy", "Yücelikte ve şerefte eşsiz olan", 110),
        EsmaItem(38, "اَلْكَبِيرُ", "el-Kebîr", "Kibriyâ ve büyüklükte benzersiz olan", 232),
        EsmaItem(39, "اَلْحَفِيظُ", "el-Hafîz", "Her şeyi koruyup muhafaza eden", 998),
        EsmaItem(40, "اَلْمُقِيتُ", "el-Mukît", "Her canlının gıdasını ve gücünü yaratan", 550),
        EsmaItem(41, "اَلْحَسِيبُ", "el-Hasîb", "Kullarına kâfi gelen ve her şeyin hesabını eksiksiz gören", 80),
        EsmaItem(42, "اَلْجَلِيلُ", "el-Celîl", "Celâl, azamet ve ululuk sahibi", 73),
        EsmaItem(43, "اَلْكَرِيمُ", "el-Kerîm", "İkramı, cömertliği ve lütfu sınırsız olan", 270),
        EsmaItem(44, "اَلرَّقِيبُ", "er-Rakîb", "Bütün varlıkları her an gözetleyen", 312),
        EsmaItem(45, "اَلْمُجِيبُ", "el-Mücîb", "Kendisine açılan elleri ve duaları kabul eden", 55),
        EsmaItem(46, "اَلْوَاسِعُ", "el-Vâsi'", "İlmi, rahmeti ve kudreti her şeyi kuşatan", 137),
        EsmaItem(47, "اَلْحَكِيمُ", "el-Hakîm", "Her işi hikmetli, ölçülü ve yerli yerinde olan", 78),
        EsmaItem(48, "اَلْوَدُودُ", "el-Vedûd", "Kullarını çok seven ve sevilmeye en layık olan", 20),
        EsmaItem(49, "اَلْمَجِيدُ", "el-Mecîd", "Şanı yüce, keremi sonsuz olan", 57),
        EsmaItem(50, "اَلْبَاعِثُ", "el-Bâis", "Ölüleri dirilten ve peygamberler gönderen", 573),
        EsmaItem(51, "اَلشَّهِيدُ", "eş-Şehîd", "Her zaman ve her yerde hazır ve şahit olan", 319),
        EsmaItem(52, "اَلْحَقُّ", "el-Hakk", "Varlığı hiç değişmeden gerçek olan, hakikatin ta kendisi", 108),
        EsmaItem(53, "اَلْوَكِيلُ", "el-Vekîl", "Kendisine tevekkül edenlerin işlerini en güzel şekilde yürüten", 66),
        EsmaItem(54, "اَلْقَوِيُّ", "el-Kaviyy", "Tükenmez güç ve kuvvet sahibi", 116),
        EsmaItem(55, "اَلْمَتِينُ", "el-Metîn", "Sarsılmaz sağlamlık ve kudret sahibi", 500),
        EsmaItem(56, "اَلْوَلِيُّ", "el-Veliyy", "Mü'minlerin gerçek dostu ve yardımcısı", 46),
        EsmaItem(57, "اَلْحَمِيدُ", "el-Hamîd", "Her türlü övgüye ve şükre en layık olan", 62),
        EsmaItem(58, "اَلْمُحْصِي", "el-Muhsî", "Her şeyin sayısını ve detayını eksiksiz bilen", 148),
        EsmaItem(59, "اَلْمُبْدِئُ", "el-Mübdi'", "Varlıkları örneksiz ve ilk olarak yaratan", 56),
        EsmaItem(60, "اَلْمُعِيدُ", "el-Mu'îd", "Yaratılmışları öldükten sonra yeniden dirilten", 124),
        EsmaItem(61, "اَلْمُحْيِي", "el-Muhyî", "Can veren, kalplere imanla hayat bahşeden", 68),
        EsmaItem(62, "اَلْمُمِيتُ", "el-Mümît", "Eceli gelen canlıların ruhunu alan", 490),
        EsmaItem(63, "اَلْحَيُّ", "el-Hayy", "Ezelî ve ebedî diri olan, hayatın tek kaynağı", 18),
        EsmaItem(64, "اَلْقَيُّومُ", "el-Kayyûm", "Kendi kendine var olan ve bütün kâinatı ayakta tutan", 156),
        EsmaItem(65, "اَلْوَاجِدُ", "el-Vâcid", "İstediğini anında bulan, hiçbir şeye muhtaç olmayan", 14),
        EsmaItem(66, "اَلْمَاجِدُ", "el-Mâcid", "Kadri, şanı ve cömertliği pek yüce olan", 48),
        EsmaItem(67, "اَلْوَاحِدُ", "el-Vâhid", "Zâtında, sıfatlarında ve fiillerinde tek olan", 19),
        EsmaItem(68, "اَلصَّمَدُ", "es-Samed", "Her şeyin kendisine muhtaç olduğu, kendisi hiçbir şeye muhtaç olmayan", 134),
        EsmaItem(69, "اَلْقَادِرُ", "el-Kâdir", "Dilediğini dilediği gibi yapmaya gücü yeten", 305),
        EsmaItem(70, "اَلْمُقْتَدِرُ", "el-Muktedir", "Kuvvet ve kudret sahipleri üzerinde mutlak tasarruf eden", 744),
        EsmaItem(71, "اَلْمُقَدِّمُ", "el-Mukaddim", "Hikmetiyle dilediğini öne geçiren", 184),
        EsmaItem(72, "اَلْمُؤَخِّرُ", "el-Muahhir", "Hikmetiyle dilediğini geriye bırakan", 846),
        EsmaItem(73, "اَلْاَوَّلُ", "el-Evvel", "Varlığının başlangıcı olmayan, her şeyden önce var olan", 37),
        EsmaItem(74, "اَلْاٰخِرُ", "el-Âhir", "Varlığının sonu olmayan, her şey fâni olduktan sonra bâkî kalan", 801),
        EsmaItem(75, "اَلظَّاهِرُ", "ez-Zâhir", "Varlığı ve birliği sayısız delillerle apaçık olan", 1106),
        EsmaItem(76, "اَلْبَاطِنُ", "el-Bâtın", "Akılların idrak edemeyeceği derecede yüce ve gizli olan", 62),
        EsmaItem(77, "اَلْوَالِي", "el-Vâlî", "Bütün kâinatı tek başına yöneten", 47),
        EsmaItem(78, "اَلْمُتَعَالِي", "el-Müteâlî", "Her türlü eksiklikten son derece yüce olan", 551),
        EsmaItem(79, "اَلْبَرُّ", "el-Berr", "Kullarına iyiliği ve şefkati pek bol olan", 202),
        EsmaItem(80, "اَلتَّوَّابُ", "et-Tevvâb", "Tövbeleri daima kabul eden ve günahları silen", 409),
        EsmaItem(81, "اَلْمُنْتَقِمُ", "el-Müntakim", "Zalimlere adaletiyle hak ettikleri cezayı veren", 630),
        EsmaItem(82, "اَلْعَفُوُّ", "el-Afüvv", "Günahları tamamen silip affeden", 156),
        EsmaItem(83, "اَلرَّؤُوفُ", "er-Raûf", "Kullarına son derece şefkatli ve merhametli olan", 286),
        EsmaItem(84, "مَالِكُ الْمُلْكِ", "Mâlikü'l-Mülk", "Ebedî mülkün ve egemenliğin tek sahibi", 212),
        EsmaItem(85, "ذُو الْجَلَالِ وَالْاِكْرَامِ", "Zü'l-Celâli ve'l-İkrâm", "Hem azamet ve heybet, hem de sınırsız ikram sahibi", 1100),
        EsmaItem(86, "اَلْمُقْسِطُ", "el-Muksit", "Bütün işlerini denk, dengeli ve tam adaletle yapan", 209),
        EsmaItem(87, "اَلْجَامِعُ", "el-Câmi'", "İstediğini bir araya getiren, kıyamette herkesi toplayan", 114),
        EsmaItem(88, "اَلْغَنِيُّ", "el-Ganî", "Sonsuz zenginlik sahibi, hiçbir şeye ihtiyacı olmayan", 1060),
        EsmaItem(89, "اَلْمُغْنِي", "el-Mugnî", "Dilediğini zengin edip ihtiyaçtan kurtaran", 1100),
        EsmaItem(90, "اَلْمَانِعُ", "el-Mâni'", "Hikmetiyle kötülük ve zararlara engel olan", 161),
        EsmaItem(91, "اَلضَّارُّ", "ed-Dârr", "Hikmeti gereği imtihan ve zarar verebilen", 1001),
        EsmaItem(92, "اَلنَّافِعُ", "en-Nâfi'", "Faydalı olan her şeyi yaratan ve hayır ulaştıran", 201),
        EsmaItem(93, "اَلنُّورُ", "en-Nûr", "Gökleri, yeri ve gönülleri iman nuruyla aydınlatan", 256),
        EsmaItem(94, "اَلْهَادِي", "el-Hâdî", "Doğru yolu gösteren ve hidayete erdiren", 20),
        EsmaItem(95, "اَلْبَدِيعُ", "el-Bedî'", "Örneksiz, hayranlık uyandıran güzellikte yaratan", 86),
        EsmaItem(96, "اَلْبَاقِي", "el-Bâkî", "Varlığının sonu olmayan, ebedî olan", 113),
        EsmaItem(97, "اَلْوَارِثُ", "el-Vâris", "Bütün mülklerin gerçek ve ebedî sahibi", 707),
        EsmaItem(98, "اَلرَّشِيدُ", "er-Reşîd", "Bütün işlerini en doğru hikmetle hedefe ulaştıran", 514),
        EsmaItem(99, "اَلسَّبُورُ", "es-Sabûr", "Çok sabırlı olan, kullarına tövbe için mühlet tanıyan", 298)
    )

    /** Hisnü'l-Müslim — Vakte Göre Akıllı Dualar */
    val hisnulMuslimDuas: List<DuaCardItem> = listOf(
        DuaCardItem(
            id = "sabah_1",
            category = "Sabah Zikirleri",
            title = "Sabah Şükür ve Bereket Duası",
            arabic = "اَللّٰهُمَّ بِكَ اَصْبَحْنَا وَبِكَ اَمْسَيْنَا وَبِكَ نَحْيَا وَبِكَ نَمُوتُ وَاِلَيْكَ النُّشُورُ",
            translit = "Allâhümme bike asbahnâ ve bike emseynâ ve bike nahyâ ve bike nemûtü ve ileyken-nüşûr.",
            meaning = "Allah'ım! Senin yardımınla sabaha eriştik, Seninle akşama ereriz. Seninle yaşar, Seninle ölürüz ve dönüş yalnız Sanadır.",
            source = "Tirmizî, Deavât 13"
        ),
        DuaCardItem(
            id = "sabah_2",
            category = "Sabah Zikirleri",
            title = "Seyyidü'l-İstiğfar (İstiğfarların Efendisi)",
            arabic = "اَللّٰهُمَّ اَنْتَ رَبّ۪ى لَٓا اِلٰهَ اِلَّا اَنْتَ خَلَقْتَن۪ى وَاَنَا عَبْدُكَ وَاَنَا عَلٰى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ اَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ اَبُوءُ لَكَ بِنِعْمَتِكَ عَلَىَّ وَاَبُوءُ بِذَنْب۪ى فَاغْفِرْ ل۪ى فَاِنَّهُ لَا يَغْفِرُ الذُّنُوبَ اِلَّا اَنْتَ",
            translit = "Allâhümme ente rabbî lâ ilâhe illâ ente halaktenî ve ene abdüke ve ene alâ ahdike ve va'dike mesteta'tü, eûzü bike min şerri mâ sana'tü, ebûü leke bini'metike aleyye ve ebûü bizenbî fağfir lî feinnehû lâ yağfiruz-zünûbe illâ ente.",
            meaning = "Allah'ım! Sen benim Rabbimsin, Senden başka ilâh yoktur. Beni Sen yarattın, ben Senin kulunum. İşlediğim kötülüklerden Sana sığınırım; nimetlerini itiraf ediyor, günahımı da kabul ediyorum. Beni bağışla, çünkü günahları ancak Sen bağışlarsın.",
            source = "Buhârî, Deavât 2"
        ),
        DuaCardItem(
            id = "aksam_1",
            category = "Akşam Zikirleri",
            title = "Akşam Korunma ve Eman Duası",
            arabic = "اَمْسَيْنَا وَاَمْسَى الْمُلْكُ لِلّٰهِ وَالْحَمْدُ لِلّٰهِ لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُ",
            translit = "Emseynâ ve emsel mülkü lillâhi velhamdülillâh, lâ ilâhe illallâhü vahdehû lâ şerîke leh. Rabbi es'elüke hayra mâ fî hâzihil leyleti ve eûzü bike min şerrihâ.",
            meaning = "Biz de mülk de Allah'ın olarak akşama eriştik. Rabbim, bu gecenin hayrını Senden diler, şerrinden Sana sığınırım.",
            source = "Müslim, Zikir 74"
        ),
        DuaCardItem(
            id = "aksam_2",
            category = "Akşam Zikirleri",
            title = "Her Türlü Zarardan Korunma (3 Defa)",
            arabic = "بِسْمِ اللّٰهِ الَّذ۪ى لَا يَضُرُّ مَعَ اسْمِه۪ شَىْءٌ فِى الْاَرْضِ وَلَا فِى السَّمَٓاءِ وَهُوَ السَّم۪يعُ الْعَل۪يمُ",
            translit = "Bismillâhillezî lâ yedurru measmihî şey'ün fil ardı ve lâ fis-semâi ve hüves-semîul alîm.",
            meaning = "Adıyla birlikte yerde ve gökte hiçbir şeyin zarar veremeyeceği Allah'ın adıyla! O her şeyi işiten ve bilendir.",
            source = "Ebû Dâvûd, Edeb 110; Tirmizî"
        ),
        DuaCardItem(
            id = "gece_1",
            category = "Yatmadan Önce",
            title = "Uyku ve Huzur Duası",
            arabic = "بِاسْمِكَ اللّٰهُمَّ اَمُوتُ وَاَحْيَا",
            translit = "Bismikellâhümme emûtü ve ahyâ. (Yatmadan önce Âyetel Kürsî, İhlâs, Felak ve Nâs ile Mülk Suresi okunması tavsiye edilir.)",
            meaning = "Allah'ım! Senin adınla ölür (uyur) ve Senin adınla dirilirim (uyanırım).",
            source = "Buhârî, Deavât 7"
        ),
        DuaCardItem(
            id = "cuma_1",
            category = "Cuma Günü",
            title = "Cuma Salavatı ve Kehf Suresi Hatırlatması",
            arabic = "اَللّٰهُمَّ صَلِّ عَلٰى سَيِّدِنَا مُحَمَّدٍ النَّبِىِّ الْاُمِّىِّ وَعَلٰى اٰلِه۪ وَصَحْبِه۪ وَسَلِّمْ",
            translit = "Allâhümme salli alâ seyyidinâ Muhammedin-nebiyyil ümmiyyi ve alâ âlihî ve sahbihî ve sellim. (Cuma günü Kehf Suresi okumak ve bol salavat getirmek büyük fazilettir.)",
            meaning = "Allah'ım, Ümmî Peygamber Efendimiz Muhammed'e, âline ve ashabına salât ve selâm eyle.",
            source = "Ebû Dâvûd, Salât 201"
        ),
        DuaCardItem(
            id = "evden_cikis",
            category = "Günlük Dualar",
            title = "Evden Çıkarken Okunacak Dua",
            arabic = "بِسْمِ اللّٰهِ تَوَكَّلْتُ عَلَى اللّٰهِ لَا حَوْلَ وَلَا قُوَّةَ اِلَّا بِاللّٰهِ",
            translit = "Bismillâhi tevekkeltü alallâh, lâ havle ve lâ kuvvete illâ billâh.",
            meaning = "Allah'ın adıyla çıkıyorum, Allah'a tevekkül ettim. Güç ve kuvvet ancak Allah'ındır.",
            source = "Ebû Dâvûd, Edeb 112"
        ),
        DuaCardItem(
            id = "yemek_sonrasi",
            category = "Günlük Dualar",
            title = "Yemekten Sonra Şükür Duası",
            arabic = "اَلْحَمْدُ لِلّٰهِ الَّذ۪ى اَطْعَمَنَا وَسَقَانَا وَجَعَلَنَا مِنَ الْمُسْلِم۪ينَ",
            translit = "Elhamdülillâhillezî et'amenâ ve sekânâ ve cealenâ minel müslimîn.",
            meaning = "Bizi yediren, içiren ve Müslümanlardan kılan Allah'a hamdolsun.",
            source = "Tirmizî, Deavât 56"
        ),
        DuaCardItem(
            id = "sefer",
            category = "Günlük Dualar",
            title = "Yolculuk (Sefer) Duası",
            arabic = "سُبْحَانَ الَّذ۪ى سَخَّرَ لَنَا هٰذَا وَمَا كُنَّا لَهُ مُقْرِن۪ينَ وَاِنَّٓا اِلٰى رَبِّنَا لَمُنْقَلِبُونَ",
            translit = "Sübhânellezî sehhara lenâ hâzâ ve mâ künnâ lehû mukrinîn ve innâ ilâ rabbinâ lemünkalibûn.",
            meaning = "Bunu bizim hizmetimize veren Allah'ı tenzih ederiz; yoksa bizim buna gücümüz yetmezdi. Şüphesiz biz Rabbimize döneceğiz.",
            source = "Zuhruf 13–14; Müslim, Hac 425"
        ),
        DuaCardItem(
            id = "sifa",
            category = "Günlük Dualar",
            title = "Şifa ve Sıkıntıdan Ferahlama Duası",
            arabic = "اَذْهِبِ الْبَاْسَ رَبَّ النَّاسِ وَاشْفِ اَنْتَ الشَّاف۪ى لَا شِفَٓاءَ اِلَّا شِفَٓاؤُكَ",
            translit = "Ezhibil be'se rabben-nâs, veşfi enteş-şâfî lâ şifâe illâ şifâüke şifâen lâ yüğâdiru sekamâ.",
            meaning = "Ey insanların Rabbi! Hastalığı gider, şifa ver; şifa veren ancak Sensin. Senin şifandan başka şifa yoktur.",
            source = "Buhârî, Tıb 38"
        )
    )

    fun contextualDuaFor(now: LocalTime, dayOfWeek: DayOfWeek): DuaCardItem {
        if (dayOfWeek == DayOfWeek.FRIDAY && now.hour in 9..14) {
            return hisnulMuslimDuas.first { it.id == "cuma_1" }
        }
        return when (now.hour) {
            in 4..10 -> hisnulMuslimDuas.first { it.id == "sabah_1" }
            in 17..20 -> hisnulMuslimDuas.first { it.id == "aksam_1" }
            in 21..23, in 0..3 -> hisnulMuslimDuas.first { it.id == "gece_1" }
            else -> hisnulMuslimDuas.first { it.id == "evden_cikis" }
        }
    }

    /** Pratik İlmihal — 10 Temel İbadet Rehberi */
    val practicalIlmihal: List<IlmihalTopic> = listOf(
        IlmihalTopic(
            id = "abdest",
            title = "Abdestin Farzları ve Sünnetleri",
            summary = "Namazın ve Kur'an tilavetinin anahtarı olan abdestin 4 farzı ve temel adabı.",
            points = listOf(
                "Farzları (4): 1) Yüzü bir kez yıkamak, 2) Elleri dirseklerle beraber yıkamak, 3) Başın dörtte birini meshetmek (Şâfiî'de az bir kısım), 4) Ayakları topuklarla birlikte yıkamak.",
                "Sünnetleri: Niyet etmek, Eûzü-Besmele çekmek, elleri bileklere kadar yıkamak, ağza (mazmaza) ve burna (istinşak) üçer kez su vermek, uzuvları üçer kez yıkamak, kulakları ve enseyi meshetmek.",
                "Abdesti Bozanlar: İdrar/dışkı/yel çıkması, vücuttan kan veya irin akması (Hanefî), ağız dolusu kusmak, yaslanarak veya uzanarak uyumak, bayılmak."
            )
        ),
        IlmihalTopic(
            id = "gusul",
            title = "Gusül (Boy Abdesti)",
            summary = "Hükmen temizlik gerektiren durumlarda tüm bedenin kuru yer kalmadan yıkanması.",
            points = listOf(
                "Farzları (3): 1) Ağza bol su alıp boğaza kadar çalkalamak (mazmaza), 2) Burna genze kadar su çekip temizlemek (istinşak), 3) İğne ucu kadar kuru yer kalmayacak şekilde bütün bedeni yıkamak.",
                "Sünnet Üzere Yapılışı: Niyet ve Besmele ile başlanır, eller ve avret yerleri temizlenir, önce namaz abdesti alınır, sonra üçer kez başa, sağ omuza ve sol omuza su dökülerek bütün vücut ovularak yıkanır."
            )
        ),
        IlmihalTopic(
            id = "teyemmum",
            title = "Teyemmüm",
            summary = "Su bulunmadığında veya suyu kullanmak sağlığa zararlı olduğunda temiz toprakla yapılan temizlik.",
            points = listOf(
                "Farzları (2): 1) Niyet etmek, 2) İki eli temiz toprak veya toprak cinsinden bir yüzeye vurup yüzü meshetmek, tekrar vurup kolları dirseklerle beraber meshetmek.",
                "Abdesti bozan her şey teyemmümü de bozar; ayrıca suyun bulunup kullanılabilir hâle gelmesiyle teyemmüm sona erer."
            )
        ),
        IlmihalTopic(
            id = "namaz_farz",
            title = "Namazın 12 Farzı (Şartlar & Rükünler)",
            summary = "Namaza başlamadan önceki 6 şart ve namazın içindeki 6 rükün.",
            points = listOf(
                "Dışındaki Şartlar (6): 1) Hadesten taharet (abdest/gusül), 2) Necasetten taharet (beden, elbise ve yer temizliği), 3) Setr-i avret, 4) İstikbal-i kıble (Kâbe'ye yönelme), 5) Vakit, 6) Niyet.",
                "İçindeki Rükünler (6): 1) İftitah tekbiri (Allâhü Ekber), 2) Kıyam (ayakta durma), 3) Kıraat (Kur'an okuma), 4) Rükû, 5) Secde, 6) Ka'de-i âhire (son oturuşta Tahiyyat miktarı oturmak)."
            )
        ),
        IlmihalTopic(
            id = "namaz_rekat",
            title = "Beş Vakit Namazın Rekâtları",
            summary = "Günlük 5 vakit namaz ve Vitir namazının sünnet/farz dağılımı.",
            points = listOf(
                "Sabah Namazı (4): 2 rekât Sünnet + 2 rekât Farz.",
                "Öğle Namazı (10): 4 ilk Sünnet + 4 Farz + 2 son Sünnet.",
                "İkindi Namazı (8): 4 Sünnet (gayr-i müekked) + 4 Farz.",
                "Akşam Namazı (5): 3 Farz + 2 Sünnet.",
                "Yatsı Namazı (13): 4 ilk Sünnet + 4 Farz + 2 son Sünnet + 3 Vitir (Vacip)."
            )
        ),
        IlmihalTopic(
            id = "sehiv",
            title = "Sehiv (Yanılma) Secdesi",
            summary = "Namazda bir vacibin unutularak terk edilmesi veya bir farzın geciktirilmesi durumunda telafi secdesi.",
            points = listOf(
                "Nasıl Yapılır? Son oturuşta yalnız Ettehiyyâtü okunup sağ tarafa selam verilir, hemen 'Allâhü Ekber' diyerek peş peşe iki secde yapılır.",
                "Ardından tekrar oturulup Ettehiyyâtü, Salli-Bârik ve Rabbenâ duaları okunarak önce sağa sonra sola selam verilip namaz tamamlanır.",
                "Farzlardan biri terk edilirse sehiv secdesi yetmez; namazın yeniden kılınması gerekir."
            )
        ),
        IlmihalTopic(
            id = "cuma_bayram",
            title = "Cuma, Teravih, Bayram ve Cenaze Namazı",
            summary = "Cemaatle kılınan özel namazların özeti.",
            points = listOf(
                "Cuma Namazı: 4 ilk sünnet + 2 farz (hutbe ve cemaatle) + 4 son sünnet (toplam 10 rekât; dileyen zuhr-i âhir ve vaktin sünnetini de kılar).",
                "Bayram Namazı (2 Rekât): İlk rekâtta Sübhâneke'den sonra 3 zâid tekbir; ikinci rekâtta kıraatten sonra rükûdan önce 3 zâid tekbir alınır.",
                "Cenaze Namazı: Rükû ve secdesi yoktur, ayakta 4 tekbirle kılınır (1. tekbirde Sübhâneke, 2.'de Salli-Bârik, 3.'de Cenaze Duası, 4.'de selam)."
            )
        ),
        IlmihalTopic(
            id = "oruc",
            title = "Oruç ve Sünnet Oruçlar",
            summary = "Ramazan orucunun şartları, orucu bozan durumlar ve faziletli nafile oruçlar.",
            points = listOf(
                "Oruç, imsak vaktinden akşam ezanına (güneş batımına) kadar niyetli olarak yeme, içme ve cinsel ilişkiden uzak durmaktır.",
                "Unutarak yemek-içmek orucu bozmaz; hatırlayınca hemen bırakılıp oruca devam edilir.",
                "Faziletli Nafile Oruçlar: Şevval'de 6 gün, Pazartesi–Perşembe günleri, her Hicrî ayın 13-14-15. günleri (Eyyâm-ı Bîd), Arefe ve Aşûre günleri."
            )
        ),
        IlmihalTopic(
            id = "zekat",
            title = "Zekât ve Fıtır Sadakası (Fitre)",
            summary = "Mali ibadetlerin temel ölçüleri ve nisap miktarı.",
            points = listOf(
                "Nisap Miktarı: Temel ihtiyaçlar ve borçlar dışında 80,18 gram altın (veya karşılığı nakit/ticaret malı) üzerinden 1 kamerî yıl geçince %2,5 (kırkta bir) zekât farz olur.",
                "Fitre (Fıtır Sadakası): Ramazan bayramına kavuşan ve nisap miktarı mala sahip her Müslümanın kendisi ve bakmakla yükümlü olduğu kişiler adına bayram namazından önce vermesi vaciptir."
            )
        ),
        IlmihalTopic(
            id = "kerahat",
            title = "Kerahat Vakitleri (Namaz Kılınmayan 3 Vakit)",
            summary = "Güneşin konumu gereği namaz kılmanın mekruh olduğu üç zaman dilimi.",
            points = listOf(
                "1) Güneşin doğmasından itibaren yaklaşık 45 dakika (İşrak vaktine kadar).",
                "2) Güneşin tam tepede olduğu zeval vakti (Öğle ezanından yaklaşık 30–45 dakika öncesi).",
                "3) Güneşin batmasına yaklaşık 45 dakika kala (yalnız o günün ikindi namazının farzı kılınabilir)."
            )
        )
    )

    /** Aylık İmsakiye: seçilen tarih ayının tüm günlerini hesaplar */
    fun monthlyImsakiye(
        year: Int,
        month: Int,
        lat: Double,
        lng: Double,
        zoneId: java.time.ZoneId,
        method: CalculationMethod,
        asrSchool: AsrSchool
    ): List<DailyPrayerSchedule> {
        val first = LocalDate.of(year, month, 1)
        val daysInMonth = first.lengthOfMonth()
        return (1..daysInMonth).map { day ->
            PrayerCalculator.calculateOffline(
                date = LocalDate.of(year, month, day),
                lat = lat,
                lng = lng,
                zoneId = zoneId,
                method = method,
                asrSchool = asrSchool
            )
        }
    }

    /** Hicri ay/güne göre Ramazan & Sünnet Oruç (Pazartesi-Perşembe / Eyyâm-ı Bîd) bilgisi */
    fun evaluateSunnahFast(date: LocalDate): SunnahFastStatus {
        val hijri = runCatching { HijrahDate.from(date) }.getOrNull()
        val hMonth = hijri?.get(ChronoField.MONTH_OF_YEAR) ?: 1
        val hDay = hijri?.get(ChronoField.DAY_OF_MONTH) ?: 1
        val isRamadan = hMonth == 9
        val isEyyamBid = hDay in 13..15 && !isRamadan
        val isMonThu = (date.dayOfWeek == DayOfWeek.MONDAY || date.dayOfWeek == DayOfWeek.THURSDAY) && !isRamadan

        val todayLabel = when {
            isRamadan -> "Ramazan-ı Şerif • $hDay. Gün (Oruç)"
            isEyyamBid -> "Eyyâm-ı Bîd (Hicri $hDay. Gün) — Sünnet Oruç"
            isMonThu -> "${if (date.dayOfWeek == DayOfWeek.MONDAY) "Pazartesi" else "Perşembe"} — Sünnet Oruç Günü"
            else -> null
        }

        // Yaklaşan Eyyâm-ı Bîd veya Pazartesi/Perşembe hesapla
        val nextText = if (isRamadan) {
            "Hayırlı Ramazanlar • Sahur ve İftar vakitleri aşağıda"
        } else {
            var d = date.plusDays(1)
            var found = "Pazartesi & Perşembe sünnet orucu"
            for (i in 1..15) {
                val h = runCatching { HijrahDate.from(d) }.getOrNull()
                val hd = h?.get(ChronoField.DAY_OF_MONTH) ?: 0
                if (hd == 13) {
                    found = "Yaklaşan Eyyâm-ı Bîd: ${PrayerCalculator.formatGregorianTr(d)} (3 gün)"
                    break
                }
                if (d.dayOfWeek == DayOfWeek.MONDAY || d.dayOfWeek == DayOfWeek.THURSDAY) {
                    found = "Sonraki sünnet oruç: ${PrayerCalculator.formatGregorianTr(d)}"
                    break
                }
                d = d.plusDays(1)
            }
            found
        }

        return SunnahFastStatus(
            isRamadan = isRamadan,
            hijriMonth = hMonth,
            hijriDay = hDay,
            todayLabel = todayLabel,
            nextRecommendedText = nextText
        )
    }
}
