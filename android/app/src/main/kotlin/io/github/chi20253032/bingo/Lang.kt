package io.github.chi20253032.bingo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.chi20253032.bingo.core.Pattern
import io.github.chi20253032.bingo.data.Language
import java.util.Locale

/** UI language. Compose state, so every [tr] in a composable updates as soon as the setting changes. */
object Lang {
    var en by mutableStateOf(false); private set
    fun apply(l: Language) { en = when (l) { Language.JA -> false; Language.EN -> true; Language.AUTO -> Locale.getDefault().language != "ja" } }
}

fun tr(ja: String, en: String): String = if (Lang.en) en else ja
val Pattern.label: String get() = tr(ja, en)
