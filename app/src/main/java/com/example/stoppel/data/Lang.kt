package com.example.stoppel.data

import java.util.Locale

enum class Language(val label: String) { SYSTEM("System"), DE("Deutsch"), EN("English") }

object Lang {
    @Volatile var current: Language = Language.DE

    val locale: Locale get() = if (current == Language.EN) Locale.ENGLISH else Locale.GERMANY

    fun table(language: Language): Map<String, String>? = if (language == Language.EN) English else null

    fun resolve(choice: Language, system: String): Language = if (choice != Language.SYSTEM) choice else if (system == "de") Language.DE else Language.EN

    private val slot = Regex("\\{(\\d)(:l)?\\}")

    fun fill(text: String, args: Array<out Any?>): String = if (args.isEmpty()) text else slot.replace(text) { m ->
        val value = args.getOrNull(m.groupValues[1].toInt()).toString()
        if (m.groupValues[2].isEmpty()) value else value.replaceFirstChar { it.lowercase() }
    }
}

fun tr(text: String, vararg args: Any?): String = Lang.fill(Lang.table(Lang.current)?.get(text) ?: text, args)
