package io.github.xiaou61.account.internal.oauth;

import io.github.xiaou61.account.internal.support.ExpiringStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.Optional;

/**
 * 回调页与前端之间的一次性握手码（WORK-037）。
 *
 * <p><b>它解决的问题</b>：令牌在后端签发，但要交给前端。直接把 access/refresh 放进回调
 * 的跳转地址会留两个坑——refresh 有 14 天寿命却会落进浏览器历史与截图；桌面端还要跨进程传。
 *
 * <p><b>做法</b>：后端把签好的令牌与一个随机串关联存起来（60 秒），跳转地址里只放这个串。
 * 前端拿它换一次令牌。**URL 里永远不出现令牌本身**。
 *
 * <p><b>为什么还要绑定发起方</b>：只凭一个随机串，把握手码搬到另一个浏览器也能换到令牌——
 * 攻击者把自己账号的握手码发给受害者，受害者就在自己的浏览器里登进了攻击者的账号（登录
 * CSRF / 会话固定）。所以签发时同时记下一个只有"发起那次授权的那一端"才持有的随机绑定
 * （客户端保存在本地，从不进 URL），兑换时必须带回同一个绑定，否则拒绝。
 *
 * <p><b>60 秒够不够</b>：够。这中间只隔一次页面跳转；给太久反而是把"可重放的链接"留在
 * 浏览器历史里。
 */
public final class HandoffStore {

    private static final java.time.Duration TTL = OAuthConfiguration.HANDOFF_TTL;

    /** 一次交接：换给哪个账号，以及发起方绑定的 SHA-256 十六进制。 */
    private record Entry(long userId, String bindingHash) {
    }

    private final ExpiringStore<Entry> store;
    private final SecureRandom random = new SecureRandom();

    HandoffStore(int capacity, Clock clock) {
        this.store = new ExpiringStore<>(capacity, clock);
    }

    /**
     * 登记一次交接，返回放进 URL 的握手码。
     *
     * @param userId  已确认身份的账号
     * @param binding 发起方持有的随机绑定（客户端本地保存，见前端 OAuth 绑定存储）。
     *                不落进 URL，也不下发给任何第三方；这里只存它的哈希
     * @throws IllegalArgumentException 缺少绑定——没有绑定就无法防跨浏览器重放，宁可不签
     */
    public String issue(long userId, String binding) {
        if (binding == null || binding.isBlank()) {
            throw new IllegalArgumentException("缺少发起方绑定，拒绝签发握手码");
        }
        String handoff = randomToken();
        if (!store.put(handoff, new Entry(userId, sha256Hex(binding)), TTL)) {
            throw new IllegalStateException("第三方登录握手码存储已满");
        }
        return handoff;
    }

    /**
     * 校验绑定并取出、作废。
     *
     * <p>一次性是硬要求：这个码虽然只活 60 秒，但它能换到一组完整令牌，
     * 允许重放就等于给了一个可在窗口内反复使用的登录凭据。
     *
     * <p>绑定不符也按"不存在"处理，并且同样把它消耗掉（take 在比较之前）：不给任何
     * "猜错还能再试"或"这支码其实存在"的反馈。
     */
    public Optional<Long> consume(String handoff, String binding) {
        if (handoff == null || handoff.isBlank() || binding == null || binding.isBlank()) {
            return Optional.empty();
        }
        Optional<Entry> taken = store.take(handoff);
        if (taken.isEmpty()) {
            return Optional.empty();
        }
        Entry entry = taken.get();
        boolean matches = MessageDigest.isEqual(
                entry.bindingHash().getBytes(StandardCharsets.UTF_8),
                sha256Hex(binding).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            return Optional.empty();
        }
        return Optional.of(entry.userId());
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            // SHA-256 是 JDK 必备算法，走到这里说明运行环境被改坏了
            throw new IllegalStateException("当前环境不支持 SHA-256", exception);
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
