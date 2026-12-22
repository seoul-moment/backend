package com.momentseoul.momentseoul.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.support.ServiceTest;
import com.openai.errors.InternalServerException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.audio.tts.TextToSpeechModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.moderation.ModerationModel;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@ServiceTest
@RequiredArgsConstructor
class GmsChatModelTest {

    private static final HttpServer GMS_SERVER = startGmsServer();
    private static final List<GmsRequest> REQUESTS = new CopyOnWriteArrayList<>();
    private static volatile int responseStatus;

    private final ChatModel chatModel;
    private final ApplicationContext applicationContext;

    @DynamicPropertySource
    static void gmsProperties(DynamicPropertyRegistry registry) {
        registry.add("GMS_KEY", () -> "test-gms-key");
        registry.add("GMS_BASE_URL", () -> "http://localhost:" + GMS_SERVER.getAddress().getPort() + "/gmsapi/v1");
        registry.add("GMS_CHAT_MODEL", () -> "test-model");
        registry.add("GMS_REASONING_EFFORT", () -> "medium");
    }

    @BeforeEach
    void resetGmsServer() {
        REQUESTS.clear();
        responseStatus = 200;
    }

    @AfterAll
    static void stopGmsServer() {
        GMS_SERVER.stop(0);
    }

    @Test
    @DisplayName("채팅 모델을 호출하면 환경변수로 지정한 주소·키·모델·추론 강도로 GMS에 요청하고 답변을 반환한다.")
    void call_success_usesGmsEnvironmentVariables() {
        // given
        String question = "안녕하세요";

        // when
        String answer = chatModel.call(question);

        // then
        assertThat(answer).isEqualTo("반갑습니다");
        assertThat(REQUESTS).singleElement().satisfies(request -> {
            assertThat(request.path()).isEqualTo("/gmsapi/v1/chat/completions");
            assertThat(request.authorization()).isEqualTo("Bearer test-gms-key");
            assertThat(request.body())
                    .contains("\"model\":\"test-model\"")
                    .contains("\"reasoning_effort\":\"medium\"");
        });
    }

    @Test
    @DisplayName("채팅 모델을 호출하면 요청 제한 시간이 12초로 적용된다.")
    void call_success_appliesTwelveSecondTimeout() {
        // given
        String question = "안녕하세요";

        // when
        chatModel.call(question);

        // then: OpenAI 클라이언트는 실제 적용된 호출 제한 시간(초)을 이 헤더로 전송한다
        assertThat(REQUESTS).singleElement()
                .extracting(GmsRequest::timeoutSeconds)
                .isEqualTo("12");
    }

    @Test
    @DisplayName("GMS가 서버 오류를 응답하면 재시도하지 않고 예외가 발생한다.")
    void call_serverError_failsWithoutRetry() {
        // given
        responseStatus = 500;

        // when & then
        assertThatThrownBy(() -> chatModel.call("안녕하세요"))
                .isInstanceOf(InternalServerException.class)
                .hasMessageContaining("500");
        assertThat(REQUESTS).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(classes = {
            EmbeddingModel.class,
            ImageModel.class,
            TextToSpeechModel.class,
            TranscriptionModel.class,
            ModerationModel.class
    })
    @DisplayName("채팅 외 모델은 빈으로 등록되지 않는다.")
    void nonChatModel_isNotRegistered(Class<?> modelType) {
        // given & when
        String[] beanNames = applicationContext.getBeanNamesForType(modelType);

        // then
        assertThat(beanNames).isEmpty();
    }

    private static HttpServer startGmsServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", GmsChatModelTest::respond);
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("테스트용 GMS 서버를 시작할 수 없습니다.", e);
        }
    }

    private static void respond(HttpExchange exchange) throws IOException {
        try (exchange) {
            REQUESTS.add(new GmsRequest(
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("X-Stainless-Timeout"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)
            ));

            String responseBody = responseStatus == 200
                    ? """
                    {
                      "id": "chatcmpl-test",
                      "object": "chat.completion",
                      "created": 1766361600,
                      "model": "test-model",
                      "choices": [
                        {
                          "index": 0,
                          "message": {"role": "assistant", "content": "반갑습니다"},
                          "finish_reason": "stop"
                        }
                      ],
                      "usage": {"prompt_tokens": 1, "completion_tokens": 1, "total_tokens": 2}
                    }
                    """
                    : "{\"error\": {\"message\": \"server error\"}}";
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, response.length);
            exchange.getResponseBody().write(response);
        }
    }

    private record GmsRequest(String path, String authorization, String timeoutSeconds, String body) {
    }
}