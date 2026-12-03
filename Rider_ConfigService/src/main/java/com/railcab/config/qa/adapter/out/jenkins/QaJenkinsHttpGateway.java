package com.railcab.config.qa.adapter.out.jenkins;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.railcab.config.qa.config.QaJenkinsProperties;
import com.railcab.config.qa.domain.QaBuildRequest;
import com.railcab.config.qa.domain.QaJenkinsGateway;
import com.railcab.config.qa.domain.QaTriggerUnavailableException;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/**
 * Starts a QA build with {@code POST <jenkins>/job/<job>/buildWithParameters} (HTTP basic auth with the user and API
 * token). The call runs through a {@link ResilientCaller} as {@link Idempotency#UNSAFE}: it is never retried, because
 * a timeout may already have queued the build. A refusal from Jenkins (4xx) is reported as such and does not count
 * against the circuit breaker; a 5xx, a timeout or a connection error does. Every failure ends as
 * {@link QaTriggerUnavailableException} (HTTP 503), never as a success.
 */
@Component
public class QaJenkinsHttpGateway implements QaJenkinsGateway {
    private static final Logger log = LoggerFactory.getLogger(QaJenkinsHttpGateway.class);

    private record Answer(int status, String location) {
    }

    private final QaJenkinsProperties properties;
    private final ResilientCaller caller;
    private final WebClient client;

    public QaJenkinsHttpGateway(QaJenkinsProperties properties,
                                @Qualifier("qaJenkinsResilientCaller") ResilientCaller caller) {
        this.properties = properties;
        this.caller = caller;
        this.client = properties.enabled()
                ? WebClient.builder().baseUrl(properties.baseUrl().trim().replaceAll("/+$", ""))
                        .filter(CorrelationIdPropagation.filter()).build()
                : null;
    }

    @Override
    public boolean enabled() {
        return properties.enabled();
    }

    @Override
    public Optional<String> start(QaBuildRequest request) {
        if (client == null) {
            throw new QaTriggerUnavailableException("Starting QA runs from the portal is not switched on");
        }
        try {
            Answer answer = post(request);
            if (answer.status() >= 400) {
                log.warn("config.qa.jenkins-refused status={}", answer.status());
                throw new QaTriggerUnavailableException("Jenkins refused to start the run (HTTP " + answer.status() + ")");
            }
            return Optional.ofNullable(answer.location());
        } catch (QaTriggerUnavailableException e) {
            throw e;
        } catch (DownstreamUnavailableException e) {
            log.warn("config.qa.jenkins-unavailable reason={}", e.reason());
            throw new QaTriggerUnavailableException("Jenkins is not reachable right now; the run was not started");
        } catch (RuntimeException e) {
            log.warn("config.qa.jenkins-failed reason={}", e.getClass().getSimpleName());
            throw new QaTriggerUnavailableException("Jenkins is not reachable right now; the run was not started");
        }
    }

    private Answer post(QaBuildRequest request) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(QaJenkinsConstants.PARAM_TAGS, request.tagExpression());
        form.add(QaJenkinsConstants.PARAM_TEST_ENV, request.environment());
        form.add(QaJenkinsConstants.PARAM_RELEASE, request.release());
        form.add(QaJenkinsConstants.PARAM_SUITE, request.suite());
        form.add(QaJenkinsConstants.PARAM_WORKSPACE, request.workspace());
        form.add(QaJenkinsConstants.PARAM_TEST_SET_ID, request.testSetId() == null ? "" : request.testSetId());
        form.add(QaJenkinsConstants.PARAM_TRIGGERED_BY, request.triggeredBy());
        String path = buildPath(properties.jobFor(request.workspace()));
        Answer answer = caller.callBlocking(() -> client.post().uri(path)
                .headers(h -> h.setBasicAuth(properties.user(), properties.token()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form))
                .exchangeToMono(response -> response.releaseBody().then(Mono.defer(() -> response.statusCode().is5xxServerError()
                        // 5xx counts against the breaker; surfaced as an error so the caller classifies it.
                        ? Mono.<Answer>error(WebClientResponseException.create(response.statusCode().value(),
                                "Jenkins answered HTTP " + response.statusCode().value(),
                                response.headers().asHttpHeaders(), new byte[0], StandardCharsets.UTF_8))
                        : Mono.just(new Answer(response.statusCode().value(),
                                response.headers().asHttpHeaders().getFirst(QaJenkinsConstants.LOCATION_HEADER)))))),
                Idempotency.UNSAFE);
        if (answer == null) {
            throw new IllegalStateException("No answer from Jenkins");
        }
        return answer;
    }

    /**
     * {@code realboom/QA/QA} becomes {@code /job/realboom/job/QA/job/QA/buildWithParameters}. Characters that need
     * escaping are escaped by the web client when the address is built.
     */
    static String buildPath(String job) {
        String jobs = Arrays.stream(job.trim().split(QaJenkinsConstants.JOB_SEPARATOR)).filter(s -> !s.isBlank())
                .collect(Collectors.joining(QaJenkinsConstants.JOB_SEGMENT));
        return QaJenkinsConstants.JOB_SEGMENT + jobs + QaJenkinsConstants.BUILD_WITH_PARAMETERS;
    }
}
