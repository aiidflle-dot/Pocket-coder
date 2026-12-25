package com.pocketcoder.app.domain

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/**
 * Lightweight regex-based syntax highlighter designed for smooth scrolling
 * on budget and mid-range Android smartphones without WebView overhead.
 */
object CodeHighlighter {

    data class SyntaxColors(
        val keyword: Color,
        val string: Color,
        val comment: Color,
        val number: Color,
        val annotationOrKey: Color
    )

    private val commonKeywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "enum", "data", "sealed",
        "override", "private", "public", "protected", "internal", "suspend", "return",
        "if", "else", "when", "for", "while", "do", "try", "catch", "finally", "throw",
        "import", "package", "true", "false", "null", "this", "super", "in", "is", "as",
        "def", "lambda", "from", "elif", "except", "with", "yield", "async", "await",
        "None", "True", "False", "and", "or", "not", "pass", "break", "continue",
        "function", "const", "let", "export", "default", "new", "typeof", "void",
        "switch", "case", "extends", "implements", "static", "final", "abstract",
        "struct", "fn", "pub", "impl", "match", "mut", "use", "mod", "where", "type",
        "int", "long", "float", "double", "boolean", "bool", "string", "String", "Int"
    )

    private val tokenRegex = Regex(
        pattern = """(//[^\n]*|#[^\n]*|/\*[\s\S]*?\*/)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')|(@[A-Za-z_]\w*)|(\b\d+(?:\.\d+)?\b)|(\b[A-Za-z_]\w*\b)"""
    )

    private val jsonKeyRegex = Regex(""""(?:\\.|[^"\\])*"\s*:""")

    fun highlight(code: String, fileExtension: String, colors: SyntaxColors): AnnotatedString {
        // Skip highlighting extremely large buffers to keep typing latency instant on phones.
        if (code.length > 35_000) {
            return AnnotatedString(code)
        }
        val ext = fileExtension.lowercase()
        val hashCommentLang = ext in setOf("py", "sh", "bash", "yml", "yaml", "toml", "rb", "r", "properties")
        val isJson = ext == "json"

        return buildAnnotatedString {
            append(code)
            if (isJson) {
                jsonKeyRegex.findAll(code).forEach { match ->
                    addStyle(
                        style = SpanStyle(color = colors.annotationOrKey),
                        start = match.range.first,
                        end = match.range.last // exclude ':'
                    )
                }
            }
            tokenRegex.findAll(code).forEach { match ->
                val comment = match.groups[1]
                val string = match.groups[2]
                val annotation = match.groups[3]
                val number = match.groups[4]
                val ident = match.groups[5]

                when {
                    comment != null -> {
                        val isHash = comment.value.startsWith("#")
                        if (!isHash || hashCommentLang) {
                            addStyle(
                                SpanStyle(color = colors.comment),
                                comment.range.first,
                                comment.range.last + 1
                            )
                        }
                    }
                    string != null -> {
                        addStyle(
                            SpanStyle(color = colors.string),
                            string.range.first,
                            string.range.last + 1
                        )
                    }
                    annotation != null -> {
                        addStyle(
                            SpanStyle(color = colors.annotationOrKey),
                            annotation.range.first,
                            annotation.range.last + 1
                        )
                    }
                    number != null -> {
                        addStyle(
                            SpanStyle(color = colors.number),
                            number.range.first,
                            number.range.last + 1
                        )
                    }
                    ident != null && !isJson && ident.value in commonKeywords -> {
                        addStyle(
                            SpanStyle(color = colors.keyword),
                            ident.range.first,
                            ident.range.last + 1
                        )
                    }
                }
            }
        }
    }
}
