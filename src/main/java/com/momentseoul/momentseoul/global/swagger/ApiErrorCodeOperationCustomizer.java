package com.momentseoul.momentseoul.global.swagger;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import com.momentseoul.momentseoul.global.response.ResultType;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

public class ApiErrorCodeOperationCustomizer implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        ApiErrorCodes annotation = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(),
                ApiErrorCodes.class
        );
        if (annotation == null) {
            return operation;
        }

        List<ErrorCode> errorCodes = extractErrorCodes(annotation);
        if (errorCodes.isEmpty()) {
            return operation;
        }

        Map<Integer, List<ErrorCode>> groupedByStatus = new TreeMap<>();
        for (ErrorCode errorCode : errorCodes) {
            groupedByStatus
                    .computeIfAbsent(errorCode.getStatus().value(), key -> new ArrayList<>())
                    .add(errorCode);
        }

        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }

        for (Map.Entry<Integer, List<ErrorCode>> entry : groupedByStatus.entrySet()) {
            String statusCode = String.valueOf(entry.getKey());
            responses.addApiResponse(statusCode, buildErrorApiResponse(entry.getValue()));
        }
        return operation;
    }

    private List<ErrorCode> extractErrorCodes(ApiErrorCodes annotation) {
        Set<ErrorCode> collected = new LinkedHashSet<>();
        for (Method method : ApiErrorCodes.class.getDeclaredMethods()) {
            if (!method.getReturnType().isArray()
                    || !ErrorCode.class.isAssignableFrom(method.getReturnType().getComponentType())) {
                continue;
            }
            try {
                ErrorCode[] values = (ErrorCode[]) method.invoke(annotation);
                if (values != null) {
                    for (ErrorCode value : values) {
                        if (value != null) {
                            collected.add(value);
                        }
                    }
                }
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("@ApiErrorCodes 속성을 읽는 중 오류가 발생했습니다.", e);
            }
        }
        return List.copyOf(collected);
    }

    private ApiResponse buildErrorApiResponse(List<ErrorCode> errorCodes) {
        String description = errorCodes.stream()
                .map(errorCode -> errorCode.getCode() + " - " + errorCode.getMessage())
                .collect(Collectors.joining(" / "));

        MediaType mediaType = new MediaType().schema(buildErrorResponseSchema());
        for (ErrorCode errorCode : errorCodes) {
            Example example = new Example()
                    .summary(errorCode.getCode() + " - " + errorCode.getMessage())
                    .value(buildErrorExampleValue(errorCode));
            mediaType.addExamples(errorCode.getCode(), example);
        }

        Content content = new Content()
                .addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE, mediaType);

        return new ApiResponse()
                .description(description)
                .content(content);
    }

    private Schema<?> buildErrorResponseSchema() {
        Schema<?> errorSchema = new ObjectSchema()
                .addProperty("code", new StringSchema())
                .addProperty("message", new StringSchema())
                .addProperty("data", new ObjectSchema().nullable(true));

        return new ObjectSchema()
                .addProperty("result", new StringSchema()._enum(List.of(ResultType.ERROR.name())))
                .addProperty("data", new ObjectSchema().nullable(true))
                .addProperty("error", errorSchema);
    }

    private Map<String, Object> buildErrorExampleValue(ErrorCode errorCode) {
        Map<String, Object> errorBody = new LinkedHashMap<>();
        errorBody.put("code", errorCode.getCode());
        errorBody.put("message", errorCode.getMessage());
        errorBody.put("data", null);

        Map<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("result", ResultType.ERROR.name());
        responseBody.put("data", null);
        responseBody.put("error", errorBody);
        return responseBody;
    }
}
