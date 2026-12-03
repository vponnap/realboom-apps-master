package com.rider.workflowservice.service;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.dto.BpmnGraph;
import com.rider.workflowservice.dto.DefinitionValidationResult;
import com.rider.workflowservice.dto.ProcessDefinitionDetail;
import com.rider.workflowservice.dto.ProcessDefinitionSummary;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.FlowNode;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.common.engine.impl.util.io.InputStreamSource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.validation.ProcessValidator;
import org.flowable.validation.ProcessValidatorFactory;
import org.flowable.validation.ValidationError;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Reads, checks and deploys process definitions.
 *
 * <p>Deploying creates a new version of the process key; instances already running keep the
 * version they started with. Files typed in the admin console are checked against
 * {@link ProcessDefinitionRules} before they reach the engine.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProcessDefinitionService {

    /** Generous for a BPMN file, small enough that a pasted blob cannot be a problem. */
    static final int MAX_XML_BYTES = 512 * 1024;

    private final RepositoryService repositoryService;
    private final UamUserDirectory userDirectory;

    /** The latest version of every process key. */
    public List<ProcessDefinitionSummary> list() {
        Map<String, java.util.Date> deployedAt = new HashMap<>();
        return repositoryService.createProcessDefinitionQuery().latestVersion().orderByProcessDefinitionKey().asc().list()
                .stream().map(d -> summary(d, deployedAt)).toList();
    }

    /** The XML and version history of a key; {@code version} null means the latest. */
    public ProcessDefinitionDetail get(String key, Integer version) {
        ProcessDefinition definition = find(key, version);
        Map<String, java.util.Date> deployedAt = new HashMap<>();
        List<ProcessDefinitionSummary> versions = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key).orderByProcessDefinitionVersion().desc().list()
                .stream().map(d -> summary(d, deployedAt)).toList();
        return new ProcessDefinitionDetail(summary(definition, deployedAt), readXml(definition), versions);
    }

    /** The deployed definition as a graph (always works, even when the file has no diagram data). */
    public BpmnGraph graph(String key, Integer version) {
        return toGraph(repositoryService.getBpmnModel(find(key, version).getId()));
    }

    /** Checks the XML without deploying it. Never throws for bad input: problems are returned. */
    public DefinitionValidationResult validate(String xml) {
        return validate(xml, null);
    }

    /**
     * As above; the departments a step is offered to are checked against {@code organizationId} (the deployer's own
     * organization). With no organization they are only checked for form.
     */
    public DefinitionValidationResult validate(String xml, String organizationId) {
        List<String> errors = new ArrayList<>();
        BpmnModel model = parse(xml, errors);
        if (model == null) {
            return new DefinitionValidationResult(false, null, null, errors);
        }
        errors.addAll(ProcessDefinitionRules.violations(model));
        if (errors.isEmpty()) {
            errors.addAll(unknownUsers(model));
            errors.addAll(unknownRoles(model));
            errors.addAll(unknownDepartments(model, organizationId));
        }
        if (errors.isEmpty()) {
            ProcessValidator validator = new ProcessValidatorFactory().createDefaultProcessValidator();
            for (ValidationError error : validator.validate(model)) {
                if (!error.isWarning()) {
                    errors.add(error.getDefaultDescription());
                }
            }
        }
        org.flowable.bpmn.model.Process process = model.getMainProcess();
        return new DefinitionValidationResult(errors.isEmpty(),
                process != null ? process.getId() : null, process != null ? process.getName() : null, errors);
    }

    /** The graph of XML that has not been deployed (for the editor's live preview). */
    public BpmnGraph graphOf(String xml) {
        List<String> errors = new ArrayList<>();
        BpmnModel model = parse(xml, errors);
        if (model == null) {
            throw new WorkflowException(String.join(" ", errors));
        }
        return toGraph(model);
    }

    /** Validates and deploys; returns the new version of the process key. */
    public ProcessDefinitionSummary deploy(String xml, String deployedBy) {
        return deploy(xml, deployedBy, null);
    }

    /**
     * As above, recording who deployed it and why. The deployer and the change note are kept with the deployment, so
     * the history of a process (who changed it, when, and why) is read straight from its versions.
     */
    public ProcessDefinitionSummary deploy(String xml, String deployedBy, String note) {
        return deploy(xml, deployedBy, note, null);
    }

    /** As above, for a change a second person approved: the approver is kept with the version too. */
    public ProcessDefinitionSummary deploy(String xml, String deployedBy, String note, String approvedBy) {
        return deploy(xml, deployedBy, note, approvedBy, null);
    }

    /** As above, checking the departments a step is offered to against the deployer's organization. */
    public ProcessDefinitionSummary deploy(String xml, String deployedBy, String note, String approvedBy, String organizationId) {
        DefinitionValidationResult check = validate(xml, organizationId);
        if (!check.valid()) {
            throw new WorkflowException(String.join(" ", check.errors()));
        }
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        Deployment deployment = repositoryService.createDeployment()
                .name(cleanNote != null ? cleanNote : "console-" + check.key())
                // proposer, and approver when there was one, separated by '|' (read back in summary())
                .category(approvedBy == null || approvedBy.isBlank() ? deployedBy : deployedBy + "|" + approvedBy)
                .addString(check.key() + ".bpmn20.xml", xml)
                // The same content as the current version deploys nothing new.
                .enableDuplicateFiltering()
                .deploy();
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(check.key()).latestVersion().singleResult();
        log.info("workflow.definition.deployed by={} key={} version={} deploymentId={} sha256={}",
                deployedBy, check.key(), definition.getVersion(), deployment.getId(), sha256(xml));
        return summary(definition, new HashMap<>());
    }

    // ---- helpers -----------------------------------------------------------------------------

    /**
     * Every user a user task names literally (assignee, owner, candidate users) must be a UAM user.
     * ${variable} references are resolved when an instance runs, so they are not checked here.
     */
    private List<String> unknownUsers(BpmnModel model) {
        List<String> errors = new ArrayList<>();
        Map<String, UamUserDirectory.Lookup> checked = new HashMap<>();
        for (FlowElement element : model.getMainProcess().getFlowElements()) {
            if (!(element instanceof org.flowable.bpmn.model.UserTask task)) continue;
            List<String> users = new ArrayList<>();
            users.add(task.getAssignee());
            users.add(task.getOwner());
            users.addAll(task.getCandidateUsers());
            // The person an overdue task is handed to must be a real UAM user too.
            users.add(task.getAttributeValue(com.rider.workflowservice.notification.NotificationEvents.EXTENSION_NAMESPACE,
                    com.rider.workflowservice.notification.NotificationEvents.ATTR_REASSIGN_ON_OVERDUE));
            // People told when the step goes overdue must be real UAM users too.
            users.addAll(com.rider.workflowservice.notification.StepNotificationSettings.split(task.getAttributeValue(
                    com.rider.workflowservice.notification.NotificationEvents.EXTENSION_NAMESPACE,
                    com.rider.workflowservice.notification.NotificationEvents.ATTR_ESCALATE_TO)));
            for (String user : users) {
                if (user == null || user.isBlank() || user.contains("${") || user.contains("#{")) continue;
                UamUserDirectory.Lookup result = checked.computeIfAbsent(user.trim(), userDirectory::lookup);
                String taskName = task.getName() != null && !task.getName().isBlank() ? task.getName() : task.getId();
                if (result == UamUserDirectory.Lookup.NOT_FOUND) {
                    errors.add("Task '" + taskName + "': '" + user.trim() + "' is not a UAM user. Only UAM users can be assigned.");
                } else if (result == UamUserDirectory.Lookup.UNAVAILABLE) {
                    errors.add("Task '" + taskName + "': could not check '" + user.trim() + "' against UAM right now. Try again shortly.");
                }
            }
        }
        return errors;
    }


    /**
     * Every candidate group a user task names literally must be a UAM role code, since a task is offered
     * to the holders of that role. A misspelt role would leave the task visible to nobody but a SUPER_ADMIN.
     */
    private List<String> unknownRoles(BpmnModel model) {
        List<String> errors = new ArrayList<>();
        Map<String, UamUserDirectory.Lookup> checked = new HashMap<>();
        for (FlowElement element : model.getMainProcess().getFlowElements()) {
            if (!(element instanceof org.flowable.bpmn.model.UserTask task)) continue;
            String taskName = task.getName() != null && !task.getName().isBlank() ? task.getName() : task.getId();
            for (String candidate : task.getCandidateGroups()) {
                if (candidate == null || candidate.isBlank() || candidate.contains("${") || candidate.contains("#{")) continue;
                String code = candidate.trim();
                if (AssignmentTokens.isRetiredGroup(code) || AssignmentTokens.isDepartment(code)) {
                    continue; // a retired group is refused by ProcessDefinitionRules, a department is checked by unknownDepartments
                }
                UamUserDirectory.Lookup result = checked.computeIfAbsent(code, userDirectory::lookupRole);
                if (result == UamUserDirectory.Lookup.NOT_FOUND) {
                    errors.add("Task '" + taskName + "': '" + code + "' is not a UAM role.");
                } else if (result == UamUserDirectory.Lookup.UNAVAILABLE) {
                    errors.add("Task '" + taskName + "': could not check role '" + code + "' against UAM right now. Try again shortly.");
                }
            }
        }
        return errors;
    }

    /** Every department a user task names literally must exist in the deployer's organization. */
    private List<String> unknownDepartments(BpmnModel model, String organizationId) {
        List<String> errors = new ArrayList<>();
        Map<String, UamUserDirectory.Lookup> checked = new HashMap<>();
        for (FlowElement element : model.getMainProcess().getFlowElements()) {
            if (!(element instanceof org.flowable.bpmn.model.UserTask task)) continue;
            String taskName = task.getName() != null && !task.getName().isBlank() ? task.getName() : task.getId();
            for (String candidate : task.getCandidateGroups()) {
                if (!AssignmentTokens.isDepartment(candidate) || candidate.contains("${") || candidate.contains("#{")) continue;
                String code = AssignmentTokens.departmentCode(candidate);
                if (code.isBlank()) {
                    errors.add("Task '" + taskName + "': a department needs a code after 'dept:'.");
                    continue;
                }
                if (organizationId == null || organizationId.isBlank()) continue;
                UamUserDirectory.Lookup result = checked.computeIfAbsent(code, c -> userDirectory.lookupDepartment(organizationId, c));
                if (result == UamUserDirectory.Lookup.NOT_FOUND) {
                    errors.add("Task '" + taskName + "': '" + code + "' is not a department of your organization.");
                } else if (result == UamUserDirectory.Lookup.UNAVAILABLE) {
                    errors.add("Task '" + taskName + "': could not check department '" + code + "' against UAM right now. Try again shortly.");
                }
            }
        }
        return errors;
    }

    private ProcessDefinition find(String key, Integer version) {
        var query = repositoryService.createProcessDefinitionQuery().processDefinitionKey(key);
        ProcessDefinition definition = version == null
                ? query.latestVersion().singleResult()
                : query.processDefinitionVersion(version).singleResult();
        if (definition == null) {
            throw new NotFoundException("Process definition not found: " + key + (version == null ? "" : " v" + version));
        }
        return definition;
    }

    private final Map<String, Deployment> deployments = new java.util.concurrent.ConcurrentHashMap<>();

    private ProcessDefinitionSummary summary(ProcessDefinition d, Map<String, java.util.Date> deployedAtCache) {
        java.util.Date deployedAt = deployedAtCache.computeIfAbsent(d.getDeploymentId(), id -> {
            Deployment deployment = repositoryService.createDeploymentQuery().deploymentId(id).singleResult();
            return deployment != null ? deployment.getDeploymentTime() : null;
        });
        Deployment deployment = deployments.computeIfAbsent(d.getDeploymentId(),
                id -> repositoryService.createDeploymentQuery().deploymentId(id).singleResult());
        // A console deployment carries its deployer as the category and the change note as its name; a version
        // bundled with the service has neither.
        String category = deployment != null && deployment.getCategory() != null && !deployment.getCategory().isBlank()
                ? deployment.getCategory() : null;
        String by = category == null ? null : category.split("\\|", 2)[0];
        String approvedBy = category != null && category.contains("|") ? category.split("\\|", 2)[1] : null;
        String note = by != null && deployment.getName() != null && !deployment.getName().startsWith("console-")
                ? deployment.getName() : null;
        return new ProcessDefinitionSummary(d.getKey(), d.getName(), d.getVersion(), d.getDeploymentId(),
                deployedAt, d.isSuspended(), d.getResourceName(), by, note, approvedBy);
    }

    private String readXml(ProcessDefinition definition) {
        try (InputStream in = repositoryService.getResourceAsStream(definition.getDeploymentId(), definition.getResourceName())) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new WorkflowException("Could not read the definition's XML.");
        }
    }

    /** Parses with schema validation and external entities disabled; adds a readable error on failure. */
    private static BpmnModel parse(String xml, List<String> errors) {
        if (xml == null || xml.isBlank()) {
            errors.add("The XML is empty.");
            return null;
        }
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_XML_BYTES) {
            errors.add("The XML is larger than " + (MAX_XML_BYTES / 1024) + " KB.");
            return null;
        }
        try {
            BpmnModel model = new BpmnXMLConverter().convertToBpmnModel(
                    new InputStreamSource(new ByteArrayInputStream(bytes)), true, true);
            if (model.getProcesses().isEmpty()) {
                errors.add("The file contains no process.");
                return null;
            }
            return model;
        } catch (RuntimeException e) {
            errors.add("The file is not valid BPMN 2.0 XML: " + rootMessage(e));
            return null;
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String message = t.getMessage();
        return message == null ? t.getClass().getSimpleName() : message.lines().findFirst().orElse(message);
    }

    static BpmnGraph toGraph(BpmnModel model) {
        List<BpmnGraph.Node> nodes = new ArrayList<>();
        List<BpmnGraph.Edge> edges = new ArrayList<>();
        org.flowable.bpmn.model.Process process = model.getMainProcess();
        if (process == null) {
            return new BpmnGraph(nodes, edges);
        }
        for (FlowElement element : process.getFlowElements()) {
            if (element instanceof SequenceFlow flow) {
                edges.add(new BpmnGraph.Edge(flow.getId(), flow.getSourceRef(), flow.getTargetRef(), flow.getName(),
                        stripExpression(flow.getConditionExpression())));
            } else if (element instanceof FlowNode node) {
                String simple = node.getClass().getSimpleName();
                nodes.add(new BpmnGraph.Node(node.getId(),
                        node.getName() != null && !node.getName().isBlank() ? node.getName() : node.getId(),
                        Character.toLowerCase(simple.charAt(0)) + simple.substring(1)));
            }
        }
        nodes.sort(Comparator.comparing(BpmnGraph.Node::id));
        return new BpmnGraph(nodes, edges);
    }

    private static String stripExpression(String expression) {
        if (expression == null || expression.isBlank()) return null;
        String e = expression.trim();
        return e.startsWith("${") && e.endsWith("}") ? e.substring(2, e.length() - 1).trim() : e;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(CommonConstants.SHA_256).digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            return "n/a";
        }
    }
}
