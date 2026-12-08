package io.github.xiaou61;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.xiaou61.knowledge.internal.assessment.SelfAssessmentCheckService;
import io.github.xiaou61.knowledge.internal.assessment.SelfAssessmentCheckService.AnswerCommand;
import io.github.xiaou61.knowledge.internal.assessment.SelfAssessmentCheckService.AnswerResult;
import io.github.xiaou61.knowledge.internal.assessment.SelfAssessmentCheckService.CheckView;
import io.github.xiaou61.knowledge.internal.question.QuestionIndexService;
import io.github.xiaou61.security.AuthPort;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 「懂了」提取验证集成测试（WORK-093）。
 *
 * <p>只验主观标记与实测结果配对的那条主线，刻意把三条容易写错的分支钉死：
 * <ul>
 *   <li><b>答错不覆盖标记</b>：标记仍是 understood，但条目被排进明天复习（{@code scheduleReview}
 *       只 UPDATE 已有的学习记录，所以 {@code ensureRow} 必须在前——这里用一个从没点过练习的用户来验）。</li>
 *   <li><b>答对不排复习</b>：只落标记，{@code review_due_at} 保持空。</li>
 *   <li><b>出题不落标记</b>：标记只在作答之后出现；题目身份对不上时整笔回滚，不留半截状态。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "PAIDEIA_TEST_DB_PASSWORD", matches = ".+")
class SelfAssessmentCheckIntegrationTest {

    private static final String QUIZ_BODY = """
            ```quiz
            {"id":"it-selfcheck","questions":[
              {"question":"S one?","options":["a","b"],"answer":0},
              {"question":"S two?","options":["a","b"],"answer":1}
            ]}
            ```
            """;

    private static final String PLAIN_BODY = "这一篇没有自带题。";

    private static final String LEVEL_UNDERSTOOD = "understood";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    AuthPort authPort;

    @Autowired
    QuestionIndexService indexService;

    @Autowired
    SelfAssessmentCheckService checkService;

    private final long subject = 777_779L;

    private long entryId;
    private long plainEntryId = -1L;

    @BeforeEach
    void setUp() {
        entryId = insertPublished(QUIZ_BODY);
        indexService.reconcile(entryId);
    }

    @AfterEach
    void cleanUp() {
        for (long id : new long[]{entryId, plainEntryId}) {
            if (id <= 0) {
                continue;
            }
            jdbcTemplate.update("DELETE FROM self_assessment_checks WHERE entry_id = ?", id);
            jdbcTemplate.update("DELETE FROM knowledge_self_assessments WHERE entry_id = ?", id);
            jdbcTemplate.update("DELETE FROM question_attempts WHERE entry_id = ?", id);
            jdbcTemplate.update("DELETE FROM question_index WHERE entry_id = ?", id);
            jdbcTemplate.update("DELETE FROM question_difficulty WHERE entry_id = ?", id);
            jdbcTemplate.update("DELETE FROM knowledge_entries WHERE id = ?", id);
        }
        jdbcTemplate.update("DELETE FROM concept_mastery_state WHERE user_id = ?", subject);
        jdbcTemplate.update("DELETE FROM learning_progress WHERE user_id = ?", subject);
    }

