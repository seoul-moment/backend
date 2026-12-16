package com.momentseoul.momentseoul.global.swagger;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.lang.reflect.Method;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.method.HandlerMethod;

class ApiErrorCodeOperationCustomizerTest {

    private final ApiErrorCodeOperationCustomizer customizer = new ApiErrorCodeOperationCustomizer();

    @Test
    @DisplayName("ControllerDoc 인터페이스 메서드에 선언된 @ApiErrorCodes를 읽어 상태코드별로 그룹핑하고 에러 JSON 예시를 생성한다.")
    void customize_interfaceApiErrorCodes_generatesGroupedErrorResponses() throws Exception {
        // given
        Method method = SampleController.class.getMethod("upload");
        HandlerMethod handlerMethod = new HandlerMethod(new SampleController(), method);
        Operation operation = new Operation().responses(
                new ApiResponses().addApiResponse("200", new ApiResponse().description("성공"))
        );

        // when
        Operation customized = customizer.customize(operation, handlerMethod);

        // then
        ApiResponses responses = customized.getResponses();
        assertThat(responses).containsKeys("200", "400", "401", "500");

        ApiResponse badRequest = responses.get("400");
        assertThat(badRequest.getDescription())
                .contains(ImageError.EMPTY_FILE.getCode())
                .contains(ImageError.UNSUPPORTED_FORMAT.getCode());

        Map<String, Example> badRequestExamples = badRequest.getContent()
                .get(MediaType.APPLICATION_JSON_VALUE)
                .getExamples();
        assertThat(badRequestExamples).containsOnlyKeys(
                ImageError.EMPTY_FILE.getCode(),
                ImageError.UNSUPPORTED_FORMAT.getCode()
        );

        @SuppressWarnings("unchecked")
        Map<String, Object> emptyFileValue = (Map<String, Object>) badRequestExamples
                .get(ImageError.EMPTY_FILE.getCode())
                .getValue();
        assertThat(emptyFileValue.get("result")).isEqualTo("ERROR");
        assertThat(emptyFileValue.get("data")).isNull();
        @SuppressWarnings("unchecked")
        Map<String, Object> errorBody = (Map<String, Object>) emptyFileValue.get("error");
        assertThat(errorBody.get("code")).isEqualTo(ImageError.EMPTY_FILE.getCode());
        assertThat(errorBody.get("message")).isEqualTo(ImageError.EMPTY_FILE.getMessage());

        ApiResponse unauthorized = responses.get("401");
        assertThat(unauthorized.getContent().get(MediaType.APPLICATION_JSON_VALUE).getExamples())
                .containsOnlyKeys(CommonError.UNAUTHORIZED.getCode());
    }

    @Test
    @DisplayName("@ApiErrorCodes에 중복된 에러 코드가 선언되어도 예시는 한 번만 생성된다.")
    void customize_duplicateErrorCodes_deduplicatesExamples() throws Exception {
        // given
        Method method = SampleController.class.getMethod("duplicated");
        HandlerMethod handlerMethod = new HandlerMethod(new SampleController(), method);
        Operation operation = new Operation().responses(new ApiResponses());

        // when
        Operation customized = customizer.customize(operation, handlerMethod);

        // then
        Map<String, Example> examples = customized.getResponses()
                .get("400")
                .getContent()
                .get(MediaType.APPLICATION_JSON_VALUE)
                .getExamples();
        assertThat(examples).hasSize(1).containsOnlyKeys(ImageError.EMPTY_FILE.getCode());
    }

    @Test
    @DisplayName("@ApiErrorCodes가 없는 메서드는 기존 응답을 변경하지 않는다.")
    void customize_withoutAnnotation_leavesOperationUnchanged() throws Exception {
        // given
        Method method = SampleController.class.getMethod("plain");
        HandlerMethod handlerMethod = new HandlerMethod(new SampleController(), method);
        Operation operation = new Operation().responses(
                new ApiResponses().addApiResponse("200", new ApiResponse().description("성공"))
        );

        // when
        Operation customized = customizer.customize(operation, handlerMethod);

        // then
        assertThat(customized.getResponses()).containsOnlyKeys("200");
    }

    interface SampleControllerDoc {

        @ApiErrorCodes(
                image = {ImageError.EMPTY_FILE, ImageError.UNSUPPORTED_FORMAT, ImageError.UPLOAD_FAILED},
                common = {CommonError.UNAUTHORIZED}
        )
        void upload();

        @ApiErrorCodes(image = {ImageError.EMPTY_FILE, ImageError.EMPTY_FILE})
        void duplicated();

        void plain();
    }

    static class SampleController implements SampleControllerDoc {

        @Override
        public void upload() {
        }

        @Override
        public void duplicated() {
        }

        @Override
        public void plain() {
        }
    }
}
