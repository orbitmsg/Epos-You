package ru.eposyou.app.util

object FioFormatter {
    fun format(lastName: String?, firstName: String?, middleName: String?): String {
        val last = lastName?.trim().orEmpty()
        val first = firstName?.trim().orEmpty()
        val middle = middleName?.trim().orEmpty()

        val parts = buildList {
            if (last.isNotEmpty()) add(last)
            if (first.isNotEmpty()) add(first)
            if (middle.isNotEmpty()) add("${middle.first().uppercaseChar()}.")
        }
        return parts.joinToString(" ")
    }

    fun formatFromFullName(fullName: String?): String {
        val tokens = fullName
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        return when {
            tokens.isEmpty() -> ""
            tokens.size == 1 -> tokens[0]
            tokens.size == 2 -> "${tokens[0]} ${tokens[1]}"
            else -> "${tokens[0]} ${tokens[1]} ${tokens[2].first().uppercaseChar()}."
        }
    }
}