    @Test
    @DisplayName("答错：标记仍是 understood，条目被排进明天复习，账本记一次错")
    void wrongAnswerKeepsMarkAndSchedulesReview() {
        CheckView view = checkService.check(subject, entryId, false);
        assertThat(view.skipped()).isFalse();
        assertThat(view.source()).isEqualTo("embedded");
        assertThat(view.options()).hasSize(2);

        // 出题本身不落标记、不建学习记录：这个用户从没点过练习。
        assertThat(markLevel(entryId)).isNull();
        assertThat(count("SELECT COUNT(*) FROM self_assessment_checks WHERE user_id = ? AND entry_id = ?",
                subject, entryId)).isZero();
        assertThat(learningProgressCount()).isZero();

        int wrongChoice = 1 - correctChoiceOf(view.questionKey());
        AnswerResult result = checkService.answer(subject, entryId,
                new AnswerCommand(view.blockKey(), view.questionKey(), wrongChoice, 4200));

        assertThat(result.correct()).isFalse();
        assertThat(result.level()).isEqualTo(LEVEL_UNDERSTOOD);
        assertThat(result.reviewScheduled()).isTrue();
        assertThat(result.fingerprint()).isNotBlank();

        // 主观标记没有被实测结果改写。
        assertThat(markLevel(entryId)).isEqualTo(LEVEL_UNDERSTOOD);

        // 账本：一次验证、记错、判定方是服务端、耗时按上报落库。
        assertThat(count("""
                SELECT COUNT(*) FROM self_assessment_checks
                WHERE user_id = ? AND entry_id = ? AND level_at_check = ? AND block_key = ?
                  AND question_key = ? AND source = 'embedded' AND correct = 0
                  AND latency_ms = 4200 AND judged_by = 'server'
                """, subject, entryId, LEVEL_UNDERSTOOD, view.blockKey(), view.questionKey())).isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*) FROM question_attempts
                WHERE user_id = ? AND entry_id = ? AND question_key = ? AND choice_index = ? AND correct = 0
                """, subject, entryId, view.questionKey(), wrongChoice)).isEqualTo(1);
        // 两张账本记的是同一次作答：身份指纹必须一致，否则题目一改，旧统计会套到新题上。
        assertThat(count("""
                SELECT COUNT(*) FROM self_assessment_checks c
                JOIN question_attempts a
                  ON a.user_id = c.user_id AND a.entry_id = c.entry_id
                 AND a.question_key = c.question_key AND a.fingerprint = c.fingerprint
                WHERE c.user_id = ? AND c.entry_id = ?
                """, subject, entryId)).isEqualTo(1);

        // 复习排期：ensureRow 补出的那一行被 scheduleReview 拉到明天。
        assertThat(count("""
                SELECT COUNT(*) FROM learning_progress
                WHERE user_id = ? AND entry_id = ? AND review_stage = 0
                  AND review_due_at IS NOT NULL
                  AND review_due_at > UTC_TIMESTAMP(3)
                  AND review_due_at <= UTC_TIMESTAMP(3) + INTERVAL 2 DAY
                """, subject, entryId)).isEqualTo(1);
    }

    @Test
    @DisplayName("答对：只落标记，不排复习")
    void correctAnswerMarksWithoutSchedulingReview() {
        CheckView view = checkService.check(subject, entryId, false);
        AnswerResult result = checkService.answer(subject, entryId,
                new AnswerCommand(view.blockKey(), view.questionKey(),
                        correctChoiceOf(view.questionKey()), 1500));

        assertThat(result.correct()).isTrue();
        assertThat(result.reviewScheduled()).isFalse();
        assertThat(result.level()).isEqualTo(LEVEL_UNDERSTOOD);
        assertThat(markLevel(entryId)).isEqualTo(LEVEL_UNDERSTOOD);
        assertThat(count("""
                SELECT COUNT(*) FROM self_assessment_checks
                WHERE user_id = ? AND entry_id = ? AND correct = 1 AND judged_by = 'server'
                """, subject, entryId)).isEqualTo(1);
        // 学习记录被补出来了（答错时要靠它排复习），但没有到期时间。
        assertThat(count("""
                SELECT COUNT(*) FROM learning_progress
                WHERE user_id = ? AND entry_id = ? AND review_due_at IS NULL
                """, subject, entryId)).isEqualTo(1);
    }

    @Test
    @DisplayName("冷却：验证过一次后 7 天内直接跳过，force=true 可绕过")
    void cooldownSkipsSecondCheckUnlessForced() {
        CheckView first = checkService.check(subject, entryId, false);
        checkService.answer(subject, entryId, new AnswerCommand(first.blockKey(), first.questionKey(),
                correctChoiceOf(first.questionKey()), 1000));

        CheckView second = checkService.check(subject, entryId, false);
        assertThat(second.skipped()).isTrue();
        assertThat(second.reason()).isEqualTo("cooldown");
        assertThat(second.questionKey()).isNull();

        CheckView forced = checkService.check(subject, entryId, true);
        assertThat(forced.skipped()).isFalse();
        assertThat(forced.questionKey()).isNotBlank();
    }

    @Test
    @DisplayName("条目没有自带题：跳过且不落标记，前端据此直接标记")
    void entryWithoutQuizIsSkippedAndNotMarked() {
        plainEntryId = insertPublished(PLAIN_BODY);

        CheckView view = checkService.check(subject, plainEntryId, false);

        assertThat(view.skipped()).isTrue();
        assertThat(view.reason()).isEqualTo("no_question");
        assertThat(markLevel(plainEntryId)).isNull();
        assertThat(count("SELECT COUNT(*) FROM self_assessment_checks WHERE user_id = ? AND entry_id = ?",
                subject, plainEntryId)).isZero();
    }

    @Test
    @DisplayName("出题响应不含答案；原有「直接标记」入口仍可用")
    void checkResponseHasNoAnswerAndDirectMarkStillWorks() throws Exception {
        String json = mockMvc.perform(post("/api/v1/knowledge/entries/{id}/self-assessment/check", entryId)
                        .header("Authorization", token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(json).contains("\"questionKey\"").contains("\"options\"");
        assertThat(json).doesNotContain("answerIndex").doesNotContain("\"answer\"");
        assertThat(markLevel(entryId)).isNull();

        mockMvc.perform(put("/api/v1/knowledge/entries/{id}/self-assessment", entryId)
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":\"understood\"}"))
                .andExpect(status().isOk());
        assertThat(markLevel(entryId)).isEqualTo(LEVEL_UNDERSTOOD);
    }

    @Test
    @DisplayName("题目身份对不上：整笔拒绝，不留「判了分但没标记」的半截状态")
    void unknownQuestionIdentityIsRejectedAndLeavesNoState() throws Exception {
        String body = "{\"blockKey\":\"it-selfcheck\",\"questionKey\":\"it-selfcheck#9\","
                + "\"choice\":0,\"latencyMs\":10}";

        mockMvc.perform(post("/api/v1/knowledge/entries/{id}/self-assessment/check/answer", entryId)
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is4xxClientError());

        assertThat(markLevel(entryId)).isNull();
        assertThat(learningProgressCount()).isZero();
        assertThat(count("SELECT COUNT(*) FROM self_assessment_checks WHERE user_id = ? AND entry_id = ?",
                subject, entryId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM question_attempts WHERE user_id = ? AND entry_id = ?",
                subject, entryId)).isZero();
    }

    private long insertPublished(String body) {
        String title = "自评验证IT-" + System.nanoTime();
        jdbcTemplate.update("""
                INSERT INTO knowledge_entries (title, body, status, published_at)
                VALUES (?, ?, 'published', UTC_TIMESTAMP(3))
                """, title, body);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM knowledge_entries WHERE title = ?", Long.class, title);
        return id == null ? -1L : id;
    }

    private String token() {
        return TestTokens.bearer(authPort, String.valueOf(subject));
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private int learningProgressCount() {
        return count("SELECT COUNT(*) FROM learning_progress WHERE user_id = ?", subject);
    }

    private String markLevel(long id) {
        List<String> levels = jdbcTemplate.queryForList(
                "SELECT level FROM knowledge_self_assessments WHERE user_id = ? AND entry_id = ?",
                String.class, subject, id);
        return levels.isEmpty() ? null : levels.get(0);
    }

    /** 正文里写死的答案：出题只给题面，测试自己知道该选哪个才算对。 */
    private static int correctChoiceOf(String questionKey) {
        return switch (questionKey) {
            case "it-selfcheck#0" -> 0;
            case "it-selfcheck#1" -> 1;
            default -> throw new IllegalStateException("正文里没有这道题：" + questionKey);
        };
    }
}
