package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingCriterionDto;
import com.ielts.platform.business.writing.dto.WritingIssueDto;
import com.ielts.platform.business.writing.dto.WritingLanguageExampleDto;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic rule-based implementation of {@link WritingReviewProvider} (T39). There is no
 * model API key available yet, so the report is a transparent heuristic estimate, never an
 * official IELTS band score; {@link #LIMITATIONS_NOTE} is always returned with the report.
 *
 * <p>Scoring rules (kept in sync with the unit tests):
 * <ul>
 *   <li><b>Word count</b>: only an essay reaching the recommended length (Task 1: 150, Task 2:
 *       250 words) can score above 5.0; below the recommended length is capped at 5.0, below 50%
 *       of it is capped at 4.5 (a ratio below 20% is necessarily below 50% and therefore also
 *       stays at or under 5.0).</li>
 *   <li><b>Structure</b>: four or more paragraphs plus an intro marker and a conclusion marker add
 *       points.</li>
 *   <li><b>Cohesion</b>: six or more built-in connectors add points; one or none deducts.</li>
 *   <li><b>Lexis</b>: type-token ratio at or above 0.55 is good; content words repeated more than
 *       six times are listed in issues and deduct.</li>
 *   <li><b>Task 1</b>: five or more trend/comparison term categories add points, otherwise an
 *       issue reports the missing data-description language.</li>
 *   <li><b>Task 2</b>: the four discourse categories (stance, example, concession, conclusion) are
 *       required; every missing category becomes an issue.</li>
 *   <li><b>Common-error table</b>: each hit (alot, peoples, informations, advices, discuss about,
 *       more better, most easiest, lowercase sentence start, missing capital after a period,
 *       consecutive spaces, lowercase pronoun i) becomes an issue and deducts.</li>
 *   <li><b>Overall</b>: each of the four criteria is calculated, rounded to the nearest 0.5,
 *       clamped to 3.0–8.0; the overall estimate is round(mean * 2) / 2, capped by word count and
 *       never above 8.0.</li>
 *   <li><b>Language examples</b>: the longest original sentence plus a sentence containing a
 *       common error are rewritten with deterministic fixes; no sentence outside the original
 *       essay is invented.</li>
 * </ul>
 */
@Component
public class RuleBasedWritingReviewer implements WritingReviewProvider {

    public static final String CRITERION_TASK_ACHIEVEMENT = "TASK_ACHIEVEMENT";
    public static final String CRITERION_COHERENCE_COHESION = "COHERENCE_COHESION";
    public static final String CRITERION_LEXICAL_RESOURCE = "LEXICAL_RESOURCE";
    public static final String CRITERION_GRAMMATICAL_RANGE_ACCURACY = "GRAMMATICAL_RANGE_ACCURACY";

    public static final String LABEL_TASK_ACHIEVEMENT = "任务完成度";
    public static final String LABEL_COHERENCE_COHESION = "连贯与衔接";
    public static final String LABEL_LEXICAL_RESOURCE = "词汇丰富度";
    public static final String LABEL_GRAMMATICAL_RANGE_ACCURACY = "语法多样性与准确性";

    public static final BigDecimal MIN_SCORE = new BigDecimal("3.0");
    public static final BigDecimal MAX_SCORE = new BigDecimal("8.0");

    public static final String LIMITATIONS_NOTE =
            "规则引擎预估：按词数、结构、连接词、词汇丰富度与常见错误做启发式打分，不等同雅思官方评分，请结合老师意见使用。";

    private static final double BASE_SCORE = 5.0;
    private static final double FULL_WORD_RATIO = 1.0;
    private static final double HALF_WORD_RATIO = 0.5;
    private static final double CAP_BELOW_FULL = 5.0;
    private static final double CAP_BELOW_HALF = 4.5;
    private static final int CONNECTOR_GOOD = 6;
    private static final int CONNECTOR_ALMOST = 3;
    private static final double TTR_GOOD = 0.55;
    private static final double TTR_FAIR = 0.45;
    private static final double TTR_WEAK = 0.35;
    private static final int TASK1_TERM_GOOD = 5;
    private static final int REPEAT_THRESHOLD = 6;
    private static final int MIN_PARAGRAPHS = 4;
    private static final int GOOD_SENTENCE_COUNT = 8;
    private static final int SHORT_SENTENCE_COUNT = 3;
    private static final double GOOD_AVG_SENTENCE_WORDS = 12.0;
    private static final double SHORT_AVG_SENTENCE_WORDS = 8.0;
    private static final int LONG_SENTENCE_WORDS = 30;
    private static final int MAX_REPEATED_ISSUES = 5;
    private static final int MAX_EVIDENCE_LENGTH = 120;

    private static final List<String[]> SPLIT_CONNECTORS = List.of(
            new String[]{", and ", ". In addition, "},
            new String[]{", but ", ". However, "},
            new String[]{", so ", ". Therefore, "},
            new String[]{"; ", ". "});

    /** 简单词 → 更书面的同义表达；只收不会改变句意的替换。 */
    private static final List<String[]> WORD_UPGRADES = List.of(
            new String[]{"\\bvery important\\b", "crucial"},
            new String[]{"\\bvery big\\b", "substantial"},
            new String[]{"\\ba lot of\\b", "a considerable amount of"},
            new String[]{"\\blots of\\b", "numerous"},
            new String[]{"\\bgood\\b", "beneficial"},
            new String[]{"\\bbad\\b", "detrimental"},
            new String[]{"\\bbig\\b", "substantial"},
            new String[]{"\\bsmall\\b", "modest"},
            new String[]{"\\bshows\\b", "illustrates"},
            new String[]{"\\bshow\\b", "illustrate"},
            new String[]{"\\bthink\\b", "believe"},
            new String[]{"\\bhelp\\b", "facilitate"},
            new String[]{"\\bget\\b", "obtain"},
            new String[]{"\\bmany\\b", "numerous"},
            new String[]{"\\bbecause of\\b", "owing to"});

    /** 句首已经出现这些衔接词时不再补，避免出现「Moreover, However, ...」这种重复。 */
    private static final List<String> EXISTING_LINKERS = List.of(
            "moreover", "furthermore", "however", "in addition", "therefore", "thus",
            "overall", "firstly", "secondly", "finally", "for example", "for instance",
            "as a result", "in conclusion", "on the other hand", "although", "while",
            "despite", "because", "since", "if ", "when ");

    @Override
    public WritingReportDto review(WritingTaskType taskType, String promptText, String essayText) {
        WritingTaskType type = taskType == null ? WritingTaskType.TASK2 : taskType;
        String essay = essayText == null ? "" : essayText.strip();
        int wordCount = WritingTextAnalyzer.countWords(essay);
        int paragraphCount = WritingTextAnalyzer.countParagraphs(essay);
        int connectorCount = WritingTextAnalyzer.countConnectors(essay);
        double typeTokenRatio = WritingTextAnalyzer.typeTokenRatio(essay);
        List<WritingTextAnalyzer.RepeatedWord> repeatedWords =
                WritingTextAnalyzer.repeatedContentWords(essay, REPEAT_THRESHOLD);
        List<WritingTextAnalyzer.TextIssue> commonErrors =
                WritingTextAnalyzer.detectCommonErrors(essay);
        List<String> sentences = WritingTextAnalyzer.splitSentences(essay);
        int recommendedWords = type.recommendedWords();
        int task1Terms = type == WritingTaskType.TASK1
                ? WritingTextAnalyzer.countTask1DataTerms(essay)
                : 0;
        List<String> missingTask2Categories = type == WritingTaskType.TASK2
                ? WritingTextAnalyzer.missingTask2Categories(essay)
                : List.of();
        boolean hasIntro = WritingTextAnalyzer.hasIntroMarker(essay);
        boolean hasConclusion = WritingTextAnalyzer.hasConclusionMarker(essay);

        List<WritingIssueDto> issues = new ArrayList<>();
        if (wordCount < recommendedWords) {
            issues.add(new WritingIssueDto(
                    CRITERION_TASK_ACHIEVEMENT,
                    "词数不足：当前 " + wordCount + " 词，建议至少写 " + recommendedWords + " 词。",
                    firstExcerpt(essay)));
        }
        if (type == WritingTaskType.TASK1 && task1Terms < TASK1_TERM_GOOD) {
            issues.add(new WritingIssueDto(
                    CRITERION_TASK_ACHIEVEMENT,
                    "缺少数据描述用语：建议使用 increase、decrease、rise、fall、remain、highest、"
                            + "respectively、compared with 等表达描述图表趋势与比较。",
                    firstExcerpt(essay)));
        }
        for (String missing : missingTask2Categories) {
            issues.add(new WritingIssueDto(
                    CRITERION_TASK_ACHIEVEMENT,
                    "缺少" + missing + "，建议在文章中补充这一要素。",
                    firstExcerpt(essay)));
        }
        if (connectorCount <= 1) {
            issues.add(new WritingIssueDto(
                    CRITERION_COHERENCE_COHESION,
                    "连接词使用过少（仅 " + connectorCount + " 处），句间与段间衔接不够明显。",
                    firstExcerpt(essay)));
        }
        int repeatedAdded = 0;
        for (WritingTextAnalyzer.RepeatedWord repeated : repeatedWords) {
            if (repeatedAdded >= MAX_REPEATED_ISSUES) {
                break;
            }
            issues.add(new WritingIssueDto(
                    CRITERION_LEXICAL_RESOURCE,
                    "实词 “" + repeated.word() + "” 出现 " + repeated.count() + " 次，建议换用同义表达。",
                    repeated.word()));
            repeatedAdded++;
        }
        for (WritingTextAnalyzer.TextIssue error : commonErrors) {
            issues.add(new WritingIssueDto(
                    CRITERION_GRAMMATICAL_RANGE_ACCURACY,
                    error.message(),
                    truncate(error.evidence(), MAX_EVIDENCE_LENGTH)));
        }

        double taskAchievement = BASE_SCORE;
        if (wordCount >= recommendedWords) {
            taskAchievement += 1.0;
        } else if (wordCount >= recommendedWords * 0.8) {
            taskAchievement += 0.5;
        }
        if (paragraphCount >= MIN_PARAGRAPHS) {
            taskAchievement += 0.5;
        }
        if (hasIntro && hasConclusion) {
            taskAchievement += 0.5;
        }
        if (type == WritingTaskType.TASK1) {
            taskAchievement += task1Terms >= TASK1_TERM_GOOD ? 0.5 : -0.5;
        } else {
            taskAchievement -= Math.min(missingTask2Categories.size() * 0.5, 2.0);
        }
        taskAchievement -= Math.min(commonErrors.size() * 0.25, 1.0);

        double coherence = BASE_SCORE;
        if (connectorCount >= CONNECTOR_GOOD) {
            coherence += 1.0;
        } else if (connectorCount >= CONNECTOR_ALMOST) {
            coherence += 0.5;
        } else if (connectorCount <= 1) {
            coherence -= 1.0;
        }
        if (paragraphCount >= MIN_PARAGRAPHS) {
            coherence += 0.5;
        }
        if (hasIntro && hasConclusion) {
            coherence += 0.5;
        }

        double lexical = BASE_SCORE;
        if (typeTokenRatio >= TTR_GOOD) {
            lexical += 1.0;
        } else if (typeTokenRatio >= TTR_FAIR) {
            lexical += 0.5;
        } else if (typeTokenRatio < TTR_WEAK) {
            lexical -= 0.5;
        }
        if (repeatedWords.isEmpty()) {
            lexical += 0.5;
        } else {
            lexical -= Math.min(repeatedWords.size() * 0.5, 1.0);
        }
        lexical -= Math.min(commonErrors.size() * 0.25, 1.0);

        double grammar = BASE_SCORE;
        grammar -= Math.min(commonErrors.size() * 0.5, 2.0);
        if (sentences.size() >= GOOD_SENTENCE_COUNT) {
            grammar += 0.5;
        } else if (sentences.size() <= SHORT_SENTENCE_COUNT) {
            grammar -= 0.5;
        }
        double averageSentenceWords = sentences.isEmpty()
                ? 0.0
                : (double) wordCount / sentences.size();
        if (averageSentenceWords >= GOOD_AVG_SENTENCE_WORDS) {
            grammar += 0.5;
        } else if (averageSentenceWords > 0.0 && averageSentenceWords < SHORT_AVG_SENTENCE_WORDS) {
            grammar -= 0.5;
        }

        BigDecimal taskScore = roundToHalf(taskAchievement);
        BigDecimal coherenceScore = roundToHalf(coherence);
        BigDecimal lexicalScore = roundToHalf(lexical);
        BigDecimal grammarScore = roundToHalf(grammar);

        double mean = (taskScore.doubleValue()
                + coherenceScore.doubleValue()
                + lexicalScore.doubleValue()
                + grammarScore.doubleValue()) / 4.0;
        BigDecimal overall = roundToHalf(mean);
        BigDecimal cap = wordCountCap(wordCount, recommendedWords);
        if (overall.compareTo(cap) > 0) {
            overall = cap.setScale(1, RoundingMode.HALF_UP);
        }

        List<WritingCriterionDto> criteria = List.of(
                new WritingCriterionDto(
                        CRITERION_TASK_ACHIEVEMENT,
                        LABEL_TASK_ACHIEVEMENT,
                        taskScore,
                        taskAchievementComment(
                                type, wordCount, recommendedWords, paragraphCount, task1Terms,
                                missingTask2Categories.size())),
                new WritingCriterionDto(
                        CRITERION_COHERENCE_COHESION,
                        LABEL_COHERENCE_COHESION,
                        coherenceScore,
                        coherenceComment(connectorCount, paragraphCount, hasIntro, hasConclusion)),
                new WritingCriterionDto(
                        CRITERION_LEXICAL_RESOURCE,
                        LABEL_LEXICAL_RESOURCE,
                        lexicalScore,
                        lexicalComment(typeTokenRatio, repeatedWords.size())),
                new WritingCriterionDto(
                        CRITERION_GRAMMATICAL_RANGE_ACCURACY,
                        LABEL_GRAMMATICAL_RANGE_ACCURACY,
                        grammarScore,
                        grammarComment(sentences.size(), averageSentenceWords, commonErrors.size())));

        List<String> strengths = buildStrengths(
                type, wordCount, recommendedWords, paragraphCount, hasIntro, hasConclusion,
                connectorCount, typeTokenRatio, task1Terms, missingTask2Categories, commonErrors);
        List<String> suggestions = buildSuggestions(
                type, wordCount, recommendedWords, paragraphCount, connectorCount, task1Terms,
                missingTask2Categories, repeatedWords, commonErrors, typeTokenRatio);
        List<WritingLanguageExampleDto> languageExamples =
                buildLanguageExamples(sentences, commonErrors);

        return new WritingReportDto(
                overall,
                LIMITATIONS_NOTE,
                wordCount,
                paragraphCount,
                criteria,
                strengths,
                issues,
                suggestions,
                languageExamples);
    }

    /** Rounds to the nearest 0.5 and clamps into [3.0, 8.0]; 8.0 is the absolute ceiling. */
    static BigDecimal roundToHalf(double value) {
        double min = MIN_SCORE.doubleValue();
        double max = MAX_SCORE.doubleValue();
        double clamped = Math.max(min, Math.min(max, value));
        double rounded = Math.round(clamped * 2.0) / 2.0;
        rounded = Math.max(min, Math.min(max, rounded));
        return BigDecimal.valueOf(rounded).setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * Overall cap by word count: below the recommended length the estimate cannot rise above 5.0;
     * below half of it the estimate is capped at 4.5 (which also keeps a below-20% essay at or
     * under 5.0).
     */
    static BigDecimal wordCountCap(int wordCount, int recommendedWords) {
        double ratio = recommendedWords <= 0
                ? FULL_WORD_RATIO
                : (double) wordCount / recommendedWords;
        double cap = MAX_SCORE.doubleValue();
        if (ratio < FULL_WORD_RATIO) {
            cap = CAP_BELOW_FULL;
        }
        if (ratio < HALF_WORD_RATIO) {
            cap = CAP_BELOW_HALF;
        }
        return BigDecimal.valueOf(cap).setScale(1, RoundingMode.HALF_UP);
    }

    private static String taskAchievementComment(
            WritingTaskType type,
            int wordCount,
            int recommendedWords,
            int paragraphCount,
            int task1Terms,
            int missingTask2Count
    ) {
        StringBuilder comment = new StringBuilder();
        comment.append("词数 ").append(wordCount)
                .append("（建议至少 ").append(recommendedWords).append(" 词）");
        comment.append(wordCount >= recommendedWords ? "，字数达标" : "，字数尚未达标");
        comment.append("，共 ").append(paragraphCount).append(" 段。");
        if (type == WritingTaskType.TASK1) {
            comment.append(task1Terms >= TASK1_TERM_GOOD
                    ? "命中 " + task1Terms + " 类数据描述用语，图表信息表达较充分。"
                    : "仅命中 " + task1Terms + " 类数据描述用语，缺少趋势与比较表达。");
        } else {
            comment.append(missingTask2Count == 0
                    ? "立场、举例、让步与结论四类论述要素齐全。"
                    : "仍缺少 " + missingTask2Count + " 类论述要素（立场、举例、让步或结论）。");
        }
        return comment.toString();
    }

    private static String coherenceComment(
            int connectorCount,
            int paragraphCount,
            boolean hasIntro,
            boolean hasConclusion
    ) {
        StringBuilder comment = new StringBuilder();
        comment.append("连接词命中 ").append(connectorCount).append(" 处，共 ")
                .append(paragraphCount).append(" 段。");
        if (hasIntro && hasConclusion) {
            comment.append("开头有总起、结尾有总结，整体结构完整。");
        } else if (hasIntro) {
            comment.append("开头有总起，但结尾缺少总结句。");
        } else if (hasConclusion) {
            comment.append("结尾有总结，但开头缺少总起句。");
        } else {
            comment.append("开头和结尾都缺少明显的总起或总结句。");
        }
        return comment.toString();
    }

    private String lexicalComment(double typeTokenRatio, int repeatedCount) {
        int percent = (int) Math.round(typeTokenRatio * 100.0);
        String diversity = typeTokenRatio >= TTR_GOOD
                ? "词汇多样性较好"
                : typeTokenRatio >= TTR_FAIR ? "词汇多样性一般" : "词汇重复偏多";
        return diversity + "（去重词占比约 " + percent + "%）；"
                + (repeatedCount == 0
                ? "未发现出现超过 6 次的实词。"
                : "有 " + repeatedCount + " 个实词出现超过 6 次。");
    }

    private static String grammarComment(
            int sentenceCount,
            double averageSentenceWords,
            int commonErrorCount
    ) {
        String average = String.format(Locale.ROOT, "%.1f", averageSentenceWords);
        return "共 " + sentenceCount + " 句，平均每句 " + average + " 词；命中 "
                + commonErrorCount + " 类常见错误。";
    }

    private static List<String> buildStrengths(
            WritingTaskType type,
            int wordCount,
            int recommendedWords,
            int paragraphCount,
            boolean hasIntro,
            boolean hasConclusion,
            int connectorCount,
            double typeTokenRatio,
            int task1Terms,
            List<String> missingTask2Categories,
            List<WritingTextAnalyzer.TextIssue> commonErrors
    ) {
        List<String> strengths = new ArrayList<>();
        if (wordCount >= recommendedWords) {
            strengths.add("词数达到任务要求（" + wordCount + " 词，建议至少 "
                    + recommendedWords + " 词）。");
        }
        if (paragraphCount >= MIN_PARAGRAPHS) {
            strengths.add("段落划分清晰，共 " + paragraphCount + " 段。");
        }
        if (hasIntro && hasConclusion) {
            strengths.add("开头有总起、结尾有总结，整体结构完整。");
        }
        if (connectorCount >= CONNECTOR_GOOD) {
            strengths.add("使用了 " + connectorCount + " 处连接词，句间与段间衔接较丰富。");
        }
        if (typeTokenRatio >= TTR_GOOD) {
            strengths.add("词汇多样性较好，去重词占比约 "
                    + Math.round(typeTokenRatio * 100.0) + "%。");
        }
        if (type == WritingTaskType.TASK1 && task1Terms >= TASK1_TERM_GOOD) {
            strengths.add("使用了 " + task1Terms + " 类数据描述用语，图表信息表达较充分。");
        }
        if (type == WritingTaskType.TASK2 && missingTask2Categories.isEmpty()) {
            strengths.add("立场、举例、让步与结论四类论述要素齐全。");
        }
        if (commonErrors.isEmpty()) {
            strengths.add("未命中内置常见拼写与搭配错误表。");
        }
        if (strengths.isEmpty()) {
            strengths.add("文章已完成基本作答，可以继续在词数与结构上打磨。");
        }
        return List.copyOf(strengths);
    }

    private static List<String> buildSuggestions(
            WritingTaskType type,
            int wordCount,
            int recommendedWords,
            int paragraphCount,
            int connectorCount,
            int task1Terms,
            List<String> missingTask2Categories,
            List<WritingTextAnalyzer.RepeatedWord> repeatedWords,
            List<WritingTextAnalyzer.TextIssue> commonErrors,
            double typeTokenRatio
    ) {
        List<String> suggestions = new ArrayList<>();
        if (wordCount < recommendedWords) {
            suggestions.add("把正文补充到至少 " + recommendedWords + " 词，并为每段写出明确的中心句。");
        }
        if (paragraphCount < MIN_PARAGRAPHS) {
            suggestions.add("把文章分成 4 段左右：开头引入、两个主体段和结尾总结。");
        }
        if (connectorCount < CONNECTOR_GOOD) {
            suggestions.add("在段落开头和句子之间加入连接词，例如 however、therefore、"
                    + "for example、in addition。");
        }
        if (type == WritingTaskType.TASK1 && task1Terms < TASK1_TERM_GOOD) {
            suggestions.add("描述图表时用 increase、decrease、remain、highest、respectively、"
                    + "compared with 等表达趋势和对比。");
        }
        if (type == WritingTaskType.TASK2 && !missingTask2Categories.isEmpty()) {
            suggestions.add("Task 2 要写清立场、举例、让步和结论，可以逐段检查是否都有对应句子。");
        }
        if (!repeatedWords.isEmpty()) {
            suggestions.add("用同义表达替换高频重复的实词，例如 "
                    + topWords(repeatedWords, 3) + "。");
        }
        if (!commonErrors.isEmpty()) {
            suggestions.add("逐条订正报告中标出的常见错误，写完后通读一遍检查拼写、搭配和标点。");
        }
        if (typeTokenRatio < TTR_FAIR) {
            suggestions.add("尝试用更多不同的词表达相同意思，减少同一个词的反复出现。");
        }
        suggestions.add("写完后留出 2–3 分钟检查主谓一致、单复数和标点。");
        return List.copyOf(suggestions);
    }

    private static String topWords(List<WritingTextAnalyzer.RepeatedWord> repeatedWords, int limit) {
        List<String> words = new ArrayList<>();
        for (int index = 0; index < repeatedWords.size() && index < limit; index++) {
            words.add(repeatedWords.get(index).word());
        }
        return String.join("、", words);
    }

    private static List<WritingLanguageExampleDto> buildLanguageExamples(
            List<String> sentences,
            List<WritingTextAnalyzer.TextIssue> commonErrors
    ) {
        List<WritingLanguageExampleDto> examples = new ArrayList<>();
        Set<String> usedOriginals = new LinkedHashSet<>();

        String longest = longestSentence(sentences);
        if (longest != null) {
            usedOriginals.add(longest);
            String suggestion = rewriteSuggestion(longest);
            if (suggestion != null) {
                examples.add(new WritingLanguageExampleDto(
                        longest,
                        suggestion,
                        longSentenceReason(longest, suggestion)));
            }
        }

        String errorSentence = errorSentence(sentences, commonErrors);
        if (errorSentence != null && !usedOriginals.contains(errorSentence)) {
            usedOriginals.add(errorSentence);
            String suggestion = rewriteSuggestion(errorSentence);
            if (suggestion != null) {
                examples.add(new WritingLanguageExampleDto(
                        errorSentence,
                        suggestion,
                        errorReason(errorSentence, commonErrors)));
            }
        }

        while (examples.size() < 2) {
            // 补第二条示例时换一句没用过的原句，避免同一个句子在页面里重复出现两次；
            // 如果这一句实在改不出差别（本来就没有错、开头也已有衔接词），就继续找下一句，
            // 而不是把「原文」和「建议写法」原样复制两遍。
            String alternative = unusedSentence(sentences, usedOriginals);
            if (alternative == null || alternative.equals(longest)) {
                break;
            }
            usedOriginals.add(alternative);
            String suggestion = rewriteSuggestion(alternative);
            if (suggestion != null) {
                examples.add(new WritingLanguageExampleDto(
                        alternative,
                        suggestion,
                        longSentenceReason(alternative, suggestion)));
            }
        }
        return List.copyOf(examples);
    }

    /** 取一条没被示例用过的、长度适中的原句（至少 8 词），没有就返回 null。 */
    private static String unusedSentence(List<String> sentences, Set<String> usedOriginals) {
        String best = null;
        int bestWords = -1;
        for (String sentence : sentences) {
            if (sentence == null || usedOriginals.contains(sentence)) {
                continue;
            }
            int words = WritingTextAnalyzer.countWords(sentence);
            if (words < 8 || words <= bestWords) {
                continue;
            }
            best = sentence;
            bestWords = words;
        }
        return best;
    }

    private static String longestSentence(List<String> sentences) {
        String longest = null;
        int longestWords = -1;
        for (String sentence : sentences) {
            int words = WritingTextAnalyzer.countWords(sentence);
            if (words > longestWords) {
                longestWords = words;
                longest = sentence;
            }
        }
        return longest;
    }

    private static String errorSentence(
            List<String> sentences,
            List<WritingTextAnalyzer.TextIssue> commonErrors
    ) {
        for (WritingTextAnalyzer.TextIssue error : commonErrors) {
            String candidate = error.sentence();
            if (candidate != null && !candidate.isBlank()) {
                return candidate.strip();
            }
        }
        return null;
    }

    private static String rewriteSuggestion(String sentence) {
        String fixed = WritingTextAnalyzer.applyCommonFixes(sentence).strip();
        if (WritingTextAnalyzer.countWords(fixed) > LONG_SENTENCE_WORDS) {
            String split = splitLongSentence(fixed);
            if (split != null) {
                fixed = split;
            }
        }
        if (fixed.equals(sentence.strip())) {
            // 没有拼写/搭配错误、也不属于超长句时，先做「换更地道的表达」的词级升级，
            // 再退一步把「42 per cent」写成「42%」；都改不动时补一个句子衔接词，
            // 让「建议写法」和「原文」总有可见差别。
            fixed = upgradeWording(fixed);
        }
        if (fixed.equals(sentence.strip())) {
            fixed = percentShorthand(fixed);
        }
        if (fixed.equals(sentence.strip())) {
            fixed = addLinker(fixed);
        }
        return fixed.equals(sentence.strip()) ? null : fixed;
    }

    /** 把口语化的简单词换成更书面的同义表达；没有命中时原样返回。 */
    private static String upgradeWording(String sentence) {
        String result = sentence;
        for (String[] pair : WORD_UPGRADES) {
            result = result.replaceAll(pair[0], pair[1]);
        }
        return result;
    }

    /** 句子开头还没有衔接词时补一个，并把这句的首字母改成小写；已有衔接词就原样返回。 */
    private static String addLinker(String sentence) {
        String lower = sentence.toLowerCase(Locale.ROOT);
        for (String linker : EXISTING_LINKERS) {
            if (lower.startsWith(linker)) {
                return sentence;
            }
        }
        if (sentence.isEmpty()) {
            return sentence;
        }
        String rest = Character.toLowerCase(sentence.charAt(0)) + sentence.substring(1);
        return "Moreover, " + rest;
    }

    /** 把「42 per cent」这类数字百分比写成「42%」；没有可替换的内容时原样返回。 */
    private static String percentShorthand(String sentence) {
        return sentence.replaceAll("(\\d+(?:\\.\\d+)?)\\s+per\\s+cent", "$1%");
    }

    private static String splitLongSentence(String sentence) {
        String lower = sentence.toLowerCase(Locale.ROOT);
        for (String[] pair : SPLIT_CONNECTORS) {
            int index = lower.indexOf(pair[0]);
            if (index <= 0) {
                continue;
            }
            String first = sentence.substring(0, index).strip();
            String rest = sentence.substring(index + pair[0].length()).strip();
            if (first.isEmpty() || rest.isEmpty()) {
                continue;
            }
            String capitalizedRest = Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
            return first + pair[1] + capitalizedRest;
        }
        return null;
    }

    private static String longSentenceReason(String original, String suggestion) {
        if (suggestion.startsWith("Moreover, ")) {
            return "句子本身没问题，补一个衔接词能让段落推进更自然。";
        }
        if (suggestion.contains("%") && original.contains("per cent")) {
            return "把「per cent」写成「%」，是图表作文里更紧凑的写法。";
        }
        boolean split = WritingTextAnalyzer.countWords(suggestion)
                < WritingTextAnalyzer.countWords(original);
        if (split) {
            return "这是文中较长的句子，已在逗号或分号处拆成两句，并订正了常见错误，层次更清楚。";
        }
        return "已把句中的简单词换成更书面的同义表达，并订正了拼写与搭配。";
    }

    private static String errorReason(
            String sentence,
            List<WritingTextAnalyzer.TextIssue> commonErrors
    ) {
        List<String> messages = new ArrayList<>();
        for (WritingTextAnalyzer.TextIssue error : commonErrors) {
            String errorSentence = error.sentence();
            if (errorSentence != null && !errorSentence.isBlank()
                    && (sentence.contains(errorSentence.strip())
                    || errorSentence.strip().contains(sentence))) {
                messages.add(error.message());
            }
        }
        if (messages.isEmpty()) {
            return "已按常见错误表订正句中的拼写、搭配与标点问题。";
        }
        return "句中命中常见错误：" + String.join("；", messages) + "。";
    }

    private static String firstExcerpt(String essay) {
        String first = WritingTextAnalyzer.firstSentence(essay);
        return truncate(first, MAX_EVIDENCE_LENGTH);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.strip();
        if (trimmed.length() <= maxLength) {
            return trimmed;
        }
        return trimmed.substring(0, maxLength);
    }
}
