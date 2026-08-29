package com.looky.survey.application;

import com.looky.question.application.QuestionRecord;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class QuestionPersonalizer {

    private static final int HANGUL_SYLLABLE_BASE = 0xAC00;
    private static final int HANGUL_SYLLABLE_LAST = 0xD7A3;
    private static final int HANGUL_JONGSEONG_COUNT = 28;
    private static final Pattern SUBJECT_TOKEN_PATTERN = Pattern.compile(
            "\\{나(?::([A-Za-z가-힣]+))?\\}(이라면|라면|이랑|랑|으로|로|에게|한테|은|는|이|가|을|를|과|와|의|도)?"
    );

    private QuestionPersonalizer() {
    }

    static List<QuestionRecord> personalize(
            String targetNickname,
            List<QuestionRecord> questions
    ) {
        return questions.stream()
                .map(question -> new QuestionRecord(
                        question.questionId(),
                        question.traitCode(),
                        personalizeQuestionContent(
                                question.content(),
                                question.contentTemplate(),
                                targetNickname
                        ),
                        question.contentTemplate(),
                        question.options()
                ))
                .toList();
    }

    private static String personalizeQuestionContent(
            String content,
            String contentTemplate,
            String targetNickname
    ) {
        if (content == null || targetNickname == null) {
            return content;
        }
        String nickname = targetNickname.trim();
        if (nickname.isEmpty()) {
            return content;
        }
        if (contentTemplate != null && !contentTemplate.isBlank()) {
            return renderSubjectTemplate(contentTemplate, nickname);
        }
        if (!content.contains("나는?")) {
            return content;
        }
        return content.replace("나는?", nickname + topicParticle(nickname) + "?");
    }

    private static String renderSubjectTemplate(String template, String nickname) {
        Matcher matcher = SUBJECT_TOKEN_PATTERN.matcher(template);
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            String suffix = suffixFor(matcher.group(1), matcher.group(2), nickname);
            matcher.appendReplacement(
                    rendered,
                    Matcher.quoteReplacement(nickname + suffix)
            );
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    private static String suffixFor(
            String type,
            String followingSuffix,
            String nickname
    ) {
        String selectedType = selectType(type, followingSuffix);
        if (selectedType == null || selectedType.isBlank()) {
            return "";
        }
        return switch (selectedType) {
            case "은", "는", "은는" -> topicParticle(nickname);
            case "이", "가", "이가" -> subjectParticle(nickname);
            case "을", "를", "을를" -> objectParticle(nickname);
            case "과", "와", "과와" -> withParticle(nickname);
            case "이라면", "라면" -> conditionalParticle(nickname);
            case "이랑", "랑" -> companionParticle(nickname);
            case "으로", "로", "으로로" -> directionParticle(nickname);
            case "에게" -> dativeParticle(nickname);
            case "한테" -> colloquialDativeParticle(nickname);
            case "도" -> additiveParticle(nickname);
            default -> selectedType;
        };
    }

    private static String selectType(String type, String followingSuffix) {
        String selectedType = type;
        if (selectedType == null || selectedType.isBlank()) {
            selectedType = followingSuffix;
        }
        return selectedType;
    }

    private static String topicParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이는";
        }
        if (hasFinalConsonant(nickname)) {
            return "은";
        }
        return "는";
    }

    private static String subjectParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이가";
        }
        if (hasFinalConsonant(nickname)) {
            return "이";
        }
        return "가";
    }

    private static String objectParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이를";
        }
        if (hasFinalConsonant(nickname)) {
            return "을";
        }
        return "를";
    }

    private static String withParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이와";
        }
        if (hasFinalConsonant(nickname)) {
            return "과";
        }
        return "와";
    }

    private static String conditionalParticle(String nickname) {
        if (hasFinalConsonant(nickname)) {
            return "이라면";
        }
        return "라면";
    }

    private static String companionParticle(String nickname) {
        if (hasFinalConsonant(nickname)) {
            return "이랑";
        }
        return "랑";
    }

    private static String directionParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이로";
        }
        if (hasFinalConsonant(nickname) && finalConsonantIndex(nickname) != 8) {
            return "으로";
        }
        return "로";
    }

    private static String dativeParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이에게";
        }
        return "에게";
    }

    private static String colloquialDativeParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이한테";
        }
        return "한테";
    }

    private static String additiveParticle(String nickname) {
        if (needsNicknameSupportParticle(nickname)) {
            return "이도";
        }
        return "도";
    }

    private static boolean hasFinalConsonant(String nickname) {
        return finalConsonantIndex(nickname) != 0;
    }

    private static boolean hasHangulFinalConsonant(String nickname) {
        int lastCodePoint = nickname.codePointBefore(nickname.length());
        return lastCodePoint >= HANGUL_SYLLABLE_BASE
                && lastCodePoint <= HANGUL_SYLLABLE_LAST
                && finalConsonantIndex(nickname) != 0;
    }

    private static boolean needsNicknameSupportParticle(String nickname) {
        return hasHangulFinalConsonant(nickname) && hangulSyllableCount(nickname) < 3;
    }

    private static int hangulSyllableCount(String nickname) {
        return (int) nickname.codePoints()
                .filter(codePoint -> codePoint >= HANGUL_SYLLABLE_BASE && codePoint <= HANGUL_SYLLABLE_LAST)
                .count();
    }

    private static int finalConsonantIndex(String nickname) {
        int lastCodePoint = nickname.codePointBefore(nickname.length());
        if (lastCodePoint >= HANGUL_SYLLABLE_BASE && lastCodePoint <= HANGUL_SYLLABLE_LAST) {
            return (lastCodePoint - HANGUL_SYLLABLE_BASE) % HANGUL_JONGSEONG_COUNT;
        }
        return switch (lastCodePoint) {
            case '0' -> 21;
            case '1' -> 8;
            case '3' -> 16;
            case '6' -> 1;
            case '7' -> 8;
            case '8' -> 8;
            default -> 0;
        };
    }
}
