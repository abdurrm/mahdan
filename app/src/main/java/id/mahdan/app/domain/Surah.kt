package id.mahdan.app.domain

data class Surah(val number: Int, val name: String, val ayahCount: Int)

/** Nama dan jumlah ayat menurut hitungan Kufah (riwayat Hafs), total 6236 ayat. */
object SurahIndex {
    private const val DATA =
        "Al-Fatihah:7,Al-Baqarah:286,Ali 'Imran:200,An-Nisa':176,Al-Ma'idah:120,Al-An'am:165," +
            "Al-A'raf:206,Al-Anfal:75,At-Taubah:129,Yunus:109,Hud:123,Yusuf:111,Ar-Ra'd:43," +
            "Ibrahim:52,Al-Hijr:99,An-Nahl:128,Al-Isra':111,Al-Kahf:110,Maryam:98,Taha:135," +
            "Al-Anbiya':112,Al-Hajj:78,Al-Mu'minun:118,An-Nur:64,Al-Furqan:77,Asy-Syu'ara':227," +
            "An-Naml:93,Al-Qasas:88,Al-'Ankabut:69,Ar-Rum:60,Luqman:34,As-Sajdah:30,Al-Ahzab:73," +
            "Saba':54,Fatir:45,Yasin:83,As-Saffat:182,Sad:88,Az-Zumar:75,Gafir:85,Fussilat:54," +
            "Asy-Syura:53,Az-Zukhruf:89,Ad-Dukhan:59,Al-Jasiyah:37,Al-Ahqaf:35,Muhammad:38," +
            "Al-Fath:29,Al-Hujurat:18,Qaf:45,Az-Zariyat:60,At-Tur:49,An-Najm:62,Al-Qamar:55," +
            "Ar-Rahman:78,Al-Waqi'ah:96,Al-Hadid:29,Al-Mujadalah:22,Al-Hasyr:24,Al-Mumtahanah:13," +
            "As-Saff:14,Al-Jumu'ah:11,Al-Munafiqun:11,At-Tagabun:18,At-Talaq:12,At-Tahrim:12," +
            "Al-Mulk:30,Al-Qalam:52,Al-Haqqah:52,Al-Ma'arij:44,Nuh:28,Al-Jinn:28,Al-Muzzammil:20," +
            "Al-Muddassir:56,Al-Qiyamah:40,Al-Insan:31,Al-Mursalat:50,An-Naba':40,An-Nazi'at:46," +
            "'Abasa:42,At-Takwir:29,Al-Infitar:19,Al-Mutaffifin:36,Al-Insyiqaq:25,Al-Buruj:22," +
            "At-Tariq:17,Al-A'la:19,Al-Gasyiyah:26,Al-Fajr:30,Al-Balad:20,Asy-Syams:15,Al-Lail:21," +
            "Ad-Duha:11,Asy-Syarh:8,At-Tin:8,Al-'Alaq:19,Al-Qadr:5,Al-Bayyinah:8,Az-Zalzalah:8," +
            "Al-'Adiyat:11,Al-Qari'ah:11,At-Takasur:8,Al-'Asr:3,Al-Humazah:9,Al-Fil:5,Quraisy:4," +
            "Al-Ma'un:7,Al-Kausar:3,Al-Kafirun:6,An-Nasr:3,Al-Lahab:5,Al-Ikhlas:4,Al-Falaq:5,An-Nas:6"

    val all: List<Surah> = DATA.split(',').mapIndexed { index, entry ->
        val (name, count) = entry.split(':')
        Surah(index + 1, name, count.toInt())
    }

    operator fun get(number: Int): Surah? = all.getOrNull(number - 1)

    fun search(query: String): List<Surah> {
        val q = query.simplified()
        if (q.isEmpty()) return all
        return all.filter { it.number.toString() == q || it.name.simplified().contains(q) }
    }

    private fun String.simplified() = lowercase().filter { it.isLetterOrDigit() }
}

/** Penanda setoran. Semua bagiannya opsional: santri boleh menyetor tanpa nama surat. */
data class Passage(val surah: Int? = null, val ayahFrom: Int? = null, val ayahTo: Int? = null) {
    val label: String?
        get() {
            val name = surah?.let { SurahIndex[it] }?.name ?: return null
            return when {
                ayahFrom == null -> name
                ayahTo == null || ayahTo == ayahFrom -> "$name ayat $ayahFrom"
                else -> "$name ayat $ayahFrom–$ayahTo"
            }
        }

    /** Pesan kesalahan untuk ditampilkan, atau null bila sah. */
    fun validate(): String? {
        if (surah == null) return if (ayahFrom != null || ayahTo != null) "Pilih surat dulu" else null
        val count = SurahIndex[surah]?.ayahCount ?: return "Surat tidak dikenal"
        val name = SurahIndex[surah]!!.name
        return when {
            ayahFrom == null && ayahTo != null -> "Isi ayat awal"
            ayahFrom != null && ayahFrom !in 1..count -> "$name hanya $count ayat"
            ayahTo != null && ayahTo !in 1..count -> "$name hanya $count ayat"
            ayahFrom != null && ayahTo != null && ayahTo < ayahFrom -> "Ayat akhir mendahului ayat awal"
            else -> null
        }
    }
}
