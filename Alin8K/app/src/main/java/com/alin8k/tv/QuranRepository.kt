package com.alin8k.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class QuranSurah(val number: Int, val name: String, val englishName: String, val ayahCount: Int)
data class QuranAyah(val number: Int, val text: String)
data class QuranStudyAyah(val number: Int, val arabic: String, val tafsir: String, val translation: String)

object QuranRepository {
    private suspend fun request(url: String): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 20000
            setRequestProperty("User-Agent", "ALIN8K/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("تعذر الاتصال بمصدر القرآن")
            JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    suspend fun surahs(): List<QuranSurah> {
        val array = request("https://api.alquran.cloud/v1/surah").optJSONArray("data")
            ?: throw IllegalStateException("قائمة السور غير متاحة")
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(QuranSurah(
                    item.optInt("number"),
                    item.optString("name"),
                    item.optString("englishName"),
                    item.optInt("numberOfAyahs")
                ))
            }
        }
    }

    suspend fun ayahs(surah: Int): List<QuranAyah> {
        val data = request("https://api.alquran.cloud/v1/surah/$surah/quran-uthmani").optJSONObject("data")
            ?: throw IllegalStateException("نص السورة غير متاح")
        val array = data.optJSONArray("ayahs") ?: throw IllegalStateException("الآيات غير متاحة")
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(QuranAyah(item.optInt("numberInSurah"), item.optString("text")))
            }
        }
    }

    suspend fun prayerTimes(city: String): List<Pair<String, String>> {
        val encoded = URLEncoder.encode(city, "UTF-8")
        val data = request("https://api.aladhan.com/v1/timingsByCity?city=$encoded&country=Algeria&method=3")
            .optJSONObject("data")?.optJSONObject("timings")
            ?: throw IllegalStateException("مواقيت الصلاة غير متاحة")
        return listOf("الفجر" to "Fajr", "الشروق" to "Sunrise", "الظهر" to "Dhuhr", "العصر" to "Asr", "المغرب" to "Maghrib", "العشاء" to "Isha")
            .map { (label, key) -> label to data.optString(key) }
    }

    suspend fun tafsirAndTranslation(surah: Int): List<QuranStudyAyah> {
        val data = request("https://api.alquran.cloud/v1/surah/$surah/editions/quran-uthmani,ar.muyassar,fr.hamidullah")
            .optJSONArray("data") ?: throw IllegalStateException("التفسير والترجمة غير متاحين حالياً")
        if (data.length() < 3) throw IllegalStateException("لم تصل بيانات الآيات كاملة")
        val arabicArray = data.optJSONObject(0)?.optJSONArray("ayahs")
            ?: throw IllegalStateException("نص الآيات غير متاح")
        val tafsirArray = data.optJSONObject(1)?.optJSONArray("ayahs")
            ?: throw IllegalStateException("التفسير غير متاح")
        val translationArray = data.optJSONObject(2)?.optJSONArray("ayahs")
            ?: throw IllegalStateException("الترجمة غير متاحة")
        val count = minOf(arabicArray.length(), tafsirArray.length(), translationArray.length())
        return buildList {
            for (i in 0 until count) {
                val arabic = arabicArray.optJSONObject(i) ?: continue
                val tafsir = tafsirArray.optJSONObject(i) ?: continue
                val translation = translationArray.optJSONObject(i) ?: continue
                add(QuranStudyAyah(
                    arabic.optInt("numberInSurah"),
                    arabic.optString("text"),
                    tafsir.optString("text"),
                    translation.optString("text")
                ))
            }
        }
    }

    fun audioUrl(surah: Int) = "https://cdn.islamic.network/quran/audio-surah/128/ar.alafasy/$surah.mp3"
}
