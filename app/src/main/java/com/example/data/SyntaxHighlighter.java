package com.example.data;

import android.content.Context;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import androidx.core.content.ContextCompat;

import com.example.R;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, fast regex-based syntax highlighter for the built-in code viewer.
 * Caps highlighting work to keep large files silky smooth.
 */
public final class SyntaxHighlighter {

    private static final int MAX_HIGHLIGHT_CHARS = 120_000;

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d+(?:\\.\\d+)?[fFlLdD]?\\b|0x[0-9a-fA-F]+");
    private static final Pattern STRING_PATTERN = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'");
    private static final Pattern COMMENT_C_PATTERN = Pattern.compile("//.*|/\\*[\\s\\S]*?\\*/", Pattern.MULTILINE);
    private static final Pattern COMMENT_HASH_PATTERN = Pattern.compile("#.*", Pattern.MULTILINE);
    private static final Pattern COMMENT_XML_PATTERN = Pattern.compile("<!--[\\s\\S]*?-->");
    private static final Pattern ANNOTATION_PATTERN = Pattern.compile("@[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern XML_TAG_PATTERN = Pattern.compile("</?[A-Za-z0-9_.:-]+|/?>");
    private static final Pattern JSON_KEY_PATTERN = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"(?=\\s*:)");

    private static final Pattern C_KEYWORDS = Pattern.compile(
            "\\b(abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|"
                    + "default|do|double|else|enum|extends|final|finally|float|for|fun|goto|"
                    + "if|implements|import|in|instanceof|int|interface|is|let|long|native|new|"
                    + "null|object|override|package|private|protected|public|return|short|static|"
                    + "strictfp|super|switch|synchronized|this|throw|throws|transient|true|false|"
                    + "try|typeof|val|var|void|volatile|when|while|async|await|def|function|export|"
                    + "from|struct|typedef|union|nullptr|bool|auto|namespace|using|template)\\b");

    private static final Pattern PY_KEYWORDS = Pattern.compile(
            "\\b(and|as|assert|async|await|break|class|continue|def|del|elif|else|except|"
                    + "False|finally|for|from|global|if|import|in|is|lambda|None|nonlocal|not|"
                    + "or|pass|raise|return|True|try|while|with|yield)\\b");

    private static final Pattern SQL_KEYWORDS = Pattern.compile(
            "(?i)\\b(SELECT|FROM|WHERE|INSERT|INTO|VALUES|UPDATE|SET|DELETE|CREATE|TABLE|"
                    + "DROP|ALTER|JOIN|LEFT|RIGHT|INNER|OUTER|ON|GROUP|BY|ORDER|ASC|DESC|LIMIT|"
                    + "AND|OR|NOT|NULL|PRIMARY|KEY|AS|DISTINCT|COUNT|INDEX|VIEW)\\b");

    private SyntaxHighlighter() {}

    public static CharSequence highlight(Context context, String code, String fileName) {
        if (code == null || code.isEmpty()) return "";
        if (code.length() > MAX_HIGHLIGHT_CHARS) {
            return code;
        }
        String ext = FileCategory.getExtension(fileName).toLowerCase(Locale.US);
        SpannableString span = new SpannableString(code);

        int kwColor = ContextCompat.getColor(context, R.color.syntax_keyword);
        int strColor = ContextCompat.getColor(context, R.color.syntax_string);
        int cmtColor = ContextCompat.getColor(context, R.color.syntax_comment);
        int numColor = ContextCompat.getColor(context, R.color.syntax_number);
        int annColor = ContextCompat.getColor(context, R.color.syntax_annotation);
        int tagColor = ContextCompat.getColor(context, R.color.syntax_tag);
        int typeColor = ContextCompat.getColor(context, R.color.syntax_type);

        if (ext.equals("txt") || ext.equals("log") || ext.equals("csv") || ext.equals("tsv")) {
            return code;
        }

        if (ext.equals("xml") || ext.equals("html") || ext.equals("htm") || ext.equals("svg")) {
            apply(span, XML_TAG_PATTERN, tagColor);
            apply(span, STRING_PATTERN, strColor);
            apply(span, COMMENT_XML_PATTERN, cmtColor);
            return span;
        }

        if (ext.equals("json")) {
            apply(span, NUMBER_PATTERN, numColor);
            apply(span, STRING_PATTERN, strColor);
            apply(span, JSON_KEY_PATTERN, tagColor);
            apply(span, Pattern.compile("\\b(true|false|null)\\b"), kwColor);
            return span;
        }

        if (ext.equals("py") || ext.equals("sh") || ext.equals("bash") || ext.equals("zsh")
                || ext.equals("yaml") || ext.equals("yml") || ext.equals("toml")
                || ext.equals("properties") || ext.equals("ini") || ext.equals("env")) {
            apply(span, NUMBER_PATTERN, numColor);
            if (ext.equals("py")) {
                apply(span, PY_KEYWORDS, kwColor);
            } else {
                apply(span, C_KEYWORDS, kwColor);
            }
            apply(span, ANNOTATION_PATTERN, annColor);
            apply(span, STRING_PATTERN, strColor);
            apply(span, COMMENT_HASH_PATTERN, cmtColor);
            return span;
        }

        if (ext.equals("sql")) {
            apply(span, NUMBER_PATTERN, numColor);
            apply(span, SQL_KEYWORDS, kwColor);
            apply(span, STRING_PATTERN, strColor);
            apply(span, Pattern.compile("--.*|/\\*[\\s\\S]*?\\*/", Pattern.MULTILINE), cmtColor);
            return span;
        }

        if (ext.equals("md") || ext.equals("markdown")) {
            apply(span, Pattern.compile("^#{1,6}\\s.*$", Pattern.MULTILINE), tagColor);
            apply(span, Pattern.compile("`[^`]+`"), typeColor);
            apply(span, Pattern.compile("\\*\\*[^*]+\\*\\*"), kwColor);
            return span;
        }

        // General C-family (Java, Kotlin, JS/TS, C/C++, C#, Go, Rust, Swift, Dart, Gradle, CSS)
        apply(span, NUMBER_PATTERN, numColor);
        apply(span, C_KEYWORDS, kwColor);
        apply(span, ANNOTATION_PATTERN, annColor);
        apply(span, STRING_PATTERN, strColor);
        apply(span, COMMENT_C_PATTERN, cmtColor);
        return span;
    }

    private static void apply(SpannableString span, Pattern pattern, int color) {
        Matcher matcher = pattern.matcher(span);
        while (matcher.find()) {
            span.setSpan(new ForegroundColorSpan(color),
                    matcher.start(), matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
}
