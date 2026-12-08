package io.github.xiaou61.knowledge.internal.assessment;

import io.github.xiaou61.knowledge.internal.entry.EntryMapper;
import io.github.xiaou61.knowledge.internal.learning.LearningProgressMapper;
import io.github.xiaou61.knowledge.internal.question.QuestionAttemptMapper;
import io.github.xiaou61.knowledge.internal.question.QuestionAttemptService;
import io.github.xiaou61.knowledge.internal.question.QuestionIndexService;
import io.github.xiaou61.platform.BizException;
import io.github.xiaou61.platform.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 「懂了」提取验证（WORK-093）。
 *
 * <p>点「懂了」不再直接落库：先出一道条目自带的题，作答后把**实测结果**与**主观标记**一起记下来。
 * 判分、概念掌握度、复习调度全部复用 {@link QuestionAttemptService}，这里不写第二套判定——
 * 重写等于造第二套掌握度，两套迟早对不上。
 *
 * <p>三条纪律：
 * <ul>
 *   <li><b>只验 understood</b>：{@code unsure} 已经承认不会，验证没有信息量，只是摩擦。</li>
 *   <li><b>答错不覆盖用户的标记</b>：只记 mismatch 并把条目推入复习队列。强制改标记会引发抵触，
 *       也可能只是手滑；记录本身才是资产。</li>
 *   <li><b>题面不下发答案</b>：与 {@code PracticeService.PracticeQuestion} 同一口径，
 *       答案只在服务端判定时用。</li>
 * </ul>
 */
@Service
public class SelfAssessmentCheckService {

    /** 同一用户同一条目两次验证的最小间隔：压住摩擦。 */
    static final Duration COOLDOWN = Duration.ofDays(7);

    /** 题源：条目正文自带的 quiz 围栏。AI 现场出题本期不做（见 requirements.md 的非目标）。 */
    static final String SOURCE_EMBEDDED = "embedded";

    /** 服务端按正文判定，与 {@code question_attempts.judged_by} 同一口径。 */
    private static final String JUDGED_BY_SERVER = "server";

    /** 客户端上报的耗时上限：防止把「隔了一夜再回来点」记成一次深思熟虑。 */
    private static final int MAX_LATENCY_MS = 600_000;

    private final SelfAssessmentCheckMapper checkMapper;
    private final SelfAssessmentService selfAssessmentService;
    private final QuestionIndexService questionIndexService;
    private final QuestionAttemptService questionAttemptService;
    private final QuestionAttemptMapper questionAttemptMapper;
    private final LearningProgressMapper learningProgressMapper;
    private final EntryMapper entryMapper;

    public SelfAssessmentCheckService(SelfAssessmentCheckMapper checkMapper,
                                      SelfAssessmentService selfAssessmentService,
                                      QuestionIndexService questionIndexService,
                                      QuestionAttemptService questionAttemptService,
                                      QuestionAttemptMapper questionAttemptMapper,
                                      LearningProgressMapper learningProgressMapper,
                                      EntryMapper entryMapper) {
        this.checkMapper = checkMapper;
        this.selfAssessmentService = selfAssessmentService;
        this.questionIndexService = questionIndexService;
        this.questionAttemptService = questionAttemptService;
        this.questionAttemptMapper = questionAttemptMapper;
        this.learningProgressMapper = learningProgressMapper;
        this.entryMapper = entryMapper;
    }

    /**
     * 出题结果。
     *
     * <p>{@code skipped=true} 时其余字段为空，{@code reason} 说明为什么不出题：
     * {@code cooldown}（冷却期内，前端据此直接落标记）或 {@code no_question}（条目没有自带题）。
     */
    public record CheckView(boolean skipped, String reason, String blockKey, String questionKey,
                            String stem, List<String> options, String source) {

        static CheckView skipped(String reason) {
            return new CheckView(true, reason, null, null, null, List.of(), null);
        }

        static CheckView question(QuestionIndexService.QuestionSnapshot snapshot) {
            return new CheckView(false, null, snapshot.blockKey(), snapshot.questionKey(),
                    snapshot.stem(), snapshot.options(), SOURCE_EMBEDDED);
        }
    }

    /** 一次作答。题目身份必须与出题时一致，服务端会按正文重新解析、找不到就是 400。 */
    public record AnswerCommand(String blockKey, String questionKey, int choice, int latencyMs) {
    }

    /** {@code level} 是最终落库的标记；{@code reviewScheduled} 表示这次答错已把条目排进到期复习。 */
    public record AnswerResult(boolean correct, String fingerprint, String level, boolean reviewScheduled) {
    }

    /**
     * 出一道验证题。
     *
     * @param force 主动「再验一次」时绕过冷却
     */
    public CheckView check(long userId, long entryId, boolean force) {
        requirePublished(entryId);
        if (!force && SelfAssessmentCheckPicker.inCooldown(
                checkMapper.lastCheckAt(userId, entryId), Instant.now(), COOLDOWN)) {
            return CheckView.skipped("cooldown");
        }
        List<QuestionIndexService.QuestionSnapshot> questions = questionIndexService.snapshots(entryId);
        return SelfAssessmentCheckPicker
                .choose(questions, questionAttemptMapper.findChoices(userId, entryId))
                .map(CheckView::question)
                .orElseGet(() -> CheckView.skipped("no_question"));
    }

    /**
     * 提交验证答案：判分、记账、落标记在同一个事务里做完。
     *
     * <p>落标记放在最后，是为了让 {@code EntryAssessmentChangedEvent} 只发一次——
     * 验证流程里再发一次，助手会记下两条互相矛盾的记录。
     */
    @Transactional
    public AnswerResult answer(long userId, long entryId, AnswerCommand command) {
        requirePublished(entryId);
        int latencyMs = clampLatency(command.latencyMs());
        // 答错要进复习队列，而 scheduleReview 只 UPDATE 已有的学习记录：
        // 读完但从没点过练习的人必须先补一行，否则他答错后永远不会被安排复习。
        learningProgressMapper.ensureRow(userId, entryId);
        QuestionAttemptService.AttemptResult result = questionAttemptService.record(userId,
                new QuestionAttemptService.AttemptRequest(entryId, command.blockKey(),
                        command.questionKey(), command.choice(), latencyMs));
        checkMapper.insert(userId, entryId, SelfAssessment.LEVEL_UNDERSTOOD, command.blockKey(),
                command.questionKey(), result.fingerprint(), SOURCE_EMBEDDED, result.correct(),
                latencyMs, JUDGED_BY_SERVER, Instant.now());
        selfAssessmentService.mark(userId, entryId, SelfAssessment.LEVEL_UNDERSTOOD);
        return new AnswerResult(result.correct(), result.fingerprint(),
                SelfAssessment.LEVEL_UNDERSTOOD, !result.correct());
    }

    private void requirePublished(long entryId) {
        entryMapper.findPublishedById(entryId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "条目不存在"));
    }

    private static int clampLatency(int latencyMs) {
        return Math.max(0, Math.min(MAX_LATENCY_MS, latencyMs));
    }
}
