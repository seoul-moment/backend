package com.momentseoul.momentseoul.global.swagger;

import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiErrorCodes {

    CommonError[] common() default {};

    MemberError[] member() default {};

    ZoneError[] zone() default {};

    PostError[] post() default {};

    CommentError[] comment() default {};

    ImageError[] image() default {};

    AiError[] ai() default {};
}