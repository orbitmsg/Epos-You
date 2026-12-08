package ru.eposyou.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration

private val URL_REGEX = Regex("""https?://[^\s\)\]>\"']+""")

fun buildLinkifiedText(
    raw: String,
    linkColor: Color
): AnnotatedString = buildAnnotatedString {
    var lastIndex = 0
    for (match in URL_REGEX.findAll(raw)) {
        val start = match.range.first
        val end = match.range.last + 1
        if (start > lastIndex) {
            append(raw.substring(lastIndex, start))
        }
        val url = match.value
        pushLink(
            LinkAnnotation.Url(
                url = url,
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline
                    )
                )
            )
        )
        append(url)
        pop()
        lastIndex = end
    }
    if (lastIndex < raw.length) {
        append(raw.substring(lastIndex))
    }
}
