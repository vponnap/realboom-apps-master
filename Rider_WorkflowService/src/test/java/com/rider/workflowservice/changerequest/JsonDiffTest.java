package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonDiffTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static JsonDiff.Result diff(String before, String after) {
        return JsonDiff.diff(json(before), json(after));
    }

    private static List<String> summary(JsonDiff.Result result) {
        return result.entries().stream().map(e -> e.change() + " " + e.path()).toList();
    }

    @Test
    void equalDocumentsHaveNoDifferences() {
        JsonDiff.Result result = diff("{\"a\":1,\"b\":[1,{\"c\":\"x\"}]}", "{\"b\":[1,{\"c\":\"x\"}],\"a\":1}");
        assertTrue(result.entries().isEmpty());
        assertEquals(0, result.added() + result.removed() + result.changed());
    }

    @Test
    void aChangedScalarIsReportedWithBothValues() {
        JsonDiff.Result result = diff("{\"fee\":10}", "{\"fee\":12}");
        assertEquals(1, result.changed());
        JsonDiff.Entry entry = result.entries().get(0);
        assertEquals("fee", entry.path());
        assertEquals(JsonDiff.Change.CHANGED, entry.change());
        assertEquals(10, entry.before().intValue());
        assertEquals(12, entry.after().intValue());
    }

    @Test
    void addedAndRemovedKeysCarryOnlyTheSideThatExists() {
        JsonDiff.Result result = diff("{\"old\":1,\"same\":true}", "{\"new\":2,\"same\":true}");
        assertEquals(List.of("ADDED new", "REMOVED old"), summary(result));
        JsonDiff.Entry added = result.entries().get(0);
        assertNull(added.before());
        assertEquals(2, added.after().intValue());
        JsonDiff.Entry removed = result.entries().get(1);
        assertNull(removed.after());
        assertEquals(1, removed.before().intValue());
        assertEquals(1, result.added());
        assertEquals(1, result.removed());
        assertEquals(0, result.changed());
    }

    @Test
    void nestedObjectsAndArraysUseDotAndBracketPaths() {
        JsonDiff.Result result = diff(
                "{\"fees\":{\"payment\":[{\"pct\":1},{\"pct\":2},{\"pct\":3}]}}",
                "{\"fees\":{\"payment\":[{\"pct\":1},{\"pct\":2},{\"pct\":4}]}}");
        assertEquals(List.of("CHANGED fees.payment[2].pct"), summary(result));
    }

    @Test
    void arraysAreComparedByIndexSoALongerArrayAddsTheTailAndAShorterOneRemovesIt() {
        assertEquals(List.of("ADDED tags[2]", "ADDED tags[3]"), summary(diff("{\"tags\":[\"a\",\"b\"]}", "{\"tags\":[\"a\",\"b\",\"c\",\"d\"]}")));
        assertEquals(List.of("REMOVED tags[1]"), summary(diff("{\"tags\":[\"a\",\"b\"]}", "{\"tags\":[\"a\"]}")));
        // an inserted element at the front shifts everything: by index, every slot differs
        assertEquals(List.of("CHANGED tags[0]", "CHANGED tags[1]", "ADDED tags[2]"),
                summary(diff("{\"tags\":[\"a\",\"b\"]}", "{\"tags\":[\"x\",\"a\",\"b\"]}")));
    }

    @Test
    void aWholeObjectOrArrayThatIsNewIsOneEntryNotOneEntryPerLeaf() {
        JsonDiff.Result result = diff("{}", "{\"limits\":{\"min\":1,\"max\":[1,2,3]}}");
        assertEquals(List.of("ADDED limits"), summary(result));
        assertEquals(1, result.entries().get(0).after().get("min").intValue());
    }

    @Test
    void nullIsDifferentFromMissing() {
        JsonDiff.Result removed = diff("{\"a\":null}", "{}");
        assertEquals(List.of("REMOVED a"), summary(removed));
        assertTrue(removed.entries().get(0).before().isNull());

        JsonDiff.Result added = diff("{}", "{\"a\":null}");
        assertEquals(List.of("ADDED a"), summary(added));
        assertTrue(added.entries().get(0).after().isNull());

        assertTrue(diff("{\"a\":null}", "{\"a\":null}").entries().isEmpty());

        JsonDiff.Result changed = diff("{\"a\":null}", "{\"a\":0}");
        assertEquals(List.of("CHANGED a"), summary(changed));
        assertTrue(changed.entries().get(0).before().isNull());
    }

    @Test
    void numbersAreComparedByValueNotByRepresentation() {
        assertTrue(diff("{\"a\":1}", "{\"a\":1.0}").entries().isEmpty());
        assertTrue(diff("{\"a\":1.50}", "{\"a\":1.5}").entries().isEmpty());
        assertTrue(diff("{\"a\":100}", "{\"a\":1e2}").entries().isEmpty());
        assertTrue(diff("{\"a\":[0]}", "{\"a\":[-0.0]}").entries().isEmpty());
        assertEquals(List.of("CHANGED a"), summary(diff("{\"a\":1}", "{\"a\":1.01}")));
    }

    @Test
    void aValueThatChangesTypeIsOneChangedEntryHoldingBothWholeValues() {
        assertEquals(List.of("CHANGED a"), summary(diff("{\"a\":\"1\"}", "{\"a\":1}")));
        assertEquals(List.of("CHANGED a"), summary(diff("{\"a\":true}", "{\"a\":\"true\"}")));
        JsonDiff.Result objectToArray = diff("{\"a\":{\"x\":1}}", "{\"a\":[1]}");
        assertEquals(List.of("CHANGED a"), summary(objectToArray));
        assertTrue(objectToArray.entries().get(0).before().isObject());
        assertTrue(objectToArray.entries().get(0).after().isArray());
        assertEquals(List.of("CHANGED a"), summary(diff("{\"a\":{\"x\":1}}", "{\"a\":5}")));
        assertEquals(List.of("CHANGED a"), summary(diff("{\"a\":[1]}", "{\"a\":null}")));
    }

    @Test
    void entriesComeOutInAStableSortedOrderWhateverTheKeyOrderInTheInput() {
        JsonDiff.Result one = diff("{\"b\":1,\"a\":1,\"c\":{\"z\":1,\"y\":1}}", "{\"c\":{\"y\":2,\"z\":2},\"a\":2,\"b\":2}");
        JsonDiff.Result two = diff("{\"c\":{\"y\":1,\"z\":1},\"a\":1,\"b\":1}", "{\"a\":2,\"b\":2,\"c\":{\"z\":2,\"y\":2}}");
        assertEquals(List.of("CHANGED a", "CHANGED b", "CHANGED c.y", "CHANGED c.z"), summary(one));
        assertEquals(summary(one), summary(two));
        assertEquals(4, one.changed());
    }

    @Test
    void keysThatAreNotPlainIdentifiersAreWrittenInBrackets() {
        assertEquals(List.of("CHANGED [\"a.b\"]"), summary(diff("{\"a.b\":1}", "{\"a.b\":2}")));
        assertEquals(List.of("CHANGED parent[\"two words\"]"), summary(diff("{\"parent\":{\"two words\":1}}", "{\"parent\":{\"two words\":2}}")));
        assertEquals(List.of("CHANGED [\"2024\"]"), summary(diff("{\"2024\":1}", "{\"2024\":2}")));
        assertEquals(List.of("CHANGED [\"q\\\"uote\"]"), summary(diff("{\"q\\\"uote\":1}", "{\"q\\\"uote\":2}")));
        assertEquals(List.of("CHANGED snake_case-key"), summary(diff("{\"snake_case-key\":1}", "{\"snake_case-key\":2}")));
    }

    @Test
    void arraysInsideArraysAndTopLevelArraysUseTheRootMarker() {
        assertEquals(List.of("CHANGED $[1][0]"), summary(diff("[[1],[2]]", "[[1],[3]]")));
        assertEquals(List.of("CHANGED $"), summary(diff("1", "2")));
        assertEquals(List.of("CHANGED $"), summary(diff("{\"a\":1}", "[1]")));
        assertEquals(List.of("CHANGED rows[0].x"), summary(diff("{\"rows\":[{\"x\":1}]}", "{\"rows\":[{\"x\":2}]}")));
    }

    @Test
    void countsAddUpAcrossAMixedChange() {
        JsonDiff.Result result = diff(
                "{\"keep\":1,\"gone\":2,\"edit\":{\"a\":1,\"b\":2},\"list\":[1,2,3]}",
                "{\"keep\":1,\"new\":9,\"edit\":{\"a\":5,\"b\":2},\"list\":[1,2]}");
        assertEquals(List.of("CHANGED edit.a", "REMOVED gone", "REMOVED list[2]", "ADDED new"), summary(result));
        assertEquals(1, result.added());
        assertEquals(2, result.removed());
        assertEquals(1, result.changed());
    }

    @Test
    void emptyContainersCompareEqualAndEmptyToFilledIsAddedLeaves() {
        assertTrue(diff("{\"a\":{},\"b\":[]}", "{\"a\":{},\"b\":[]}").entries().isEmpty());
        assertEquals(List.of("ADDED a.x"), summary(diff("{\"a\":{}}", "{\"a\":{\"x\":1}}")));
        assertEquals(List.of("ADDED b[0]"), summary(diff("{\"b\":[]}", "{\"b\":[1]}")));
    }

    @Test
    void javaNullIsTreatedLikeAbsent() {
        JsonDiff.Result result = JsonDiff.diff(null, json("{\"a\":1}"));
        assertEquals(List.of("CHANGED $"), summary(result));
        assertTrue(JsonDiff.diff(null, null).entries().isEmpty());
    }
}
