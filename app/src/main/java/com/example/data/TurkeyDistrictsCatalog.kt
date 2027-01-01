package com.example.data

/**
 * Complete offline directory of all 973 official districts (ilçeler) across all 81 Turkish provinces
 * (plate codes 01–81), including all Istanbul districts where Diyanet prayer times vary across
 * longitude (e.g. Silivri/Çatalca vs Şile/Tuzla by 3–4 minutes).
 */
object TurkeyDistrictsCatalog {

    val districtsByPlate: Map<Int, List<String>> = mapOf(
        1 to listOf("Aladağ", "Ceyhan", "Çukurova", "Feke", "İmamoğlu", "Karaisalı", "Karataş", "Kozan", "Pozantı", "Saimbeyli", "Sarıçam", "Seyhan", "Tufanbeyli", "Yumurtalık", "Yüreğir"),
        2 to listOf("Merkez", "Besni", "Çelikhan", "Gerger", "Gölbaşı", "Kahta", "Samsat", "Sincik", "Tut"),
        3 to listOf("Merkez", "Başmakçı", "Bayat", "Bolvadin", "Çay", "Çobanlar", "Dazkırı", "Dinar", "Emirdağ", "Evciler", "Hocalar", "İhsaniye", "İscehisar", "Kızılören", "Sandıklı", "Sinanpaşa", "Sultandağı", "Şuhut"),
        4 to listOf("Merkez", "Diyadin", "Doğubayazıt", "Eleşkirt", "Hamur", "Patnos", "Taşlıçay", "Tutak"),
        5 to listOf("Merkez", "Göynücek", "Gümüşhacıköy", "Hamamözü", "Merzifon", "Suluova", "Taşova"),
        6 to listOf("Akyurt", "Altındağ", "Ayaş", "Bala", "Beypazarı", "Çamlıdere", "Çankaya", "Çubuk", "Elmadağ", "Etimesgut", "Evren", "Gölbaşı", "Güdül", "Haymana", "Kahramankazan", "Kalecik", "Keçiören", "Kızılcahamam", "Mamak", "Nallıhan", "Polatlı", "Pursaklar", "Sincan", "Şereflikoçhisar", "Yenimahalle"),
        7 to listOf("Akseki", "Aksu", "Alanya", "Demre", "Döşemealtı", "Elmalı", "Finike", "Gazipaşa", "Gündoğmuş", "İbradı", "Kaş", "Kemer", "Kepez", "Konyaaltı", "Korkuteli", "Kumluca", "Manavgat", "Muratpaşa", "Serik"),
        8 to listOf("Merkez", "Ardanuç", "Arhavi", "Borçka", "Hopa", "Kemalpaşa", "Murgul", "Şavşat", "Yusufeli"),
        9 to listOf("Bozdoğan", "Buharkent", "Çine", "Didim", "Efeler", "Germencik", "İncirliova", "Karacasu", "Karpuzlu", "Koçarlı", "Köşk", "Kuşadası", "Kuyucak", "Nazilli", "Söke", "Sultanhisar", "Yenipazar"),
        10 to listOf("Altıeylül", "Ayvalık", "Balya", "Bandırma", "Bigadiç", "Burhaniye", "Dursunbey", "Edremit", "Erdek", "Gömeç", "Gönen", "Havran", "İvrindi", "Karesi", "Kepsut", "Manyas", "Marmara", "Savaştepe", "Sındırgı", "Susurluk"),
        11 to listOf("Merkez", "Bozüyük", "Gölpazarı", "İnhisar", "Osmaneli", "Pazaryeri", "Söğüt", "Yenipazar"),
        12 to listOf("Merkez", "Adaklı", "Genç", "Karlıova", "Kiğı", "Solhan", "Yayladere", "Yedisu"),
        13 to listOf("Merkez", "Adilcevaz", "Ahlat", "Güroymak", "Hizan", "Mutki", "Tatvan"),
        14 to listOf("Merkez", "Dörtdivan", "Gerede", "Göynük", "Kıbrıscık", "Mengen", "Mudurnu", "Seben", "Yeniçağa"),
        15 to listOf("Merkez", "Ağlasun", "Altınyayla", "Bucak", "Çavdır", "Çeltikçi", "Gölhisar", "Karamanlı", "Kemer", "Tefenni", "Yeşilova"),
        16 to listOf("Büyükorhan", "Gemlik", "Gürsu", "Harmancık", "İnegöl", "İznik", "Karacabey", "Keles", "Kestel", "Mudanya", "Mustafakemalpaşa", "Nilüfer", "Orhaneli", "Orhangazi", "Osmangazi", "Yenişehir", "Yıldırım"),
        17 to listOf("Merkez", "Ayvacık", "Bayramiç", "Biga", "Bozcaada", "Çan", "Eceabat", "Ezine", "Gelibolu", "Gökçeada", "Lapseki", "Yenice"),
        18 to listOf("Merkez", "Atkaracalar", "Bayramören", "Çerkeş", "Eldivan", "Ilgaz", "Kızılırmak", "Korgun", "Kurşunlu", "Orta", "Şabanözü", "Yapraklı"),
        19 to listOf("Merkez", "Alaca", "Bayat", "Boğazkale", "Dodurga", "İskilip", "Kargı", "Laçin", "Mecitözü", "Oğuzlar", "Ortaköy", "Osmancık", "Sungurlu", "Uğurludağ"),
        20 to listOf("Acıpayam", "Babadağ", "Baklan", "Bekilli", "Beyağaç", "Bozkurt", "Buldan", "Çal", "Çameli", "Çardak", "Çivril", "Güney", "Honaz", "Kale", "Merkezefendi", "Pamukkale", "Sarayköy", "Serinhisar", "Tavas"),
        21 to listOf("Bağlar", "Bismil", "Çermik", "Çınar", "Çüngüş", "Dicle", "Eğil", "Ergani", "Hani", "Hazro", "Kayapınar", "Kocaköy", "Kulp", "Lice", "Silvan", "Sur", "Yenişehir"),
        22 to listOf("Merkez", "Enez", "Havsa", "İpsala", "Keşan", "Lalapaşa", "Meriç", "Süloğlu", "Uzunköprü"),
        23 to listOf("Merkez", "Ağın", "Alacakaya", "Arıcak", "Baskil", "Karakoçan", "Keban", "Kovancılar", "Maden", "Palu", "Sivrice"),
        24 to listOf("Merkez", "Çayırlı", "İliç", "Kemah", "Kemaliye", "Otlukbeli", "Refahiye", "Tercan", "Üzümlü"),
        25 to listOf("Aşkale", "Aziziye", "Çat", "Hınıs", "Horasan", "İspir", "Karaçoban", "Karayazı", "Köprüköy", "Narman", "Oltu", "Olur", "Palandöken", "Pasinler", "Pazaryolu", "Şenkaya", "Tekman", "Tortum", "Uzundere", "Yakutiye"),
        26 to listOf("Alpu", "Beylikova", "Çifteler", "Günyüzü", "Han", "İnönü", "Mahmudiye", "Mihalgazi", "Mihalıççık", "Odunpazarı", "Sarıcakaya", "Seyitgazi", "Sivrihisar", "Tepebaşı"),
        27 to listOf("Araban", "İslahiye", "Karkamış", "Nizip", "Nurdağı", "Oğuzeli", "Şahinbey", "Şehitkamil", "Yavuzeli"),
        28 to listOf("Merkez", "Alucra", "Bulancak", "Çamoluk", "Çanakçı", "Dereli", "Doğankent", "Espiye", "Eynesil", "Görele", "Güce", "Keşap", "Piraziz", "Şebinkarahisar", "Tirebolu", "Yağlıdere"),
        29 to listOf("Merkez", "Kelkit", "Köse", "Kürtün", "Şiran", "Torul"),
        30 to listOf("Merkez", "Çukurca", "Derecik", "Şemdinli", "Yüksekova"),
        31 to listOf("Altınözü", "Antakya", "Arsuz", "Belen", "Defne", "Dörtyol", "Erzin", "Hassa", "İskenderun", "Kırıkhan", "Kumlu", "Payas", "Reyhanlı", "Samandağ", "Yayladağı"),
        32 to listOf("Merkez", "Aksu", "Atabey", "Eğirdir", "Gelendost", "Gönen", "Keçiborlu", "Senirkent", "Sütçüler", "Şarkikaraağaç", "Uluborlu", "Yalvaç", "Yenişarbademli"),
        33 to listOf("Akdeniz", "Anamur", "Aydıncık", "Bozyazı", "Çamlıyayla", "Erdemli", "Gülnar", "Mezitli", "Mut", "Silifke", "Tarsus", "Toroslar", "Yenişehir"),
        // İstanbul: Diyanet'te ilçeler arası boylam farkından dolayı vakitler 3-4 dk değiştiği için tüm 39 ilçe dahil
        34 to listOf("Adalar", "Arnavutköy", "Ataşehir", "Avcılar", "Bağcılar", "Bahçelievler", "Bakırköy", "Başakşehir", "Bayrampaşa", "Beşiktaş", "Beykoz", "Beylikdüzü", "Beyoğlu", "Büyükçekmece", "Çatalca", "Çekmeköy", "Esenler", "Esenyurt", "Eyüpsultan", "Fatih", "Gaziosmanpaşa", "Güngören", "Kadıköy", "Kağıthane", "Kartal", "Küçükçekmece", "Maltepe", "Pendik", "Sancaktepe", "Sarıyer", "Silivri", "Sultanbeyli", "Sultangazi", "Şile", "Şişli", "Tuzla", "Ümraniye", "Üsküdar", "Zeytinburnu"),
        35 to listOf("Aliağa", "Balçova", "Bayındır", "Bayraklı", "Bergama", "Beydağ", "Bornova", "Buca", "Çeşme", "Çiğli", "Dikili", "Foça", "Gaziemir", "Güzelbahçe", "Karabağlar", "Karaburun", "Karşıyaka", "Kemalpaşa", "Kınık", "Kiraz", "Konak", "Menderes", "Menemen", "Narlıdere", "Ödemiş", "Seferihisar", "Selçuk", "Tire", "Torbalı", "Urla"),
        36 to listOf("Merkez", "Akyaka", "Arpaçay", "Digor", "Kağızman", "Sarıkamış", "Selim", "Susuz"),
        37 to listOf("Merkez", "Abana", "Ağlı", "Araç", "Azdavay", "Bozkurt", "Cide", "Çatalzeytin", "Daday", "Devrekani", "Doğanyurt", "Hanönü", "İhsangazi", "İnebolu", "Küre", "Pınarbaşı", "Seydiler", "Şenpazar", "Taşköprü", "Tosya"),
        38 to listOf("Akkışla", "Bünyan", "Develi", "Felahiye", "Hacılar", "İncesu", "Kocasinan", "Melikgazi", "Özvatan", "Pınarbaşı", "Sarıoğlan", "Sarız", "Talas", "Tomarza", "Yahyalı", "Yeşilhisar"),
        39 to listOf("Merkez", "Babaeski", "Demirköy", "Kofçaz", "Lüleburgaz", "Pehlivanköy", "Pınarhisar", "Vize"),
        40 to listOf("Merkez", "Akçakent", "Akpınar", "Boztepe", "Çiçekdağı", "Kaman", "Mucur"),
        41 to listOf("Başiskele", "Çayırova", "Darıca", "Derince", "Dilovası", "Gebze", "Gölcük", "İzmit", "Kandıra", "Karamürsel", "Kartepe", "Körfez"),
        42 to listOf("Ahırlı", "Akören", "Akşehir", "Altınekin", "Beyşehir", "Bozkır", "Cihanbeyli", "Çeltik", "Çumra", "Derbent", "Derebucak", "Doğanhisar", "Emirgazi", "Ereğli", "Güneysınır", "Hadim", "Halkapınar", "Hüyük", "Ilgın", "Kadınhanı", "Karapınar", "Karatay", "Kulu", "Meram", "Sarayönü", "Selçuklu", "Seydişehir", "Taşkent", "Tuzlukçu", "Yalıhüyük", "Yunak"),
        43 to listOf("Merkez", "Altıntaş", "Aslanapa", "Çavdarhisar", "Domaniç", "Dumlupınar", "Emet", "Gediz", "Hisarcık", "Pazarlar", "Simav", "Şaphane", "Tavşanlı"),
        44 to listOf("Akçadağ", "Arapgir", "Arguvan", "Battalgazi", "Darende", "Doğanşehir", "Doğanyol", "Hekimhan", "Kale", "Kuluncak", "Pütürge", "Yazıhan", "Yeşilyurt"),
        45 to listOf("Ahmetli", "Akhisar", "Alaşehir", "Demirci", "Gölmarmara", "Gördes", "Kırkağaç", "Köprübaşı", "Kula", "Salihli", "Sarıgöl", "Saruhanlı", "Selendi", "Soma", "Şehzadeler", "Turgutlu", "Yunusemre"),
        46 to listOf("Afşin", "Andırın", "Çağlayancerit", "Dulkadiroğlu", "Ekinözü", "Elbistan", "Göksun", "Nurhak", "Onikişubat", "Pazarcık", "Türkoğlu"),
        47 to listOf("Artuklu", "Dargeçit", "Derik", "Kızıltepe", "Mazıdağı", "Midyat", "Nusaybin", "Ömerli", "Savur", "Yeşilli"),
        48 to listOf("Bodrum", "Dalaman", "Datça", "Fethiye", "Kavaklıdere", "Köyceğiz", "Marmaris", "Menteşe", "Milas", "Ortaca", "Seydikemer", "Ula", "Yatağan"),
        49 to listOf("Merkez", "Bulanık", "Hasköy", "Korkut", "Malazgirt", "Varto"),
        50 to listOf("Merkez", "Acıgöl", "Avanos", "Derinkuyu", "Gülşehir", "Hacıbektaş", "Kozaklı", "Ürgüp"),
        51 to listOf("Merkez", "Altunhisar", "Bor", "Çamardı", "Çiftlik", "Ulukışla"),
        52 to listOf("Akkuş", "Altınordu", "Aybastı", "Çamaş", "Çatalpınar", "Çaybaşı", "Fatsa", "Gölköy", "Gülyalı", "Gürgentepe", "İkizce", "Kabadüz", "Kabataş", "Korgan", "Kumru", "Mesudiye", "Perşembe", "Ulubey", "Ünye"),
        53 to listOf("Merkez", "Ardeşen", "Çamlıhemşin", "Çayeli", "Derepazarı", "Fındıklı", "Güneysu", "Hemşin", "İkizdere", "İyidere", "Kalkandere", "Pazar"),
        54 to listOf("Adapazarı", "Akyazı", "Arifiye", "Erenler", "Ferizli", "Geyve", "Hendek", "Karapürçek", "Karasu", "Kaynarca", "Kocaali", "Pamukova", "Sapanca", "Serdivan", "Söğütlü", "Taraklı"),
        55 to listOf("19 Mayıs", "Alaçam", "Asarcık", "Atakum", "Ayvacık", "Bafra", "Canik", "Çarşamba", "Havza", "İlkadım", "Kavak", "Ladik", "Salıpazarı", "Tekkeköy", "Terme", "Vezirköprü", "Yakakent"),
        56 to listOf("Merkez", "Baykan", "Eruh", "Kurtalan", "Pervari", "Şirvan", "Tillo"),
        57 to listOf("Merkez", "Ayancık", "Boyabat", "Dikmen", "Durağan", "Erfelek", "Gerze", "Saraydüzü", "Türkeli"),
        58 to listOf("Merkez", "Akıncılar", "Altınyayla", "Divriği", "Doğanşar", "Gemerek", "Gölova", "Gürün", "Hafik", "İmranlı", "Kangal", "Koyulhisar", "Suşehri", "Şarkışla", "Ulaş", "Yıldızeli", "Zara"),
        59 to listOf("Çerkezköy", "Çorlu", "Ergene", "Hayrabolu", "Kapaklı", "Malkara", "Marmaraereğlisi", "Muratlı", "Saray", "Süleymanpaşa", "Şarköy"),
        60 to listOf("Merkez", "Almus", "Artova", "Başçiftlik", "Erbaa", "Niksar", "Pazar", "Reşadiye", "Sulusaray", "Turhal", "Yeşilyurt", "Zile"),
        61 to listOf("Akçaabat", "Araklı", "Arsin", "Beşikdüzü", "Çarşıbaşı", "Çaykara", "Dernekpazarı", "Düzköy", "Hayrat", "Köprübaşı", "Maçka", "Of", "Ortahisar", "Sürmene", "Şalpazarı", "Tonya", "Vakfıkebir", "Yomra"),
        62 to listOf("Merkez", "Çemişgezek", "Hozat", "Mazgirt", "Nazımiye", "Ovacık", "Pertek", "Pülümür"),
        63 to listOf("Akçakale", "Birecik", "Bozova", "Ceylanpınar", "Eyyübiye", "Halfeti", "Haliliye", "Harran", "Hilvan", "Karaköprü", "Siverek", "Suruç", "Viranşehir"),
        64 to listOf("Merkez", "Banaz", "Eşme", "Karahallı", "Sivaslı", "Ulubey"),
        65 to listOf("Bahçesaray", "Başkale", "Çaldıran", "Çatak", "Edremit", "Erciş", "Gevaş", "Gürpınar", "İpekyolu", "Muradiye", "Özalp", "Saray", "Tuşba"),
        66 to listOf("Merkez", "Akdağmadeni", "Aydıncık", "Boğazlıyan", "Çandır", "Çayıralan", "Çekerek", "Kadışehri", "Saraykent", "Sarıkaya", "Sorgun", "Şefaatli", "Yenifakılı", "Yerköy"),
        67 to listOf("Merkez", "Alaplı", "Çaycuma", "Devrek", "Ereğli", "Gökçebey", "Kilimli", "Kozlu"),
        68 to listOf("Merkez", "Ağaçören", "Eskil", "Gülağaç", "Güzelyurt", "Ortaköy", "Sarıyahşi", "Sultanhanı"),
        69 to listOf("Merkez", "Aydıntepe", "Demirözü"),
        70 to listOf("Merkez", "Ayrancı", "Başyayla", "Ermenek", "Kazımkarabekir", "Sarıveliler"),
        71 to listOf("Merkez", "Bahşılı", "Balışeyh", "Çelebi", "Delice", "Karakeçili", "Keskin", "Sulakyurt", "Yahşihan"),
        72 to listOf("Merkez", "Beşiri", "Gercüş", "Hasankeyf", "Kozluk", "Sason"),
        73 to listOf("Merkez", "Beytüşşebap", "Cizre", "Güçlükonak", "İdil", "Silopi", "Uludere"),
        74 to listOf("Merkez", "Amasra", "Kurucaşile", "Ulus"),
        75 to listOf("Merkez", "Çıldır", "Damal", "Göle", "Hanak", "Posof"),
        76 to listOf("Merkez", "Aralık", "Karakoyunlu", "Tuzluca"),
        77 to listOf("Merkez", "Altınova", "Armutlu", "Çınarcık", "Çiftlikköy", "Termal"),
        78 to listOf("Merkez", "Eflani", "Eskipazar", "Ovacık", "Safranbolu", "Yenice"),
        79 to listOf("Merkez", "Elbeyli", "Musabeyli", "Polateli"),
        80 to listOf("Merkez", "Bahçe", "Düziçi", "Hasanbeyli", "Kadirli", "Sumbas", "Toprakkale"),
        81 to listOf("Merkez", "Akçakoca", "Cumayeri", "Çilimli", "Gölyaka", "Gümüşova", "Kaynaşlı", "Yığılca")
    )

