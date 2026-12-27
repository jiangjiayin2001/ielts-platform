package com.ielts.platform.business.writing.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure text-analysis helpers used by {@link RuleBasedWritingReviewer}. Every method is
 * deterministic and free of clock, randomness or persistence so the report of the same input is
 * always identical.
 */
public final class WritingTextAnalyzer {

    private static final Pattern WORD_TOKEN = Pattern.compile("[A-Za-z]+(?:'[A-Za-z]+)?");
    private static final Pattern SENTENCE_BREAK = Pattern.compile("(?<=[.!?])\\s+|\\R+");
    private static final Pattern PARAGRAPH_BREAK = Pattern.compile("\\R+");

    private static final List<String> CONNECTORS = List.of(
            "however", "therefore", "moreover", "in addition", "whereas", "although",
            "for instance", "as a result", "on the other hand", "firstly", "secondly",
            "finally", "furthermore", "in conclusion", "to sum up", "for example",
            "such as", "nevertheless", "consequently", "in contrast", "besides",
            "meanwhile", "thus", "hence", "in fact", "accordingly");

    private static final Set<String> STOPWORDS = Set.of(
            "the", "and", "for", "that", "with", "this", "from", "they", "have", "been",
            "were", "will", "would", "there", "their", "them", "then", "than", "which",
            "what", "when", "where", "while", "also", "into", "more", "most", "some",
            "such", "only", "over", "very", "much", "many", "these", "those", "about",
            "because", "could", "should", "does", "did", "not", "are", "was", "has",
            "had", "but", "can", "may", "might", "must", "shall", "you", "your", "our",
            "his", "her", "its", "who", "whom", "whose", "how", "why", "all", "any",
            "each", "both", "few", "other", "same", "too", "one", "two", "three", "yet",
            "being", "here", "once");

