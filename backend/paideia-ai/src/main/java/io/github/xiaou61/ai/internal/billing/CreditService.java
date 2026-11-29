package io.github.xiaou61.ai.internal.billing;

import io.github.xiaou61.platform.BizException;
import io.github.xiaou61.platform.PageQuery;
import io.github.xiaou61.platform.PageResult;
import io.github.xiaou61.platform.ErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 积分的预扣、结算与调整（WORK-009）。
 *
 * <p><b>为什么是"先预留、后结算"而不是"调完再扣"</b>：纯后扣在并发下必然超扣——多个请求各自
 * 读到"余额够"，最后一个把余额扣成负数。预留用的是一条带 {@code balance >= ?} 的原子 UPDATE，
 * 影响行数就是判据（AC-004）。
 *
 * <p><b>扣减失败一律不发起上游请求</b>（REQ-006）：预留在调用之前同步完成，失败就直接抛
 * {@link ErrorCode#INSUFFICIENT_CREDITS}，界面据此给可操作提示。
 *
 * <p><b>流水只记净额（2026-10-16 用户要求的改动）</b>：预留是**实现细节**，不该出现在用户看的
 * 历史里。所以预留只动余额、**不写流水**；一次调用在流水里就是**一行**（真实消耗多少就写多少）。
 * 代价与补偿：崩在"预留后、结算前"的那笔不再有 {@code RESERVE} 行可查，改由**不变式
 * 「余额 == 初始余额 + 流水求和」是否成立**来发现——正常路径下这个等式严格成立，
 * 不成立就说明有一笔未结算的预留（见 {@code design.md} §12 的已知缺口 1）。
 *
 * <p><b>账面永远不为负</b>：所有扣减都走带条件的 UPDATE；真的扣不动时**不扣**，把差额写进
 * 流水备注留痕，而不是让余额变负或抛错把已经产生的回答吞掉。
 */
@Service
public class CreditService {

    private static final Logger log = LoggerFactory.getLogger(CreditService.class);

    /** 明细/审计一次最多返回多少行。量级是"调用次数"，先给足；真不够再做分页。 */
    private static final int LIST_LIMIT = 200;

    private final CreditAccountMapper accounts;
    private final CreditLedgerMapper ledger;
    private final CreditReservationMapper reservations;
    private final BillingProperties billing;
    private final MeterRegistry metrics;

    CreditService(CreditAccountMapper accounts, CreditLedgerMapper ledger, CreditReservationMapper reservations,
                  BillingProperties billing, MeterRegistry metrics) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.reservations = reservations;
        this.billing = billing;
        this.metrics = metrics;
    }

    /** 对外的流水行。 */
    public record LedgerRow(long id, long userId, long delta, String kind, String model,
                            Integer inputTokens, Integer outputTokens, Long refMessageId,
                            Long operatorUserId, String note, Instant createdAt) {

        static LedgerRow of(CreditLedger row) {
            return new LedgerRow(row.getId(), row.getUserId(), row.getDelta(), row.getKind(), row.getModel(),
                    row.getInputTokens(), row.getOutputTokens(), row.getRefMessageId(),
                    row.getOperatorUserId(), row.getNote(), row.getCreatedAt());
        }
    }

    /**
     * 一轮调用的预约凭据（WORK-092 TASK-005）。{@code roundId} 是幂等键，{@code amount} 是已从余额
     * 扣下的预扣额。结算 / 退回都带着它，保证「同一轮」无论重试多少次只落一次账。
     */
    public record Reservation(String roundId, long userId, long amount) {
    }

    public boolean enabled() {
        return billing.isEnabled();
    }

    public long balance(long userId) {
        Long balance = accounts.findBalance(userId);
        return balance == null ? 0 : balance;
    }

    /**
     * 一次调用的预留额。
     *
     * <p>ponytail: 不引入 tokenizer 去精确预算——那是一个新依赖，而预留只为"并发时不超扣"服务。
     * 代价是余额会被短暂多占（毫秒级，结算立即归还）。真出现"并发下余额被占住导致误拒"的实测，
     * 再改成"按上一次同类调用的用量滑动平均"。
     */
    public long estimate() {
        return Math.max(1, Math.round(billing.getMaxCreditsPerCall() * billing.getReserveFactor()));
    }

    /**
     * 预留：从余额里先扣掉预留额。
     *
     * <p>**只动余额、不写流水**（见类注释）：它是实现细节，不是一次发生的交易。
     *
     * @return 实际预留的额度（调用方要把它带回来做结算）
     * @throws BizException {@link ErrorCode#INSUFFICIENT_CREDITS} 余额不足；**此时尚未发起任何上游请求**
     */
    @Transactional
    public long reserve(long userId, long amount) {
        if (!billing.isEnabled()) {
            return 0;
        }
        if (amount <= 0) {
            return 0;
        }
        if (accounts.deductIfEnough(userId, amount) == 0) {
            throw new BizException(ErrorCode.INSUFFICIENT_CREDITS,
                    "积分不足，本次需要预留 " + amount + " 分（当前 " + balance(userId) + " 分）。"
                            + "当前没有自动充值，请联系管理员。");
        }
        return amount;
    }

    /**
     * 带预约的预留（WORK-092 TASK-005）：扣余额与写预约记录**在同一事务**内完成。
     *
     * <p>与 {@link #reserve} 的区别：这里留下一条 {@code RESERVED} 预约（带唯一 {@code roundId}），
     * 于是「预留后、结算前」若进程中断，恢复任务能凭这条记录把预扣额退回。{@link #reserve} 保留给
     * 其余尚未迁移的 AI 路径，行为不变（只扣余额、不留痕）。
     *
     * @return 预约凭据；未启用计费或金额为 0 时返回 {@code amount=0} 的空预约（无副作用）
     */
    @Transactional
    public Reservation reserveRound(long userId, long amount) {
        if (!billing.isEnabled() || amount <= 0) {
            return new Reservation(null, userId, 0);
        }
        if (accounts.deductIfEnough(userId, amount) == 0) {
            throw new BizException(ErrorCode.INSUFFICIENT_CREDITS,
                    "积分不足，本次需要预留 " + amount + " 分（当前 " + balance(userId) + " 分）。"
                            + "当前没有自动充值，请联系管理员。");
        }
        CreditReservation row = new CreditReservation();
        row.setRoundId(UUID.randomUUID().toString());
        row.setUserId(userId);
        row.setAmount(amount);
        row.setStatus(CreditReservation.STATUS_RESERVED);
        reservations.insert(row);
        return new Reservation(row.getRoundId(), userId, amount);
    }

    /**
     * 按预约结算（WORK-092 TASK-005）：对 {@code roundId} 幂等——只有仍处于 {@code RESERVED} 的那一次
     * 会真正补退/补扣并写结算流水，之后重复调用直接返回 0。
     *
     * <p>整个「读取预约（行锁）→ 余额调整 → 写流水 → 置终态」在同一事务：任何一步失败都整体回滚，
     * 预约仍停在 {@code RESERVED}，交给恢复任务兜底，绝不会出现「钱扣了、流水没写」的中间态。
     */
    @Transactional
    public int settleRound(Reservation reservation, String model, Integer inputTokens, Integer outputTokens,
                           Long refMessageId) {
        return settleRound(reservation.userId(), reservation.roundId(), reservation.amount(),
                CreditLedger.KIND_SETTLE, model, inputTokens, outputTokens, refMessageId);
    }

    @Transactional
    public int settleRound(long userId, String roundId, long reserved, String kind, String model,
                           Integer inputTokens, Integer outputTokens, Long refMessageId) {
        if (!billing.isEnabled() || reserved <= 0) {
            return 0;
        }
        // roundId 与 reserved 来自两个独立入参：reserveRound 在「计费关闭 / amount<=0」时给的正是
        // (null, 0) 这个组合，但公共重载允许调用方自行拼参数。roundId 为 null 时 lockByRoundId 走
        // `WHERE round_id = NULL`——永不匹配、静默返回 0，于是「钱预扣了、结算流水没写」这种漏账
        // 没有任何痕迹。这里显式拦下并留痕。
        if (roundId == null) {
            log.warn("ai.credit.settle_round.missing_round_id userId={} reserved={} kind={}",
                    userId, reserved, kind);
            return 0;
        }
        CreditReservation row = reservations.lockByRoundId(roundId);
        if (row == null || !CreditReservation.STATUS_RESERVED.equals(row.getStatus())) {
            return 0;
        }
        int charged = settleAs(userId, reserved, kind, model, inputTokens, outputTokens, refMessageId, roundId);
        reservations.complete(row.getId(), CreditReservation.STATUS_SETTLED, refMessageId, null);
        return charged;
    }

    /**
     * 按预约全额退回（WORK-092 TASK-005）：同样对 {@code roundId} 幂等，只退仍在 {@code RESERVED} 的那一次。
     */
    @Transactional
    public void refundRound(Reservation reservation, Long refMessageId, String note) {
        refundRound(reservation.userId(), reservation.roundId(), refMessageId, note);
    }

    @Transactional
    public void refundRound(long userId, String roundId, Long refMessageId, String note) {
        if (!billing.isEnabled()) {
            return;
        }
        CreditReservation row = reservations.lockByRoundId(roundId);
        if (row == null || !CreditReservation.STATUS_RESERVED.equals(row.getStatus())) {
            return;
        }
        accounts.add(row.getUserId(), row.getAmount());
        reservations.complete(row.getId(), CreditReservation.STATUS_REFUNDED, refMessageId, note);
        log.info("ai.credit.refunded roundId={} userId={} amount={} reason={}",
                roundId, row.getUserId(), row.getAmount(), note);
    }

    /**
     * 超时仍停在 {@code RESERVED} 的预约（恢复任务用）。只读快照，真正退由 {@link #refundRound} 加锁幂等完成。
     */
    public List<Reservation> staleReservations(Duration timeout, int limit) {
        Instant before = Instant.now().minus(timeout);
        return reservations.findStaleReserved(before, Math.max(1, limit)).stream()
                .map(row -> new Reservation(row.getRoundId(), row.getUserId(), row.getAmount()))
                .toList();
    }

    /**
     * 结算：按**实际用量**算出该扣多少，与预留的差额补退；流水只写**一行净额**。
     *
     * <p>三步：
     * <ol>
     *   <li>折算并**截到单次上限**（REQ-010）；</li>
     *   <li>实际 &lt; 预留 → 退还差额（常态）；实际 &gt; 预留 → 补扣差额，补不动就**不扣**、
     *       差额写进备注留痕（账面永不为负）；</li>
     *   <li>把**真实扣掉的那一笔**写成一行 {@code SETTLE}。净额为 0 时不写行——
     *       "没有消耗"就是没有流水。</li>
     * </ol>
     *
     * <p>用量为 {@code null}（上游没给）时按 0 计——**退还全部预留**，于是净额为 0、不写流水：
     * 没有依据就不该扣。
     */
    @Transactional
    public int settle(long userId, long reserved, String model, Integer inputTokens, Integer outputTokens,
                      Long refMessageId) {
        return settleAs(userId, reserved, CreditLedger.KIND_SETTLE, model, inputTokens, outputTokens, refMessageId, null);
    }

    /**
     * 面试点评的结算（WORK-010）。
     *
     * <p>种类单独记：一场面试里点评是单次最贵的一笔（要读整场对话），与逐轮对话混成一类之后，
     * 用户无法回答"这次面试到底花在哪"。
     */
    @Transactional
    public int settleInterviewReview(long userId, long reserved, String model,
                                     Integer inputTokens, Integer outputTokens, Long refMessageId) {
        return settleAs(userId, reserved, CreditLedger.KIND_INTERVIEW_REVIEW, model, inputTokens, outputTokens, refMessageId, null);
    }

    /**
     * 简历相关调用的结算（WORK-018）。
     *
     * <p>解析 / 分析 / 提案三次调用共用一个种类：它们在用户眼里是"改简历"这一件事，
     * 拆成三种只会让账目更难读。三次各自的用量仍在流水行里（模型 + 输入 + 输出 token）。
     */
    @Transactional
    public int settleResume(long userId, long reserved, String model,
                            Integer inputTokens, Integer outputTokens, Long refMessageId) {
        return settleAs(userId, reserved, CreditLedger.KIND_RESUME, model, inputTokens, outputTokens, refMessageId, null);
    }

    /**
     * 训练营出卷/复测的结算（WORK-029）。
     *
     * <p>种类单独记（{@code CAMP}）：一个营至少两笔调用（诊断 + 复测），与简历混成一类之后，
     * 用户没法回答"这个营到底花了多少"。
     */
    @Transactional
    public int settleCamp(long userId, long reserved, String model,
                          Integer inputTokens, Integer outputTokens, Long refMessageId) {
        return settleAs(userId, reserved, CreditLedger.KIND_CAMP, model, inputTokens, outputTokens, refMessageId, null);
    }

    /** 复习出题的结算（WORK-034）：与训练营同一套预留/结算，只是流水种类分开。 */
    @Transactional
    public int settleReview(long userId, long reserved, String model,
                            Integer inputTokens, Integer outputTokens) {
        return settleAs(userId, reserved, CreditLedger.KIND_REVIEW, model, inputTokens, outputTokens, null, null);
    }

    /**
     * 运维诊断的结算（WORK-042）。系统触发的调用没有 ref_message_id——它不产生会话消息；
     * 混进 SETTLE 会让对账时出现"一笔没有对应消息的扣费"。
     */
    @Transactional
    public int settleOpsDiagnosis(long userId, long reserved, String model,
                                  Integer inputTokens, Integer outputTokens) {
        return settleAs(userId, reserved, CreditLedger.KIND_OPS_DIAGNOSIS, model, inputTokens, outputTokens, null, null);
    }

    /**
     * 结算的公共实现。
     *
     * <p>返回**真正扣掉的那一笔**（WORK-022）：观测要记"这一轮花了多少"，
     * 而那是结算算出来的，调用方原先只知道自己预留了多少。返回 0 表示没扣。
     */
    private int settleAs(long userId, long reserved, String kind, String model,
                         Integer inputTokens, Integer outputTokens, Long refMessageId, String roundId) {
        if (!billing.isEnabled() || reserved <= 0) {
            return 0;
        }
        long actual = Math.min(
                billing.creditsFor(model, orZero(inputTokens), orZero(outputTokens)),
                billing.getMaxCreditsPerCall());

        long deducted = reserved;
        String note = null;
        if (actual < reserved) {
            accounts.add(userId, reserved - actual);
            deducted = actual;
        } else if (actual > reserved) {
            long excess = actual - reserved;
            if (accounts.deductIfEnough(userId, excess) == 1) {
                deducted = actual;
            } else {
                log.warn("ai.credit.settle_shortfall userId={} reserved={} actual={}", userId, reserved, actual);
                metrics.counter("paideia.credit.settlement.shortfall").increment();
                note = "余额不足以补扣差额 " + excess + " 分";
            }
        }
        if (deducted > 0) {
            write(userId, -deducted, kind, model, inputTokens, outputTokens, refMessageId, null, note, roundId);
        }
        return (int) Math.max(deducted, 0);
    }

    /**
     * 全额退还：上游一轮都没返回用量、或这次调用根本没发生。
     *
     * <p>**不写流水**：净额为零——余额回到预留前的样子，就没有"发生过一笔交易"这回事。
     * 调用失败这件事本身在 SSE 与日志里可见，不需要在账本上留一条金额为 0 的行。
     */
    @Transactional
    public void refund(long userId, long reserved, Long refMessageId, String note) {
        if (!billing.isEnabled() || reserved <= 0) {
            return;
        }
        accounts.add(userId, reserved);
        log.info("ai.credit.refunded userId={} reserved={} reason={}", userId, reserved, note);
    }

    /**
     * 外部 MCP 问答的结算（WORK-019）。
     *
     * <p>种类单独记（{@code MCP_ASK}）：外部调用不产生会话消息，也**没有 ref_message_id**——
     * 与对话混成一类之后，用户对账时会发现"一笔没有对应消息的扣费"，那正是需要解释的地方。
     */
    @Transactional
    public int settleExternalAsk(long userId, long reserved, String model,
                                 Integer inputTokens, Integer outputTokens) {
        return settleAs(userId, reserved, CreditLedger.KIND_MCP_ASK, model, inputTokens, outputTokens, null, null);
    }

    /**
     * 管理员调整。
     *
     * @return 调整后的余额
     * @throws BizException 扣减时余额不足、或数量为 0
     */
    @Transactional
    public long adjust(long userId, long delta, long operatorUserId, String note) {
        if (delta == 0) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT, "调整数量不能为 0");
        }
        if (delta > 0) {
            accounts.add(userId, delta);
        } else if (accounts.deductIfEnough(userId, -delta) == 0) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT,
                    "该用户余额不足以扣减 " + (-delta) + " 分（当前 " + balance(userId) + " 分）");
        }
        write(userId, delta, CreditLedger.KIND_ADJUST, null, null, null, null, operatorUserId, note, null);
        return balance(userId);
    }

    /** 本人明细。 */
    public List<LedgerRow> listForUser(long userId, int limit) {
        return ledger.listByUser(userId, clamp(limit)).stream().map(LedgerRow::of).toList();
    }

    /** 管理端审计：全平台最近的流水。 */
    public List<LedgerRow> auditRecent(int limit) {
        return ledger.listRecent(clamp(limit)).stream().map(LedgerRow::of).toList();
    }

    /** 管理端审计的分页结果。 */
    public PageResult<LedgerRow> auditPage(Long userId, String kind,
                                           java.time.Instant from, java.time.Instant to,
                                           PageQuery page) {
        String kindFilter = kind == null || kind.isBlank() ? null : kind.trim();
        long total = ledger.countAudit(userId, kindFilter, from, to);
        if (total == 0L) {
            return PageResult.of(0L, page, List.of());
        }
        return PageResult.of(total, page, ledger
                .pageAudit(userId, kindFilter, from, to, page.limit(), page.offset())
                .stream().map(LedgerRow::of).toList());
    }

    private static int clamp(int limit) {
        return limit <= 0 ? LIST_LIMIT : Math.min(limit, LIST_LIMIT);
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private void write(long userId, long delta, String kind, String model, Integer inputTokens,
                       Integer outputTokens, Long refMessageId, Long operatorUserId, String note, String roundId) {
        CreditLedger row = new CreditLedger();
        row.setUserId(userId);
        row.setDelta(delta);
        row.setKind(kind);
        row.setModel(model);
        row.setInputTokens(inputTokens);
        row.setOutputTokens(outputTokens);
        row.setRefMessageId(refMessageId);
        row.setOperatorUserId(operatorUserId);
        row.setNote(note);
        row.setRoundId(roundId);
        ledger.insert(row);
    }
}