    /**
     * Exact set of Turkey's 30 metropolitan provinces (Büyükşehir).
     * These provinces do NOT have a "Merkez" district and must NEVER display their own
     * province name (e.g. "İstanbul", "Ankara", "İzmir") as a district row.
     * The remaining 51 provinces ALWAYS have "Merkez" pinned at index 0.
     */
    val metropolitanPlateCodes: Set<Int> = setOf(
        1, 6, 7, 9, 10, 16, 20, 21, 25, 26,
        27, 31, 33, 34, 35, 38, 41, 42, 44, 45,
        46, 47, 48, 52, 54, 55, 59, 61, 63, 65
    )

    fun isMetropolitanProvince(plateCode: Int): Boolean = plateCode in metropolitanPlateCodes

    /**
     * Returns true when a raw Diyanet/API district name represents the province itself
     * (e.g. "YOZGAT" in Yozgat, "İSTANBUL" in İstanbul, "AFYON" in Afyonkarahisar, "İÇEL" in Mersin).
     */
    fun isProvinceCenterAlias(rawDistrictNorm: String, province: com.example.model.TurkishCity): Boolean {
        val provNorm = TurkishSearchMatcher.normalize(province.province)
        if (rawDistrictNorm == provNorm || rawDistrictNorm == "merkez" || rawDistrictNorm == "$provNorm merkez") {
            return true
        }
        return when (province.plateCode) {
            3 -> rawDistrictNorm == "afyon"
            27 -> rawDistrictNorm == "antep"
            33 -> rawDistrictNorm == "icel"
            46 -> rawDistrictNorm == "maras"
            63 -> rawDistrictNorm == "urfa"
            else -> false
        }
    }

