package com.koanoto.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Queries Android's local on-device spellchecker (zero network calls) with a tight timeout
 * to catch everyday dictionary typos before falling back to relaxed directory queries.
 */
object LocalSpellChecker {

    suspend fun suggestCorrection(context: Context, query: String): String? {
        val trimmed = query.trim()
        if (trimmed.length < 3 || trimmed.length > 60) return null
        return withTimeoutOrNull(450L) {
            suspendCancellableCoroutine { cont ->
                val mainHandler = Handler(Looper.getMainLooper())
                mainHandler.post {
                    val tsm = context.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
                    if (tsm == null) {
                        if (cont.isActive) cont.resume(null)
                        return@post
                    }
                    var session: SpellCheckerSession? = null
                    val listener = object : SpellCheckerSession.SpellCheckerSessionListener {
                        override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                            if (cont.isActive) cont.resume(null)
                            runCatching { session?.close() }
                        }

                        override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
                            val corrected = buildCorrectedSentence(trimmed, results)
                            runCatching { session?.close() }
                            if (cont.isActive) {
                                cont.resume(
                                    corrected?.takeIf { !it.equals(trimmed, ignoreCase = true) }
                                )
                            }
                        }
                    }
                    try {
                        session = tsm.newSpellCheckerSession(null, Locale.getDefault(), listener, true)
                        if (session == null) {
                            if (cont.isActive) cont.resume(null)
                            return@post
                        }
                        cont.invokeOnCancellation { runCatching { session?.close() } }
                        session.getSentenceSuggestions(arrayOf(TextInfo(trimmed)), 3)
                    } catch (_: Throwable) {
                        runCatching { session?.close() }
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    private fun buildCorrectedSentence(
        original: String,
        results: Array<out SentenceSuggestionsInfo>?,
    ): String? {
        val info = results?.firstOrNull() ?: return null
        val sb = StringBuilder(original)
        // Apply replacements from end to start so offsets stay valid
        val replacements = mutableListOf<Triple<Int, Int, String>>()
        for (i in 0 until info.suggestionsCount) {
            val sInfo = info.getSuggestionsInfoAt(i) ?: continue
            val attrs = sInfo.suggestionsAttributes
            val looksTypo = (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0
            if (!looksTypo || sInfo.suggestionsCount <= 0) continue
            val best = sInfo.getSuggestionAt(0)?.trim().orEmpty()
            if (best.isBlank()) continue
            val start = info.getOffsetAt(i)
            val len = info.getLengthAt(i)
            if (start >= 0 && len > 0 && start + len <= original.length) {
                replacements.add(Triple(start, start + len, best))
            }
        }
        if (replacements.isEmpty()) return null
        replacements.sortedByDescending { it.first }.forEach { (start, end, word) ->
            sb.replace(start, end, word)
        }
        return sb.toString().trim()
    }
}