    private static final List<Pattern> TASK1_DATA_PATTERNS = List.of(
            Pattern.compile("\\bincreas(?:e|es|ed|ing)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bdecreas(?:e|es|ed|ing)\\b|\\bdeclin(?:e|es|ed|ing)\\b"
                    + "|\\bdrop(?:s|ped|ping)?\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:rise|rises|rising|rose|risen)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:fall|falls|falling|fell|fallen)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:remain|remains|remained|remaining)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bhighest\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\blowest\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\brespectively\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bwhereas\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bapproximately\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:per\\s*cent|percent)\\b|%", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bcompared\\s+(?:with|to)\\b", Pattern.CASE_INSENSITIVE));

    private static final Pattern TASK2_STANCE = Pattern.compile(
            "\\b(?:i\\s+believe|in\\s+my\\s+view|this\\s+essay\\s+argues"
                    + "|i\\s+think|in\\s+my\\s+opinion)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TASK2_EXAMPLE = Pattern.compile(
            "\\b(?:for\\s+example|for\\s+instance|such\\s+as)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TASK2_CONCESSION = Pattern.compile(
            "\\b(?:although|while|despite|even\\s+though|though)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TASK2_CONCLUSION = Pattern.compile(
            "\\b(?:in\\s+conclusion|to\\s+sum\\s+up|in\\s+summary|overall)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern INTRO_MARKER = Pattern.compile(
            "\\b(?:nowadays|these\\s+days|currently|recently|it\\s+is\\s+often\\s+argued"
                    + "|some\\s+people\\s+(?:believe|think)|this\\s+essay\\s+(?:will\\s+)?"
                    + "(?:argue|discuss)|in\\s+my\\s+view|i\\s+believe)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONCLUSION_MARKER = TASK2_CONCLUSION;

    private static final List<ErrorRule> ERROR_RULES = List.of(
            new ErrorRule("ALOT", "“alot” 应分开写成 “a lot”",
                    Pattern.compile("\\balot\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("PEOPLES", "“peoples” 一般改为 “people”",
                    Pattern.compile("\\bpeoples\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("INFORMATIONS", "“informations” 是不可数名词，改为 “information”",
                    Pattern.compile("\\binformations\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("ADVICES", "“advices” 是不可数名词，改为 “advice”",
                    Pattern.compile("\\badvices\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("DISCUSS_ABOUT", "“discuss about” 应去掉 about，直接用 discuss",
                    Pattern.compile("\\bdiscuss\\s+about\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("MORE_BETTER", "“more better” 应改为 “better”",
                    Pattern.compile("\\bmore\\s+better\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("MOST_EASIEST", "“most easiest” 应改为 “easiest”",
                    Pattern.compile("\\bmost\\s+easiest\\b", Pattern.CASE_INSENSITIVE)),
            new ErrorRule("CONSECUTIVE_SPACES", "句中有连续空格，建议只保留一个空格",
                    Pattern.compile("\\S[ ]{2,}\\S")),
            new ErrorRule("PERIOD_CAPITALIZATION", "句号后的第一个字母应大写",
                    Pattern.compile("\\.\\s+[a-z]")),
            new ErrorRule("LOWERCASE_I", "单独作主语的 “i” 应大写为 “I”",
                    Pattern.compile("(?<![A-Za-z])i(?=\\s)")));

    private WritingTextAnalyzer() {
    }

    /** One detected problem with the original excerpt and the sentence it came from. */
    public record TextIssue(String code, String message, String evidence, String sentence) {
    }

    /** A content word repeated more than the allowed number of times. */
    public record RepeatedWord(String word, int count) {
    }

    private record ErrorRule(String code, String message, Pattern pattern) {
    }

    /** Whitespace-separated word count, identical to the front-end essay counter. */
    public static int countWords(String text) {
        if (text == null) {
            return 0;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
    }

    /** Non-blank lines/paragraphs separated by one or more line breaks. */
    public static int countParagraphs(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String paragraph : PARAGRAPH_BREAK.split(text.trim())) {
            if (!paragraph.isBlank()) {
                count++;
            }
        }
        return count;
    }

    /** Splits the essay into trimmed, non-empty sentences at punctuation or line breaks. */
    public static List<String> splitSentences(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> sentences = new ArrayList<>();
        for (String part : SENTENCE_BREAK.split(text.trim())) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                sentences.add(trimmed);
            }
        }
        return sentences;
    }

    /** Total occurrences of the built-in connector list (case-insensitive). */
    public static int countConnectors(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String connector : CONNECTORS) {
            Pattern pattern = Pattern.compile(
                    "(?<![A-Za-z])" + Pattern.quote(connector) + "(?![A-Za-z])",
                    Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                count++;
            }
        }
        return count;
    }

    /** Type-token ratio: distinct word forms divided by total word tokens (0 when empty). */
    public static double typeTokenRatio(String text) {
        if (text == null || text.isBlank()) {
            return 0.0;
        }
        Matcher matcher = WORD_TOKEN.matcher(text);
        int total = 0;
        Set<String> distinct = new java.util.HashSet<>();
        while (matcher.find()) {
            total++;
            distinct.add(matcher.group().toLowerCase(Locale.ROOT));
        }
        return total == 0 ? 0.0 : (double) distinct.size() / total;
    }

    /** Content words appearing more than {@code threshold} times, most frequent first. */
    public static List<RepeatedWord> repeatedContentWords(String text, int threshold) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        // "per cent" 在统计上是一个词，先归一，避免把 per / cent 当成两个高频实词报给学员。
        String normalized = text.replaceAll("(?i)\\bper\\s+cent\\b", "percent");
        Map<String, Integer> counts = new LinkedHashMap<>();
        Matcher matcher = WORD_TOKEN.matcher(normalized);
        while (matcher.find()) {
            String word = matcher.group().toLowerCase(Locale.ROOT);
            if (word.length() < 3 || STOPWORDS.contains(word)) {
                continue;
            }
            counts.merge(word, 1, Integer::sum);
        }
        List<RepeatedWord> repeated = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > threshold) {
                repeated.add(new RepeatedWord(entry.getKey(), entry.getValue()));
            }
        }
        repeated.sort(Comparator.comparingInt(RepeatedWord::count).reversed()
                .thenComparing(RepeatedWord::word));
        return List.copyOf(repeated);
    }

    /**
     * Detects the built-in common-error table plus lowercase sentence starts. At most one issue per
     * error rule is returned, each with the first matching original excerpt.
     */
    public static List<TextIssue> detectCommonErrors(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<TextIssue> issues = new ArrayList<>();
        for (ErrorRule rule : ERROR_RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            if (matcher.find()) {
                String evidence = snippet(text, matcher.start(), matcher.end());
                issues.add(new TextIssue(
                        rule.code(),
                        rule.message(),
                        evidence,
                        sentenceContaining(text, evidence)));
            }
        }
        for (String sentence : splitSentences(text)) {
            int index = 0;
            while (index < sentence.length() && !Character.isLetter(sentence.charAt(index))) {
                index++;
            }
            if (index < sentence.length()) {
                char first = sentence.charAt(index);
                if (Character.isLowerCase(first) && first != 'i') {
                    issues.add(new TextIssue(
                            "SENTENCE_START_LOWERCASE",
                            "句首字母应大写",
                            sentence,
                            sentence));
                    break;
                }
            }
        }
        return List.copyOf(issues);
    }

    /** Number of distinct Task 1 data/trend/comparison term categories found in the essay. */
    public static int countTask1DataTerms(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int hits = 0;
        for (Pattern pattern : TASK1_DATA_PATTERNS) {
            if (pattern.matcher(text).find()) {
                hits++;
            }
        }
        return hits;
    }

    /** Task 2 required discourse categories that are absent from the essay. */
    public static List<String> missingTask2Categories(String text) {
        String value = text == null ? "" : text;
        List<String> missing = new ArrayList<>();
        if (!TASK2_STANCE.matcher(value).find()) {
            missing.add("立场表达（I believe / In my view / This essay argues）");
        }
        if (!TASK2_EXAMPLE.matcher(value).find()) {
            missing.add("举例（for example / for instance / such as）");
        }
        if (!TASK2_CONCESSION.matcher(value).find()) {
            missing.add("让步（although / while / despite）");
        }
        if (!TASK2_CONCLUSION.matcher(value).find()) {
            missing.add("结论（In conclusion / To sum up）");
        }
        return List.copyOf(missing);
    }

    public static boolean hasIntroMarker(String text) {
        return text != null && INTRO_MARKER.matcher(text).find();
    }

    public static boolean hasConclusionMarker(String text) {
        return text != null && CONCLUSION_MARKER.matcher(text).find();
    }

    public static String firstSentence(String text) {
        List<String> sentences = splitSentences(text);
        return sentences.isEmpty() ? "" : sentences.get(0);
    }

    public static String lastSentence(String text) {
        List<String> sentences = splitSentences(text);
        return sentences.isEmpty() ? "" : sentences.get(sentences.size() - 1);
    }

    /** Applies deterministic fixes of the common-error table, used for rewrite examples. */
    public static String applyCommonFixes(String text) {
        if (text == null) {
            return "";
        }
        String fixed = text;
        fixed = fixed.replaceAll("(?i)\\balot\\b", "a lot");
        fixed = fixed.replaceAll("(?i)\\bpeoples\\b", "people");
        fixed = fixed.replaceAll("(?i)\\binformations\\b", "information");
        fixed = fixed.replaceAll("(?i)\\badvices\\b", "advice");
        fixed = fixed.replaceAll("(?i)\\bdiscuss\\s+about\\b", "discuss");
        fixed = fixed.replaceAll("(?i)\\bmore\\s+better\\b", "better");
        fixed = fixed.replaceAll("(?i)\\bmost\\s+easiest\\b", "easiest");
        fixed = fixed.replaceAll(" {2,}", " ");
        fixed = fixed.replaceAll("(?<![A-Za-z])i(?=\\s)", "I");
        Matcher matcher = Pattern.compile("(^|[.!?]\\s+)([a-z])").matcher(fixed);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String prefix = matcher.group(1);
            String upper = matcher.group(2).toUpperCase(Locale.ROOT);
            matcher.appendReplacement(builder, Matcher.quoteReplacement(prefix + upper));
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    private static String sentenceContaining(String text, String excerpt) {
        for (String sentence : splitSentences(text)) {
            if (sentence.contains(excerpt)) {
                return sentence;
            }
        }
        return firstSentence(text);
    }

    private static String snippet(String text, int matchStart, int matchEnd) {
        int from = Math.max(0, matchStart - 20);
        int to = Math.min(text.length(), matchEnd + 20);
        return text.substring(from, to);
    }
}
