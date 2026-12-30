package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalNovaColors
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val number: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
}

@Composable
fun NovaMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onCodeCopied: () -> Unit = {},
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val novaColors = LocalNovaColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotated(block.text, primary, secondary),
                        style = style,
                        color = textColor,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotated(block.text, primary, secondary),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = primary,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = buildInlineAnnotated(block.text, primary, secondary),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = primary,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = buildInlineAnnotated(block.text, primary, secondary),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(secondary.copy(alpha = 0.12f))
                            .padding(vertical = 8.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(secondary),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotated(block.text, primary, secondary),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor.copy(alpha = 0.92f),
                        )
                    }
                }

                is MarkdownBlock.Code -> {
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        background = novaColors.codeBackground,
                        headerBackground = novaColors.codeHeader,
                        borderColor = novaColors.codeBorder,
                        onCopied = onCodeCopied,
                    )
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    background: Color,
    headerBackground: Color,
    borderColor: Color,
    onCopied: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val highlighted = remember(code, language) { highlightCode(code) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = background,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBackground)
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 0.8.sp,
                    ),
                    color = Color(0xFF93C5FD),
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                        onCopied()
                    },
                    modifier = Modifier.testTag("copy_code_button"),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Copied code" else "Copy code",
                        tint = if (copied) Color(0xFF34D399) else Color(0xFFCBD5E1),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        lineHeight = 20.sp,
                        fontSize = 12.5.sp,
                    ),
                )
            }
        }
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()
        when {
            trimmed.startsWith("```") -> {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(MarkdownBlock.Code(lang, codeLines.joinToString("\n")))
            }

            trimmed.isEmpty() -> Unit

            trimmed.startsWith("### ") -> blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            trimmed.startsWith("## ") -> blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            trimmed.startsWith("# ") -> blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            trimmed.startsWith("> ") -> blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                blocks.add(MarkdownBlock.Bullet(trimmed.drop(2).trim()))
            }

            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val dot = trimmed.indexOf('.')
                val number = trimmed.substring(0, dot)
                val body = trimmed.substring(dot + 1).trim()
                blocks.add(MarkdownBlock.Numbered(number, body))
            }

            else -> blocks.add(MarkdownBlock.Paragraph(rawLine))
        }
        i++
    }
    return blocks
}

private fun buildInlineAnnotated(
    text: String,
    primaryColor: Color,
    secondaryColor: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                            color = primaryColor,
                            background = primaryColor.copy(alpha = 0.14f),
                        ),
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1 && end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = secondaryColor.copy(alpha = 0.95f))) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when",
    "for", "while", "import", "package", "data", "sealed", "override", "suspend", "true",
    "false", "null", "def", "function", "const", "let", "async", "await", "try", "catch",
    "print", "println", "private", "public", "internal", "enum", "struct", "export", "from",
)

private fun highlightCode(code: String): AnnotatedString = buildAnnotatedString {
    val defaultColor = Color(0xFFE2E8F0)
    val keywordColor = Color(0xFFC084FC)
    val stringColor = Color(0xFF6EE7B7)
    val commentColor = Color(0xFF64748B)
    val numberColor = Color(0xFF7DD3FC)
    val typeColor = Color(0xFFFDE68A)

    val lines = code.lines()
    lines.forEachIndexed { lineIndex, line ->
        val commentIdx = findCommentStart(line)
        val codePart = if (commentIdx >= 0) line.substring(0, commentIdx) else line
        val commentPart = if (commentIdx >= 0) line.substring(commentIdx) else ""

        var i = 0
        while (i < codePart.length) {
            val c = codePart[i]
            when {
                c == '"' || c == '\'' -> {
                    val quote = c
                    var end = i + 1
                    while (end < codePart.length) {
                        if (codePart[end] == '\\' && end + 1 < codePart.length) {
                            end += 2
                        } else if (codePart[end] == quote) {
                            end++
                            break
                        } else {
                            end++
                        }
                    }
                    withStyle(SpanStyle(color = stringColor)) {
                        append(codePart.substring(i, end))
                    }
                    i = end
                }

                c.isDigit() -> {
                    var end = i + 1
                    while (end < codePart.length && (codePart[end].isDigit() || codePart[end] == '.')) {
                        end++
                    }
                    withStyle(SpanStyle(color = numberColor)) {
                        append(codePart.substring(i, end))
                    }
                    i = end
                }

                c.isLetter() || c == '_' -> {
                    var end = i + 1
                    while (end < codePart.length && (codePart[end].isLetterOrDigit() || codePart[end] == '_')) {
                        end++
                    }
                    val word = codePart.substring(i, end)
                    val color = when {
                        word in CODE_KEYWORDS -> keywordColor
                        word.first().isUpperCase() -> typeColor
                        else -> defaultColor
                    }
                    withStyle(SpanStyle(color = color)) {
                        append(word)
                    }
                    i = end
                }

                else -> {
                    withStyle(SpanStyle(color = defaultColor)) {
                        append(c)
                    }
                    i++
                }
            }
        }

        if (commentPart.isNotEmpty()) {
            withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
                append(commentPart)
            }
        }
        if (lineIndex < lines.lastIndex) append("\n")
    }
}

private fun findCommentStart(line: String): Int {
    var inDouble = false
    var inSingle = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '\\' && (inDouble || inSingle) -> i++
            c == '"' && !inSingle -> inDouble = !inDouble
            c == '\'' && !inDouble -> inSingle = !inSingle
            !inDouble && !inSingle && c == '/' && i + 1 < line.length && line[i + 1] == '/' -> return i
            !inDouble && !inSingle && c == '#' -> return i
        }
        i++
    }
    return -1
}