    /**
     * Normalizes a district display name for a given province:
     * - Non-metropolitan province center alias (e.g. "Yozgat" in Yozgat) -> "Merkez"
     * - Official district spelling match -> canonical spelling from the 973-district catalog
     */
    fun canonicalizeDistrictName(rawDistrict: String, province: com.example.model.TurkishCity): String? {
        val norm = TurkishSearchMatcher.normalize(rawDistrict)
            .removeSuffix(" ilcesi")
            .removeSuffix(" belediyesi")
            .trim()
        if (norm.isBlank()) return null

        if (isProvinceCenterAlias(norm, province)) {
            return if (isMetropolitanProvince(province.plateCode)) null else "Merkez"
        }

        val officialList = districtsByPlate[province.plateCode].orEmpty()
        officialList.firstOrNull { TurkishSearchMatcher.normalize(it) == norm }?.let { return it }
        officialList.firstOrNull { official ->
            districtAliases(official).any { alias -> alias == norm }
        }?.let { return it }
        return TurkeyCitiesData.formatTurkishTitleCase(rawDistrict)
    }

    /**
     * Builds the canonical, deduplicated, properly Turkish-sorted district list for any of the 81 provinces:
     * - Non-metropolitan provinces (51): "Merkez" is ALWAYS pinned at index 0 (never repeats the province name),
     *   followed by all other official districts in Turkish alphabetical order.
     * - Metropolitan provinces (30): province-named pseudo-entries from Diyanet (e.g. "İstanbul", "Ankara")
     *   are NEVER shown in the list; their Diyanet ilceId is retained internally as the fallback ilceId
     *   for inner districts that share the metropolitan prayer-time schedule.
     */
    fun normalizeDistrictsForProvince(
        province: com.example.model.TurkishCity,
        diyanetEntries: List<Pair<String, String>>, // Pair(ilceId, rawName)
        sehirId: String?
    ): List<com.example.model.DistrictOption> {
        val isMetro = isMetropolitanProvince(province.plateCode)
        val officialNames = districtsByPlate[province.plateCode] ?: listOf("Merkez")
        val enrichedProvince = province.copy(diyanetSehirId = sehirId ?: province.diyanetSehirId)

        var provinceCenterIlceId: String? = null
        val diyanetByNorm = LinkedHashMap<String, String>()

        for ((ilceId, rawName) in diyanetEntries) {
            if (ilceId.isBlank()) continue
            val norm = TurkishSearchMatcher.normalize(rawName)
            if (norm.isBlank()) continue
            if (isProvinceCenterAlias(norm, province)) {
                if (provinceCenterIlceId == null) {
                    provinceCenterIlceId = ilceId
                }
            } else {
                diyanetByNorm.putIfAbsent(norm, ilceId)
            }
        }

        val fallbackIlceId = provinceCenterIlceId ?: province.diyanetIlceId

        val sortedNames = officialNames.sortedWith { a, b ->
            val aMerkez = !isMetro && a.equals("Merkez", ignoreCase = true)
            val bMerkez = !isMetro && b.equals("Merkez", ignoreCase = true)
            when {
                aMerkez && !bMerkez -> -1
                !aMerkez && bMerkez -> 1
                else -> TurkishSearchMatcher.turkishCollator.compare(a, b)
            }
        }

        return sortedNames.map { officialName ->
            val normOfficial = TurkishSearchMatcher.normalize(officialName)
            val resolvedIlceId = when {
                !isMetro && normOfficial == "merkez" -> fallbackIlceId
                else -> {
                    diyanetByNorm[normOfficial]
                        ?: districtAliases(officialName).firstNotNullOfOrNull { alias -> diyanetByNorm[alias] }
                        ?: diyanetByNorm.entries.firstOrNull { (k, _) ->
                            k.length >= 4 && (k == normOfficial || k.replace(" ", "") == normOfficial.replace(" ", ""))
                        }?.value
                        ?: if (diyanetEntries.isNotEmpty()) fallbackIlceId else null
                }
            }
            com.example.model.DistrictOption(
                ilceId = resolvedIlceId,
                sehirId = sehirId ?: province.diyanetSehirId,
                name = officialName,
                province = enrichedProvince
            )
        }
    }

