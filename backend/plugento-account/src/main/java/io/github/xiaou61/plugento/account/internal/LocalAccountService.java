package io.github.xiaou61.plugento.account.internal;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthProperties;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.SessionLogin;
import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.account.internal.persistence.AuthSessionMapper;
import io.github.xiaou61.plugento.account.internal.persistence.AuthSessionRow;
import io.github.xiaou61.plugento.account.internal.persistence.MemberRow;
import io.github.xiaou61.plugento.account.internal.persistence.MembershipMapper;
import io.github.xiaou61.plugento.account.internal.persistence.MembershipRow;
import io.github.xiaou61.plugento.account.internal.persistence.UserMapper;
import io.github.xiaou61.plugento.account.internal.persistence.UserRow;
import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.common.util.Digests;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 本地账号认证：BCrypt 口令 + 服务端不透明随机会话（只存 SHA-256 哈希，支持即时吊销与滑动过期）。 */
@Service
public class LocalAccountService implements AccountApi {

    private static final String GENERIC_FAILURE = "用户名或密码不正确";
    private static final Duration TOUCH_INTERVAL = Duration.ofSeconds(60);

    private final UserMapper userMapper;
    private final MembershipMapper membershipMapper;
    private final AuthSessionMapper authSessionMapper;
    private final AuthProperties properties;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final String dummyHash = passwordEncoder.encode("plugento-dummy-password-for-timing");
    private final SecureRandom random = new SecureRandom();

    public LocalAccountService(UserMapper userMapper,
            MembershipMapper membershipMapper,
            AuthSessionMapper authSessionMapper,
            AuthProperties properties) {
        this.userMapper = userMapper;
        this.membershipMapper = membershipMapper;
        this.authSessionMapper = authSessionMapper;
        this.properties = properties;
    }

    @Override
    @Transactional
    public SessionLogin login(String username, String password, String ip, String userAgent) {
        String name = username == null ? "" : username.trim();
        UserRow user = name.isEmpty() ? null : userMapper.findByUsername(name).orElse(null);
        boolean matched = user != null && user.passwordHash != null
                && passwordEncoder.matches(password == null ? "" : password, user.passwordHash);
        if (!matched) {
            // 账号不存在也走一次等价的 BCrypt 校验，避免响应耗时泄露账号是否存在
            passwordEncoder.matches(password == null ? "" : password, dummyHash);
            throw new UnauthenticatedException(GENERIC_FAILURE);
        }
        if (!"ACTIVE".equals(user.status)) {
            throw new UnauthenticatedException("账号不可用");
        }
        MembershipRow membership = membershipMapper.findFirstByUser(user.id)
                .orElseThrow(() -> new UnauthenticatedException("账号未加入任何工作区"));
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String sessionToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        AuthSessionRow row = new AuthSessionRow();
        row.userId = user.id;
        row.workspaceId = membership.workspaceId;
        row.tokenHash = Digests.sha256Hex(sessionToken);
        row.createdAt = now;
        row.lastSeenAt = now;
        row.expiresAt = now.plus(properties.sessionMaxTtl());
        row.ip = truncate(ip, 64);
        row.userAgent = truncate(userAgent, 500);
        authSessionMapper.insert(row);
        UserView view = new UserView(user.id, user.username, user.displayName, membership.role, membership.workspaceId);
        return new SessionLogin(sessionToken, properties.sessionMaxTtl().toSeconds(), view);
    }

