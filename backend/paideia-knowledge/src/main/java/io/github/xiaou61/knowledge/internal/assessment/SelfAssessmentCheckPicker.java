package io.github.xiaou61.knowledge.internal.assessment;

import io.github.xiaou61.knowledge.internal.question.QuestionAttemptMapper;
import io.github.xiaou61.knowledge.internal.question.QuestionIndexService;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 验证出题与冷却判定的纯函数（WORK-093）。
 *
 * <p>抽出来是为了能直接单测：这两条规则是整个功能里唯一有判断力的部分，
 * 其余（判分、掌握度、复习调度）都是复用既有实现。
 */
final class SelfAssessmentCheckPicker {

    private SelfAssessmentCheckPicker() {
    }

    /**
     * 冷却期内不再出题。
     *
     * <p>{@code lastCheckAt} 为 null 表示从没验过。边界取「严格晚于」：
     * 正好满一个冷却周期可以再验。
     */
    static boolean inCooldown(Instant lastCheckAt, Instant now, Duration cooldown) {
        return lastCheckAt != null && lastCheckAt.isAfter(now.minus(cooldown));
    }

    /**
     * 从条目自带的题里挑一道：优先没答过的，其次答得最少的，同票按正文顺序。
     *
     * <p>不做随机：同一份数据必须挑出同一道题，否则「再验一次」的结果无法复现，
     * 测试也不必处理随机性。轮换靠「答得最少优先」自然产生——每验一次那道题就多一次作答，
     * 下次自然轮到别的题。
     */
    static Optional<QuestionIndexService.QuestionSnapshot> choose(
            List<QuestionIndexService.QuestionSnapshot> questions,
            List<QuestionAttemptMapper.ChoiceRow> history) {
        if (questions == null || questions.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Integer> attempts = new HashMap<>();
        if (history != null) {
            for (QuestionAttemptMapper.ChoiceRow row : history) {
                attempts.merge(row.questionKey(), 1, Integer::sum);
            }
        }
        QuestionIndexService.QuestionSnapshot best = null;
        int bestAttempts = Integer.MAX_VALUE;
        for (QuestionIndexService.QuestionSnapshot question : questions) {
            int count = attempts.getOrDefault(question.questionKey(), 0);
            if (count < bestAttempts) {
                best = question;
                bestAttempts = count;
            }
        }
        return Optional.ofNullable(best);
    }
}
