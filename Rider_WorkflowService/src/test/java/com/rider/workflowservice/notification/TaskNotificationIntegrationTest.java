package com.rider.workflowservice.notification;

import com.rider.workflowservice.dto.StartProcessInstanceRequest;
import com.rider.workflowservice.service.UamUserDirectory;
import com.rider.workflowservice.service.WorkflowService;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A step notifies the people it is for, on the channels it names, through NMS. */
@SpringBootTest(properties = "workflow.notifications.enabled=true")
class TaskNotificationIntegrationTest {

    private static final long WAIT_MS = 8_000;

    private static final String BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         xmlns:rider="http://rider.com/workflow/extensions"
                         targetNamespace="http://rider.com/test">
                <process id="%s" name="Notify test" isExecutable="true">
                    <startEvent id="s"/>
                    <userTask id="t" name="Verify documents" %s/>
                    <endEvent id="e"/>
                    <sequenceFlow id="f1" sourceRef="s" targetRef="t"/>
                    <sequenceFlow id="f2" sourceRef="t" targetRef="e"/>
                </process>
            </definitions>
            """;

    @Autowired
    private WorkflowService workflow;
    @Autowired
    private TaskNotifier notifier;
    @Autowired
    private com.rider.workflowservice.service.InstanceTimelineService timelines;
    @Autowired
    private RepositoryService repository;
    @MockBean
    private NmsNotificationClient nms;
    @MockBean
    private UamUserDirectory directory;

    private String start(String key, String stepAttributes, String subjectId) {
        repository.createDeployment().addString(key + ".bpmn20.xml", BPMN.formatted(key, stepAttributes)).deploy();
        return workflow.startProcessInstance(key,
                new StartProcessInstanceRequest("DRIVER", subjectId, "http://localhost/none", null)).instanceId();
    }

    @Test
    void aStepOpeningTellsItsPeopleOnTheChannelsTheyCanBeReachedOn() {
        when(directory.contactOf("alice")).thenReturn(Optional.of(new UamUserDirectory.Contact("alice", "Alice A", "alice@x.com", "9876543210")));
        when(directory.contactOf("dave")).thenReturn(Optional.of(new UamUserDirectory.Contact("dave", "Dave D", null, null)));
        when(directory.userIdsWithRole("KYC")).thenReturn(List.of("dave"));

        // Offered to alice directly, by email + WhatsApp + in-app.
        start("notify-users", "flowable:candidateUsers=\"alice\" rider:notifyChannels=\"IN_APP,EMAIL,WHATSAPP\" flowable:dueDate=\"PT8H\"", "applicant-1");
        ArgumentCaptor<NmsMessage> sent = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms, timeout(WAIT_MS)).send(sent.capture());
        NmsMessage message = sent.getValue();
        assertEquals(NotificationEvents.TASK_ASSIGNED, message.event());
        assertEquals(List.of("alice"), message.userIds());
        assertEquals(List.of("alice@x.com"), message.toEmail());
        assertEquals("9876543210", message.toPhone());
        assertEquals(List.of("IN_APP", "EMAIL", "WHATSAPP"), message.channels());
        assertEquals("Verify documents", message.variables().get("taskName"));
        assertEquals("Notify test", message.variables().get("processName"));
        assertEquals("DRIVER applicant-1", message.variables().get("subject"));
        assertEquals("Alice A", message.variables().get("recipientName"));
        assertTrue(!message.variables().get("dueDate").isBlank());
    }

    @Test
    void aRoleOffersTheStepToItsHoldersAndSkipsChannelsTheyHaveNoAddressFor() {
        when(directory.contactOf("erin")).thenReturn(Optional.of(new UamUserDirectory.Contact("erin", "Erin E", null, null)));
        when(directory.userIdsWithRole("OPS_ROLE")).thenReturn(List.of("erin"));

        start("notify-role", "flowable:candidateGroups=\"OPS_ROLE\" rider:notifyChannels=\"EMAIL,SMS,FCM_PUSH\"", "applicant-2");
        ArgumentCaptor<NmsMessage> sent = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms, timeout(WAIT_MS)).send(sent.capture());
        // erin has no email or phone, so only push can reach her.
        assertEquals(List.of("FCM_PUSH"), sent.getValue().channels());
        assertEquals(List.of("erin"), sent.getValue().userIds());
    }

    @Test
    void aStepSetToNoneSendsNothing() {
        start("notify-none", "flowable:candidateUsers=\"alice\" rider:notifyChannels=\"NONE\"", "applicant-3");

        verify(nms, after(1500).never()).send(any());
    }

    @Test
    void anOverdueStepIsAnnouncedOnceToItsPeopleAndTheEscalationList() {
        when(directory.contactOf("alice")).thenReturn(Optional.of(new UamUserDirectory.Contact("alice", "Alice A", "alice@x.com", null)));
        when(directory.contactOf("boss")).thenReturn(Optional.of(new UamUserDirectory.Contact("boss", "The Boss", "boss@x.com", null)));

        start("notify-overdue", "flowable:assignee=\"alice\" rider:notifyChannels=\"EMAIL\" rider:escalateTo=\"boss\" flowable:dueDate=\"PT0S\"", "applicant-4");
        verify(nms, timeout(WAIT_MS)).send(any());   // the "assigned" notice for the step opening

        notifier.scanOverdue();
        ArgumentCaptor<NmsMessage> sent = ArgumentCaptor.forClass(NmsMessage.class);
        verify(nms, timeout(WAIT_MS).times(3)).send(sent.capture());
        List<NmsMessage> overdue = sent.getAllValues().stream().filter(m -> NotificationEvents.TASK_OVERDUE.equals(m.event())).toList();
        assertEquals(2, overdue.size());
        assertEquals(List.of("alice", "boss"), overdue.stream().map(m -> m.userIds().get(0)).toList());

        // A second scan does not announce it again.
        notifier.scanOverdue();
        verify(nms, after(1000).times(3)).send(any());
    }

    private static org.mockito.ArgumentMatcher<NmsMessage> event(String name) {
        return m -> m != null && name.equals(m.event());
    }

    @Test
    void aDueSoonReminderGoesOutOnceWhenTheStepAsksForOne() {
        when(directory.contactOf("alice")).thenReturn(Optional.of(new UamUserDirectory.Contact("alice", "Alice A", "alice@x.com", null)));
        start("notify-soon", "flowable:assignee=\"alice\" rider:notifyChannels=\"EMAIL\" flowable:dueDate=\"PT1H\" rider:remindBefore=\"PT2H\"", "applicant-5");
        verify(nms, timeout(WAIT_MS)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_ASSIGNED)));

        notifier.scanOverdue();
        verify(nms, timeout(WAIT_MS)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_DUE_SOON)));
        notifier.scanOverdue();
        verify(nms, after(800).times(1)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_DUE_SOON)));
        verify(nms, never()).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_OVERDUE)));
    }

    @Test
    void anOverdueNoticeRepeatsOnlyWhenTheStepAsksForItAndNotBeforeTheIntervalHasPassed() throws InterruptedException {
        when(directory.contactOf("alice")).thenReturn(Optional.of(new UamUserDirectory.Contact("alice", "Alice A", "alice@x.com", null)));
        start("notify-repeat", "flowable:assignee=\"alice\" rider:notifyChannels=\"EMAIL\" flowable:dueDate=\"PT0S\" rider:repeatEvery=\"PT1S\"", "applicant-6");

        notifier.scanOverdue();
        verify(nms, timeout(WAIT_MS).times(1)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_OVERDUE)));
        notifier.scanOverdue();                       // too soon: nothing new
        verify(nms, after(300).times(1)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_OVERDUE)));

        Thread.sleep(1_200);
        notifier.scanOverdue();                       // the interval has passed: a repeat
        verify(nms, timeout(WAIT_MS).times(2)).send(org.mockito.ArgumentMatchers.argThat(event(NotificationEvents.TASK_OVERDUE)));
    }

    @Test
    void aStepCanHandItsOverdueTaskToAnEscalationPersonAutomatically() {
        when(directory.contactOf("alice")).thenReturn(Optional.of(new UamUserDirectory.Contact("alice", "Alice A", "alice@x.com", null)));
        when(directory.contactOf("boss")).thenReturn(Optional.of(new UamUserDirectory.Contact("boss", "The Boss", "boss@x.com", null)));
        String instance = start("notify-auto", "flowable:assignee=\"alice\" rider:notifyChannels=\"EMAIL\" flowable:dueDate=\"PT0S\" rider:reassignOnOverdue=\"boss\"", "applicant-7");

        notifier.scanOverdue();

        com.rider.workflowservice.dto.TaskResponse task = workflow.findTasks("notify-auto", null,
                com.rider.workflowservice.service.TaskView.ALL, com.rider.workflowservice.security.AuthPrincipal.elevated("root", "ADMIN", List.of("SUPER_ADMIN")))
                .stream().filter(t -> t.processInstanceId().equals(instance)).findFirst().orElseThrow();
        assertEquals("boss", task.assignee());
        verify(nms, timeout(WAIT_MS)).send(org.mockito.ArgumentMatchers.argThat(m -> m != null
                && NotificationEvents.TASK_REASSIGNED.equals(m.event()) && List.of("boss").equals(m.userIds())));
        assertTrue(timelines.timeline(instance).entries().stream().anyMatch(e -> "REASSIGNED".equals(e.type())
                && "boss".equals(e.text()) && e.actor() == null));
    }

    @Test
    void stepSettingsReadTheChannelsAndFallBackToTheDefaults() {
        assertEquals(List.of("IN_APP", "EMAIL"), StepNotificationSettings.parseChannels("email, in_app, bogus"));
        assertEquals(List.of(), StepNotificationSettings.parseChannels("NONE"));
        assertEquals(List.of("a", "b"), StepNotificationSettings.split(" a , b ,a"));
        assertEquals(List.of("IN_APP", "FCM_PUSH"), StepNotificationSettings.of(null, List.of("IN_APP", "FCM_PUSH")).channels());
    }
}