    @Override
    @Transactional(noRollbackFor = UnauthenticatedException.class)
    public void logout(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            return;
        }
        authSessionMapper.findByHash(Digests.sha256Hex(sessionToken))
                .ifPresent(row -> authSessionMapper.revokeById(row.id, Instant.now()));
    }

    @Override
    public UserView me(AuthenticatedUser principal) {
        UserRow user = userMapper.findById(principal.userId())
                .orElseThrow(() -> new UnauthenticatedException("会话无效或已过期"));
        MembershipRow membership = membershipMapper.findFirstByUser(user.id)
                .orElseThrow(() -> new UnauthenticatedException("会话无效或已过期"));
        return new UserView(user.id, user.username, user.displayName, membership.role, membership.workspaceId);
    }

    @Override
    @Transactional(noRollbackFor = UnauthenticatedException.class)
    public AuthenticatedUser authenticate(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            throw new UnauthenticatedException("未登录");
        }
        Instant now = Instant.now();
        AuthSessionRow session = authSessionMapper.findByHash(Digests.sha256Hex(sessionToken))
                .orElseThrow(() -> new UnauthenticatedException("会话无效或已过期，请重新登录"));
        if (session.revokedAt != null) {
            throw new UnauthenticatedException("会话已失效，请重新登录");
        }
        if (!session.expiresAt.isAfter(now)) {
            throw new UnauthenticatedException("登录已过期，请重新登录");
        }
        if (session.lastSeenAt == null || session.lastSeenAt.plus(properties.sessionIdleTtl()).isBefore(now)) {
            authSessionMapper.revokeById(session.id, now);
            throw new UnauthenticatedException("长时间未操作，请重新登录");
        }
        UserRow user = userMapper.findById(session.userId)
                .orElseThrow(() -> new UnauthenticatedException("会话无效或已过期"));
        if (!"ACTIVE".equals(user.status)) {
            authSessionMapper.revokeById(session.id, now);
            throw new UnauthenticatedException("账号不可用");
        }
        MembershipRow membership = membershipMapper.findFirstByUser(user.id)
                .orElseThrow(() -> new UnauthenticatedException("账号未加入任何工作区"));
        if (session.lastSeenAt == null || session.lastSeenAt.plus(TOUCH_INTERVAL).isBefore(now)) {
            authSessionMapper.touch(session.id, now);
        }
        return new AuthenticatedUser(user.id, membership.workspaceId, membership.role);
    }

    @Override
    public PageResult<UserView> listMembers(long workspaceId, PageQuery query) {
        long total = membershipMapper.countMembers(workspaceId);
        List<UserView> items = membershipMapper.listMembers(workspaceId, query.size(), query.offset()).stream()
                .map(row -> new UserView(row.userId, row.username, row.displayName, row.role, workspaceId))
                .toList();
        return PageResult.of(items, total, query);
    }

    @Override
    @Transactional
    public UserView createMember(long workspaceId, String username, String password,
            String displayName, String role) {
        if (username == null || username.isBlank() || password == null || password.length() < 8) {
            throw new IllegalArgumentException("用户名不能为空，密码至少 8 位");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("显示名不能为空");
        }
        String normalizedRole = role == null ? "MEMBER" : role.trim().toUpperCase();
        if (!"ADMIN".equals(normalizedRole) && !"MEMBER".equals(normalizedRole)) {
            throw new IllegalArgumentException("角色只能是 ADMIN 或 MEMBER");
        }
        if (userMapper.findByUsername(username.trim()).isPresent()) {
            throw new IllegalArgumentException("用户名已存在");
        }
        Instant now = Instant.now();
        UserRow user = new UserRow();
        user.username = username.trim();
        user.passwordHash = passwordEncoder.encode(password);
        user.displayName = displayName.trim();
        user.status = "ACTIVE";
        user.createdAt = now;
        user.updatedAt = now;
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("用户名已存在");
        }
        MembershipRow membership = new MembershipRow();
        membership.workspaceId = workspaceId;
        membership.userId = user.id;
        membership.role = normalizedRole;
        membership.createdAt = now;
        membershipMapper.insert(membership);
        UserView view = new UserView(user.id, user.username, user.displayName, normalizedRole, workspaceId);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("workspaceId", workspaceId);
        after.put("userId", view.id());
        after.put("username", view.username());
        after.put("displayName", view.displayName());
        after.put("role", view.role());
        AuditChanges.record("member", null, after);
        return view;
    }

    @Override
    @Transactional
    public void deleteMember(long workspaceId, long userId) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("workspaceId", workspaceId);
        before.put("userId", userId);
        userMapper.findById(userId).ifPresent(user -> {
            before.put("username", user.username);
            before.put("displayName", user.displayName);
        });
        if (membershipMapper.deleteByWorkspaceAndUser(workspaceId, userId) == 0) {
            throw new IllegalArgumentException("成员不存在");
        }
        authSessionMapper.revokeByUser(userId, Instant.now());
        AuditChanges.record("member", before, null);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
