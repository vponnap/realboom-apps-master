package com.railcab.reports.notification.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.Principal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.railcab.reports.constants.EnumHelper.MessageType;
import com.railcab.reports.notification.ai.service.AIService;
import com.railcab.reports.notification.chatbot.ChatRequest;
import com.railcab.reports.notification.chatbot.ChatResponse;
import com.railcab.reports.security.ReportsPrincipal;

import reactor.core.publisher.Mono;

class WebSocketAndChatControllersTest {

    private static ReportsPrincipal user(String tenant) {
        return new ReportsPrincipal("u1", null, List.of(), tenant, false);
    }

    private static Message<?> stomp(StompCommand command, Principal user, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setUser(user);
        if (destination != null) {
            accessor.setDestination(destination);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private static Principal auth(ReportsPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, List.of());
    }

    @Test
    void connectionsRequireAnAuthenticatedUserWithAnOrganization() {
        WebSocketAuthInterceptor interceptor = new WebSocketAuthInterceptor();
        MessageChannel channel = mock(MessageChannel.class);
        Message<?> ok = stomp(StompCommand.CONNECT, auth(user("t1")), null);

        assertThat(interceptor.preSend(ok, channel)).isSameAs(ok);
        assertThatThrownBy(() -> interceptor.preSend(stomp(StompCommand.CONNECT, null, null), channel))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(stomp(StompCommand.CONNECT, auth(user(null)), null), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void subscriptionsAreLimitedToTheOwnOrganizationTopicAndUserQueues() {
        WebSocketAuthInterceptor interceptor = new WebSocketAuthInterceptor();
        MessageChannel channel = mock(MessageChannel.class);
        Principal member = auth(user("t1"));

        assertThat(interceptor.preSend(stomp(StompCommand.SUBSCRIBE, member, "/topic/notifications/t1"), channel))
                .isNotNull();
        assertThat(interceptor.preSend(stomp(StompCommand.SUBSCRIBE, member, "/user/queue/reply"), channel)).isNotNull();
        assertThatThrownBy(
                () -> interceptor.preSend(stomp(StompCommand.SUBSCRIBE, member, "/topic/notifications/t2"), channel))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(stomp(StompCommand.SUBSCRIBE, member, null), channel))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                stomp(StompCommand.SUBSCRIBE, null, "/topic/notifications/t1"), channel))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                stomp(StompCommand.SUBSCRIBE, auth(user(" ")), "/topic/notifications/ "), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void otherFramesAndPlainMessagesPassThrough() {
        WebSocketAuthInterceptor interceptor = new WebSocketAuthInterceptor();
        MessageChannel channel = mock(MessageChannel.class);
        Message<?> send = stomp(StompCommand.SEND, null, "/app/x");
        Message<?> plain = MessageBuilder.withPayload("x").build();

        assertThat(interceptor.preSend(send, channel)).isSameAs(send);
        assertThat(interceptor.preSend(plain, channel)).isSameAs(plain);
    }

    @Test
    void principalsAreResolvedFromTheTokenOrDirectly() {
        ReportsPrincipal direct = user("t1");
        Principal named = () -> "plain";

        assertThat(WebSocketAuthInterceptor.principalOf(auth(direct))).isSameAs(direct);
        assertThat(WebSocketAuthInterceptor.principalOf(named)).isNull();
        assertThat(WebSocketAuthInterceptor.principalOf(null)).isNull();
        assertThat(WebSocketAuthInterceptor.principalOf(new UsernamePasswordAuthenticationToken("str", null))).isNull();
    }

    private static ChatRequest chat(String message) {
        ChatRequest request = new ChatRequest();
        request.setMessage(message);
        request.setMetadata(Map.of());
        return request;
    }

    @Test
    void chatRepliesUseTheSignedInUserAsSessionAndParseSuggestions() {
        AIService ai = mock(AIService.class);
        when(ai.getAIResponse(eq("u1"), eq("hi"), anyMap()))
                .thenReturn(Mono.just("{\"assistant_response\":\"Hello\",\"suggestions\":[\"a\",{\"text\":\"b\"},"
                        + "{\"message\":\"c\"},{\"question\":\"d\"},{\"other\":1}]}"));
        ChatWebSocketController controller = new ChatWebSocketController(ai);

        ChatResponse response = controller.receiveMessage(chat("hi"), auth(user("t1")), "sess");

        assertThat(response.getText()).isEqualTo("Hello");
        assertThat(response.getType()).isEqualTo(MessageType.SUGGESTIONS);
        assertThat(response.getSuggestions()).containsExactly("a", "b", "c", "d");
        assertThat(response.getSender()).isEqualTo("AI");
    }

    @Test
    void chatTextIsTakenFromTheFirstKnownFieldOrTheRawBody() {
        AIService ai = mock(AIService.class);
        ChatWebSocketController controller = new ChatWebSocketController(ai);
        Map<String, String> bodies = new java.util.LinkedHashMap<>();
        bodies.put("{\"text\":\"t\"}", "t");
        bodies.put("{\"answer\":\"an\"}", "an");
        bodies.put("{\"message\":\"m\"}", "m");
        bodies.put("{\"response\":\"r\"}", "r");
        bodies.put("{\"reply\":\"rp\"}", "rp");
        bodies.put("{\"unknown\":1}", "{\"unknown\":1}");
        bodies.put("not json", "not json");

        bodies.forEach((body, expected) -> {
            when(ai.getAIResponse(anyString(), anyString(), anyMap())).thenReturn(Mono.just(body));
            ChatResponse response = controller.receiveMessage(chat("q"), auth(user("t1")), "s");
            assertThat(response.getText()).isEqualTo(expected);
            assertThat(response.getType()).isEqualTo(MessageType.TEXT);
            assertThat(response.getSuggestions()).isNull();
        });

        when(ai.getAIResponse(anyString(), anyString(), anyMap()))
                .thenReturn(Mono.just("{\"questions\":[\"q1\"]}"));
        assertThat(controller.receiveMessage(chat("q"), auth(user("t1")), "s").getSuggestions()).containsExactly("q1");
        when(ai.getAIResponse(anyString(), anyString(), anyMap())).thenReturn(Mono.just("{\"options\":[\"o1\"]}"));
        assertThat(controller.receiveMessage(chat("q"), auth(user("t1")), "s").getSuggestions()).containsExactly("o1");
    }

    @Test
    void chatSessionsFallBackToPrincipalNamesAndGuestIds() {
        AIService ai = mock(AIService.class);
        when(ai.getAIResponse(anyString(), anyString(), anyMap())).thenReturn(Mono.just("ok"));
        ChatWebSocketController controller = new ChatWebSocketController(ai);

        controller.receiveMessage(chat("q"), new UsernamePasswordAuthenticationToken("alice!", null), "s1");
        verify(ai).getAIResponse(eq("alice"), eq("q"), anyMap());

        controller.receiveMessage(chat("q"), null, "sess-9");
        verify(ai).getAIResponse(eq("sess-9"), eq("q"), anyMap());

        Principal plain = () -> "bob";
        controller.receiveMessage(chat("q"), plain, "s2");
        verify(ai).getAIResponse(eq("s2"), eq("q"), anyMap());
    }

    @Test
    void chatFailuresBecomeAnErrorReply() {
        AIService ai = mock(AIService.class);
        when(ai.getAIResponse(anyString(), anyString(), anyMap())).thenReturn(Mono.error(new IllegalStateException("x")));
        ChatWebSocketController controller = new ChatWebSocketController(ai);

        ChatResponse response = controller.receiveMessage(chat("q"), auth(user("t1")), "s");

        assertThat(response.getType()).isEqualTo(MessageType.ERROR);
        assertThat(response.getSender()).isEqualTo("SYSTEM");
        verify(ai, never()).getAIResponse(eq("other"), any(), any());
    }
}
