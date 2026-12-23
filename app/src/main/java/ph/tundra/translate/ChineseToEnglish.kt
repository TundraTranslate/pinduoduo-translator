package ph.tundra.translate

import android.util.LruCache
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

/** On-device Chinese to English translator with a small cache. */
object ChineseToEnglish {
    private val translator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.CHINESE)
                .setTargetLanguage(TranslateLanguage.ENGLISH)
                .build()
        )
    }
    private val cache = LruCache<String, String>(3000)

    fun download(): Task<Void> =
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())

    fun cached(text: String): String? = TextRules.known(text) ?: cache.get(text)

    fun translate(text: String): Task<String> =
        translator.translate(text).addOnSuccessListener { cache.put(text, it) }
}
