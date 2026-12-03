package com.railcab.train.config;

import com.railcab.train.account.dto.LinkIrctcAccountRequest;
import com.railcab.train.common.RequestObjectType;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

import java.util.LinkedHashMap;

import static org.assertj.core.api.Assertions.assertThat;

class RequestObjectSchemaCustomizerTest {

    /** Handler stubs: one with the annotation, one without. */
    static class Handlers {
        @RequestObjectType(LinkIrctcAccountRequest.class)
        public void annotated() {
        }

        public void plain() {
        }
    }

    private final RequestObjectSchemaCustomizer customizer = new RequestObjectSchemaCustomizer();
    private Components components;
    private Operation operation;
    private MediaType mediaType;

    private static HandlerMethod handler(String name) throws Exception {
        return new HandlerMethod(new Handlers(), Handlers.class.getMethod(name));
    }

    @BeforeEach
    void setUp() {
        components = new Components();
        components.setSchemas(new LinkedHashMap<>());
        Schema<Object> envelope = new ObjectSchema();
        envelope.addProperty("requestObject", new Schema<>());
        envelope.addProperty("other", new Schema<>());
        components.getSchemas().put("CommonRequestObject", envelope);

        mediaType = new MediaType().schema(new Schema<>().$ref("#/components/schemas/CommonRequestObject"));
        operation = new Operation().requestBody(new RequestBody().content(new Content().addMediaType("application/json", mediaType)));
    }

    @Test
    void twoArgOverloadReturnsOperationUntouched() throws Exception {
        assertThat(customizer.customize(operation, handler("annotated"))).isSameAs(operation);
        assertThat(mediaType.getSchema().get$ref()).endsWith("CommonRequestObject");
    }

    @Test
    void annotatedOperationGetsPerOperationEnvelopeVariant() throws Exception {
        customizer.customize(operation, components, handler("annotated"));

        String ref = mediaType.getSchema().get$ref();
        assertThat(ref).startsWith("#/components/schemas/CommonRequestObject_");
        String variantName = ref.substring(ref.lastIndexOf('/') + 1);
        Schema<?> variant = components.getSchemas().get(variantName);
        assertThat(variant.getProperties()).containsKeys("requestObject", "other");
        assertThat(((Schema<?>) variant.getProperties().get("requestObject")).get$ref())
                .endsWith("LinkIrctcAccountRequest");
        assertThat(components.getSchemas()).containsKey("LinkIrctcAccountRequest");
        // the shared envelope is left alone
        assertThat(((Schema<?>) components.getSchemas().get("CommonRequestObject").getProperties().get("requestObject")).get$ref())
                .isNull();
    }

    @Test
    void operationsWithoutAnnotationOrBodyAreIgnored() throws Exception {
        customizer.customize(operation, components, handler("plain"));
        assertThat(mediaType.getSchema().get$ref()).isEqualTo("#/components/schemas/CommonRequestObject");

        Operation noBody = new Operation();
        assertThat(customizer.customize(noBody, components, handler("annotated"))).isSameAs(noBody);
        Operation noContent = new Operation().requestBody(new RequestBody());
        assertThat(customizer.customize(noContent, components, handler("annotated"))).isSameAs(noContent);
    }

    @Test
    void unexpectedBodyShapesAreLeftAlone() throws Exception {
        Operation noJson = new Operation().requestBody(new RequestBody().content(new Content().addMediaType("text/plain", new MediaType())));
        customizer.customize(noJson, components, handler("annotated"));

        MediaType noSchema = new MediaType();
        customizer.customize(new Operation().requestBody(new RequestBody().content(new Content().addMediaType("application/json", noSchema))),
                components, handler("annotated"));
        assertThat(noSchema.getSchema()).isNull();

        MediaType inline = new MediaType().schema(new ObjectSchema());
        customizer.customize(new Operation().requestBody(new RequestBody().content(new Content().addMediaType("application/json", inline))),
                components, handler("annotated"));
        assertThat(inline.getSchema().get$ref()).isNull();

        mediaType.setSchema(new Schema<>().$ref("#/components/schemas/Unknown"));
        customizer.customize(operation, components, handler("annotated"));
        assertThat(mediaType.getSchema().get$ref()).endsWith("Unknown");

        components.getSchemas().put("NoProps", new Schema<>());
        mediaType.setSchema(new Schema<>().$ref("#/components/schemas/NoProps"));
        customizer.customize(operation, components, handler("annotated"));
        assertThat(mediaType.getSchema().get$ref()).endsWith("NoProps");

        components.setSchemas(null);
        mediaType.setSchema(new Schema<>().$ref("#/components/schemas/CommonRequestObject"));
        customizer.customize(operation, components, handler("annotated"));
        assertThat(mediaType.getSchema().get$ref()).endsWith("CommonRequestObject");
    }
}
