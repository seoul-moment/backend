package com.momentseoul.momentseoul.auth.service;

import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.auth.controller.dto.response.TokenReissueResponse;
import com.momentseoul.momentseoul.auth.infrastructure.AccessTokenBlacklistRepository;
import com.momentseoul.momentseoul.auth.infrastructure.RefreshTokenRepository;
import com.momentseoul.momentseoul.auth.jwt.JwtProperties;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenBlacklistRepository accessTokenBlacklistRepository;
    private final JwtProperties jwtProperties;

    public LoginResponse login(String email, String rawPassword) {
        if (email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            throw new CoreException(MemberError.INVALID_CREDENTIALS);
        }

        Member member = memberMapper.findByEmail(email)
                .filter(Member::isActive)
                .filter(found -> passwordEncoder.matches(rawPassword, found.getPassword()))
                .orElseThrow(() -> new CoreException(MemberError.INVALID_CREDENTIALS));

        Long memberId = member.getMemberId();
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String refreshToken = jwtTokenProvider.issueRefreshToken(memberId);
        refreshTokenRepository.save(memberId, refreshToken, jwtProperties.refreshTokenValidity());
        return new LoginResponse(accessToken, refreshToken);
    }

    public TokenReissueResponse reissue(String refreshToken) {
        Long memberId = extractMemberIdFromRefreshToken(refreshToken);

        String newAccessToken = jwtTokenProvider.issueAccessToken(memberId);
        String newRefreshToken = jwtTokenProvider.issueRefreshToken(memberId);
        boolean rotated = refreshTokenRepository.rotate(
                memberId,
                refreshToken,
                newRefreshToken,
                jwtProperties.refreshTokenValidity()
        );
        if (!rotated) {
            throw new CoreException(CommonError.UNAUTHORIZED);
        }
        return new TokenReissueResponse(newAccessToken, newRefreshToken);
    }

    public void logout(Long memberId, String accessTokenJti, Duration accessTokenRemainingValidity) {
        refreshTokenRepository.deleteByMemberId(memberId);
        accessTokenBlacklistRepository.blacklist(accessTokenJti, accessTokenRemainingValidity);
    }

    private Long extractMemberIdFromRefreshToken(String refreshToken) {
        try {
            Jwt jwt = jwtTokenProvider.decodeRefreshToken(refreshToken);
            return jwtTokenProvider.extractMemberId(jwt);
        } catch (JwtException e) {
            throw new CoreException(CommonError.UNAUTHORIZED);
        }
    }
}
