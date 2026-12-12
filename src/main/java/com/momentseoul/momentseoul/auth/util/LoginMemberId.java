package com.momentseoul.momentseoul.auth.util;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@AuthenticationPrincipal(
        expression = "#this instanceof T(org.springframework.security.oauth2.jwt.Jwt) ? T(java.lang.Long).parseLong(subject) : null"
)
public @interface LoginMemberId {
}