    private fun districtAliases(officialName: String): List<String> {
        return when (TurkishSearchMatcher.normalize(officialName)) {
            "eyupsultan" -> listOf("eyup", "eyup sultan")
            "kahramankazan" -> listOf("kazan")
            "19 mayis" -> listOf("ondokuzmayis", "ondokuz mayis", "19mayis")
            "mustafakemalpasa" -> listOf("m.kemalpasa", "mustafa kemalpasa", "m kemalpasa")
            "merkezefendi" -> listOf("merkez efendi")
            "onikisubat" -> listOf("oniki subat")
            "tillo" -> listOf("aydinlar")
            "sultanhani" -> listOf("sultan hani")
            "marmaraereglisi" -> listOf("marmara ereglisi")
            "kizilcahamam" -> listOf("kizilca hamam")
            "sereflikochisar" -> listOf("serefli kochisar")
            else -> emptyList()
        }
    }

    data class OfflineDistrictMatch(
        val plateCode: Int,
        val provinceName: String,
        val districtName: String
    )

    fun searchAllDistrictsOffline(query: String, limit: Int = 25): List<OfflineDistrictMatch> {
        val norm = TurkishSearchMatcher.normalize(query)
        if (norm.length < 2) return emptyList()
        val scored = mutableListOf<Pair<OfflineDistrictMatch, Int>>()
        for (province in TurkeyCitiesData.provinces81) {
            val districts = districtsByPlate[province.plateCode].orEmpty()
            for (d in districts) {
                if (d.equals("Merkez", ignoreCase = true) && !norm.contains("merkez")) {
                    // Only surface "Merkez" if the query explicitly includes merkez or matches the province + merkez
                    continue
                }
                val score = TurkishSearchMatcher.matchScore(
                    query = query,
                    primaryName = d,
                    secondaryContext = province.province
                )
                if (score > 0) {
                    scored.add(
                        OfflineDistrictMatch(
                            plateCode = province.plateCode,
                            provinceName = province.province,
                            districtName = d
                        ) to score
                    )
                }
            }
        }
        return scored
            .sortedWith(
                compareByDescending<Pair<OfflineDistrictMatch, Int>> { it.second }
                    .thenBy { it.first.districtName.length }
            )
            .take(limit)
            .map { it.first }
    }
}
