package io.github.xiaou61.knowledge.internal.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.knowledge.internal.question.QuestionAttemptMapper;
import io.github.xiaou61.knowledge.internal.question.QuestionIndexService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 验证出题与冷却判定的规则（WORK-093）。
 *
 * <p>整个功能里只有这两条有判断力，其余（判分、掌握度、复习调度）都是复用既有实现，
 * 所以只给它们写单测。
 */
class SelfAssessmentCheckPickerTest {

    private static final Instant NOW = Instant.parse("2026-12-08T09:00:00Z");
    private static final Duration COOLDOWN = SelfAssessmentCheckService.COOLDOWN;

    private static QuestionIndexService.QuestionSnapshot question(String key) {
        return new QuestionIndexService.QuestionSnapshot("quiz", key, "f".repeat(64),
                "题干 " + key, List.of("A", "B"), 0);
    }

    private static QuestionAttemptMapper.ChoiceRow attempt(String key) {
        return new QuestionAttemptMapper.ChoiceRow("quiz", key, "f".repeat(64), 0);
    }

    @Test
    @DisplayName("从没验过不算冷却；正好满一个周期可以再验")
    void cooldownBoundaries() {
        assertThat(SelfAssessmentCheckPicker.inCooldown(null, NOW, COOLDOWN))
                .as("没有记录就是第一次，不该被冷却拦住")
                .isFalse();
        assertThat(SelfAssessmentCheckPicker.inCooldown(NOW.minus(COOLDOWN), NOW, COOLDOWN))
                .as("边界取严格晚于：正好满一个周期可以再验")
                .isFalse();
        assertThat(SelfAssessmentCheckPicker.inCooldown(NOW.minus(COOLDOWN).plusSeconds(1), NOW, COOLDOWN))
                .isTrue();
    }

    @Test
    @DisplayName("优先没答过的题")
    void prefersUnattempted() {
        var chosen = SelfAssessmentCheckPicker.choose(
                List.of(question("q0"), question("q1")),
                List.of(attempt("q0"), attempt("q0")));

        assertThat(chosen).hasValueSatisfying(value ->
                assertThat(value.questionKey()).isEqualTo("q1"));
    }

    @Test
    @DisplayName("都答过时选答得最少的，同票按正文顺序")
    void picksLeastAttemptedThenDocumentOrder() {
        var chosen = SelfAssessmentCheckPicker.choose(
                List.of(question("q0"), question("q1"), question("q2")),
                List.of(attempt("q0"), attempt("q0"), attempt("q1"), attempt("q2")));

        assertThat(chosen).hasValueSatisfying(value ->
                assertThat(value.questionKey())
                        .as("q1 与 q2 同为 1 次，正文顺序靠前的胜出——同一份数据必须挑出同一道题")
                        .isEqualTo("q1"));
    }

    @Test
    @DisplayName("没有题时返回空，调用方据此走「直接落标记」")
    void emptyWhenNoQuestions() {
        assertThat(SelfAssessmentCheckPicker.choose(List.of(), List.of())).isEmpty();
        assertThat(SelfAssessmentCheckPicker.choose(null, List.of())).isEmpty();
    }

    @Test
    @DisplayName("作答历史为空也不炸：第一次验证就是这种情形")
    void toleratesMissingHistory() {
        var chosen = SelfAssessmentCheckPicker.choose(List.of(question("q0")), null);

        assertThat(chosen).hasValueSatisfying(value ->
                assertThat(value.questionKey()).isEqualTo("q0"));
    }
}
