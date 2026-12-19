package io.github.xiaou61.plugento.account.internal;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.LoginResult;
import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.account.internal.persistence.MemberRow;
import io.github.xiaou61.plugento.account.internal.persistence.MembershipMapper;
import io.github.xiaou61.plugento.account.internal.persistence.MembershipRow;
import io.github.xiaou61.plugento.account.internal.persistence.RefreshTokenMapper;
import io.github.xiaou61.plugento.account.internal.persistence.RefreshTokenRow;
import io.github.xiaou61.plugento.account.internal.persistence.UserMapper;
import io.github.xiaou61.plugento.account.internal.persistence.UserRow;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.common.util.Digests;
import io.github.xiaou61.plugento.common.util.AuditChanges;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 本地账号认证：BCrypt 口令 + HS256 access JWT + 不透明 refresh 哈希链。 */
@Service
public class LocalAccountService implements AccountApi {

    private static final String GENERIC_FAILURE = "用户名或密码不正确";

    private final UserMapper userMapper;
    private final MembershipMapper membershipMapper;
    private final RefreshTokenMapper refreshTokenMapper;
    private final JwtTokenService jwtTokenService;
    private final AuthProperties properties;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final String dummyHash = passwordEncoder.encode("plugento-dummy-password-for-timing");
    private final SecureRandom random = new SecureRandom();

    public LocalAccountService(UserMapper userMapper,
            MembershipMapper membershipMapper,
            RefreshTokenMapper refreshTokenMapper,
            JwtTokenService jwtTokenService,
            AuthProperties properties) {
        this.userMapper = userMapper;
        this.membershipMapper = membershipMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.jwtTokenService = jwtTokenService;
        this.properties = properties;
    }

    @Override
    @Transactional
    public LoginResult login(String username, String password) {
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
        return issueTokens(user, membership, UUID.randomUUID().toString());
    }

    @Override
    @Transactional(noRollbackFor = UnauthenticatedException.class)
    public LoginResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthenticatedException("缺少刷新令牌");
        }
        RefreshTokenRow stored = refreshTokenMapper.findByHash(Digests.sha256Hex(refreshToken))
                .orElseThrow(() -> new UnauthenticatedException("登录已失效，请重新登录"));
        Instant now = Instant.now();
        if (stored.revokedAt != null) {
            // 重用检测：已作废的 refresh 再次出现 → 吊销整条链
            refreshTokenMapper.revokeFamily(stored.familyId, now);
            throw new UnauthenticatedException("检测到登录令牌被重复使用，已终止该会话，请重新登录");
        }
        if (!stored.expiresAt.isAfter(now)) {
            throw new UnauthenticatedException("登录已过期，请重新登录");
        }
        if (refreshTokenMapper.revokeById(stored.id, now) == 0) {
            refreshTokenMapper.revokeFamily(stored.familyId, now);
            throw new UnauthenticatedException("检测到登录令牌被重复使用，已终止该会话，请重新登录");
        }
        UserRow user = userMapper.findById(stored.userId)
                .orElseThrow(() -> new UnauthenticatedException("登录已失效，请重新登录"));
        MembershipRow membership = membershipMapper.findFirstByUser(user.id)
                .orElseThrow(() -> new UnauthenticatedException("账号未加入任何工作区"));
        return issueTokens(user, membership, stored.familyId);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenMapper.findByHash(Digests.sha256Hex(refreshToken))
                .ifPresent(token -> refreshTokenMapper.revokeFamily(token.familyId, Instant.now()));
    }

    @Override
    public UserView me(AuthenticatedUser principal) {
        UserRow user = userMapper.findById(principal.userId())
                .orElseThrow(() -> new UnauthenticatedException("令牌无效或已过期"));
        MembershipRow membership = membershipMapper.findFirstByUser(user.id)
                .orElseThrow(() -> new UnauthenticatedException("令牌无效或已过期"));
        return new UserView(user.id, user.username, user.displayName, membership.role, membership.workspaceId);
    }

    @Override
    public AuthenticatedUser authenticate(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new UnauthenticatedException("未登录");
        }
        return jwtTokenService.decode(accessToken);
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
        AuditChanges.record("member", before, null);
    }

    private LoginResult issueTokens(UserRow user, MembershipRow membership, String familyId) {
        String accessToken = jwtTokenService.issue(user.id, membership.workspaceId, membership.role);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        RefreshTokenRow row = new RefreshTokenRow();
        row.userId = user.id;
        row.tokenHash = Digests.sha256Hex(refreshToken);
        row.familyId = familyId;
        row.expiresAt = now.plus(properties.refreshTtl());
        row.createdAt = now;
        refreshTokenMapper.insert(row);
        UserView view = new UserView(user.id, user.username, user.displayName, membership.role, membership.workspaceId);
        return new LoginResult(accessToken, refreshToken, properties.tokenTtl().toSeconds(), view);
    }
}
