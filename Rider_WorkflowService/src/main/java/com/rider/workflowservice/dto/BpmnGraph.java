package com.rider.workflowservice.dto;

import java.util.List;

/**
 * A process as a plain graph, for drawing. Flowable does not need diagram coordinates to run a
 * process, so the file may have none; the screen lays the graph out itself.
 */
public record BpmnGraph(List<Node> nodes, List<Edge> edges) {

    /** @param type the BPMN element, e.g. startEvent, endEvent, userTask, exclusiveGateway. */
    public record Node(String id, String name, String type) {
    }

    /** @param condition the flow's condition expression without the surrounding ${ }, or null. */
    public record Edge(String id, String source, String target, String name, String condition) {
    }
}
