package com.railcab.searchsync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.railcab.searchsync.domain.document.SearchModels;
import com.railcab.searchsync.domain.document.SearchSlots;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Drift guards against Rider_SearchAPI, which lives next to this module in the monorepo: the stored document class, the id
 * scheme, the tenant scoping and the model list are read from its source. When the sibling directory is not available (the
 * module built on its own) the tests are skipped, not failed.
 */
class SearchApiContractTest {

    private static final Path SEARCH_API = Path.of("..", "Rider_SearchAPI", "src", "main", "java", "com", "railcab", "search");
    private static final Path OUR_ADAPTER = Path.of("src", "main", "java", "com", "railcab", "searchsync", "adapter", "out",
            "elasticsearch");

    private static String read(Path file) throws IOException {
        assumeTrue(Files.exists(file), "Rider_SearchAPI source is not next to this module: " + file.toAbsolutePath());
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** field name to its annotation text, in declaration order. */
    private static Map<String, String> fields(String source) {
        Map<String, String> fields = new LinkedHashMap<>();
        Matcher m = Pattern.compile("((?:\\s*@(?:Id|Field|MultiField)\\([^;]*?\\)\\s*|\\s*@Id\\s*)+)private\\s+(\\w+)\\s+(\\w+)\\s*;",
                Pattern.DOTALL).matcher(source);
        while (m.find()) {
            String annotations = m.group(1).replaceAll("\\s+", " ").trim();
            fields.put(m.group(3), m.group(2) + " " + annotations);
        }
        return fields;
    }

    @Test
    void ourStoredDocumentHasTheFieldsTypesAndMappingAnnotationsOfSearchApi() throws IOException {
        String theirs = read(SEARCH_API.resolve("provider/elasticsearch/ElasticsearchDocument.java"));
        String ours = Files.readString(OUR_ADAPTER.resolve("ElasticsearchStoredDocument.java"), StandardCharsets.UTF_8);
        Map<String, String> theirFields = fields(theirs);
        Map<String, String> ourFields = fields(ours);
        assertThat(theirFields).hasSizeGreaterThan(40);
        assertThat(ourFields).isEqualTo(theirFields);
        assertThat(theirs).contains("@Document(indexName = \"railcab-search\")");
        // the type hint the converter writes into every document is the fully qualified name of their class
        String theirPackage = Pattern.compile("package\\s+([\\w.]+);").matcher(theirs).results().findFirst().orElseThrow().group(1);
        assertThat(ours).contains("\"" + theirPackage + ".ElasticsearchDocument\"");
        assertThat(ours).contains("@Document(indexName = \"railcab-search\")");
    }

    @Test
    void ourSlotListIsTheSlotListOfSearchApisSearchDocument() throws IOException {
        String theirs = read(SEARCH_API.resolve("document/SearchDocument.java"));
        List<String> names = new ArrayList<>();
        Matcher m = Pattern.compile("private\\s+(?:String|Double|Long|Instant)\\s+((?:text|amount|number|datetime|date)\\d+)\\s*;").matcher(theirs);
        while (m.find()) {
            names.add(m.group(1));
        }
        assertThat(names).containsExactlyInAnyOrderElementsOf(SearchSlots.ALL);
    }

    @Test
    void theIdSchemeIsModelLowerCasedColonKey() throws IOException {
        String service = read(SEARCH_API.resolve("service/SearchIndexService.java"));
        assertThat(service).contains("return model.toLowerCase() + \":\" + modelKey;");
        String provider = read(SEARCH_API.resolve("provider/elasticsearch/ElasticsearchSearchIndexProvider.java"));
        assertThat(provider).contains("return model.toLowerCase() + \":\" + modelKey;");
        assertThat(com.railcab.searchsync.domain.document.DocumentIds.of("NOTIFICATION_TEMPLATE", "k")).isEqualTo("notification_template:k");
    }

    @Test
    void theAssemblerStillBehavesTheWayOurPortAssumes() throws IOException {
        String assembler = read(SEARCH_API.resolve("indexing/SearchDocumentAssembler.java"));
        assertThat(assembler).contains("doc.setUpdatedAt(Instant.now());")
                .contains("doc.setCreatedAt(existingCreatedAt != null ? toInstant(existingCreatedAt) : Instant.now());")
                .contains("setIfPresent(payload, SearchFieldConstants.OWNER_KEY, v -> doc.setOwnerKey(asString(v)));")
                .contains("return String.valueOf(value);")
                .contains("Instant.ofEpochMilli(number.longValue())")
                .contains("return Instant.parse(String.valueOf(value));");
    }

    @Test
    void theModelListMatchesSearchApisSearchModelEnum() throws IOException {
        String theirs = read(SEARCH_API.resolve("model/SearchModel.java"));
        String body = theirs.substring(theirs.indexOf("public enum SearchModel"));
        body = body.replaceAll("(?s)/\\*\\*.*?\\*/", "");
        Set<String> models = new TreeSet<>();
        Matcher m = Pattern.compile("\\b([A-Z][A-Z_]+)\\b\\s*[,;\\n}]").matcher(body.substring(body.indexOf('{') + 1));
        while (m.find()) {
            models.add(m.group(1));
        }
        assertThat(models).isEqualTo(new TreeSet<>(SearchModels.KNOWN));
    }

    @Test
    void theOrganizationScopedModelsAreTheOnesOurOwnershipRulesTreatAsOrganizationData() throws IOException {
        String props = read(SEARCH_API.resolve("scope/TenantScopingProperties.java"));
        Set<String> ownScoped = new TreeSet<>();
        Matcher m = Pattern.compile("Map\\.entry\\(\"([A-Z_]+)\",\\s*TenantScoping\\.(OWN|OWN_OR_SHARED)\\)").matcher(props);
        while (m.find()) {
            ownScoped.add(m.group(1));
        }
        assertThat(ownScoped).isNotEmpty();
        for (String model : ownScoped) {
            assertThat(com.railcab.searchsync.domain.document.ModelOwnershipRules.allowedFor(model))
                    .as("model %s is organization data in SearchAPI", model)
                    .doesNotContain(com.railcab.searchsync.domain.job.Ownership.SYSTEM);
        }
    }

    @Test
    void theOwnerKeyIsTheFieldTheScopingFilterReads() throws IOException {
        String constants = read(SEARCH_API.resolve("query/SearchFieldConstants.java"));
        assertThat(constants).contains("OWNER_KEY = \"ownerKey\"");
        assertThat(SearchSlots.OWNER_KEY).isEqualTo("ownerKey");
    }
}
