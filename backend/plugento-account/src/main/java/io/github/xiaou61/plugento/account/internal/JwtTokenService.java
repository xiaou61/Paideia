package io.github.xiaou61.plugento.account.internal;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/** 自签 HS256 JWT：claims 含 sub=userId、role、wid=workspaceId；签发与校验只有这一份实现。 */
@Component
public class JwtTokenService {

    public static final String ROLE_CLAIM = "role";
    public static final String WORKSPACE_CLAIM = "wid";
    private static final Set<String> KNOWN_ROLES = Set.of("ADMIN", "MEMBER");

    private final AuthProperties properties;
    private final NimbusJwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtTokenService(AuthProperties properties) {
        this.properties = properties;
        SecretKey key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256).build();
        jwtDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        this.decoder = jwtDecoder;
    }

    public String issue(long userId, long workspaceId, String role) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(properties.tokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .claim(ROLE_CLAIM, role)
                .claim(WORKSPACE_CLAIM, workspaceId)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    public AuthenticatedUser decode(String token) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (RuntimeException e) {
            throw new UnauthenticatedException("令牌无效或已过期");
        }
        String subject = jwt.getSubject();
        String role = jwt.getClaimAsString(ROLE_CLAIM);
        Long workspaceId = jwt.getClaim(WORKSPACE_CLAIM);
        if (subject == null || role == null || workspaceId == null || !KNOWN_ROLES.contains(role)) {
            throw new UnauthenticatedException("令牌无效或已过期");
        }
        try {
            return new AuthenticatedUser(Long.parseLong(subject), workspaceId, role);
        } catch (NumberFormatException e) {
            throw new UnauthenticatedException("令牌无效或已过期");
        }
    }
}
