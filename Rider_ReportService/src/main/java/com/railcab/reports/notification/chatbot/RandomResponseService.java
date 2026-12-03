package com.railcab.reports.notification.chatbot;

import com.railcab.reports.constants.EnumHelper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RandomResponseService {

    private static final List<String> RESPONSES = List.of("Hello 👋 I am Report Assistant.", "Processing your enterprise request...", "Analyzing Mongo templates...", "Everything looks good from my side ✅", "Let me check that for you.", "Interesting question 🤔", "Your system is operating normally.", "Report generation completed successfully.", "Toucan AI at your service 🚀");
    private static final List<String> FIRST_PROMPT_QUESTIONS = List.of("Do you want analysis of this row?", "Should I check for anomalies?", "Would you like a summary?", "Should I validate business rules?", "Do you want performance insights?");

    private final Random random = new Random();

    // Per-user first prompt tracking
    private final Set<String> initializedUsers = ConcurrentHashMap.newKeySet();

    public ChatResponse getRandomResponse(String userId) {
        if (userId == null || userId.isBlank()) {
            userId = "anonymous";
        }
        // First interaction
        if (!initializedUsers.contains(userId)) {
            initializedUsers.add(userId);
            return new ChatResponse("Here are some things I can help you with:", "bot", LocalDateTime.now(), EnumHelper.MessageType.SUGGESTIONS, FIRST_PROMPT_QUESTIONS);
        }
        // Normal random response
        return new ChatResponse(RESPONSES.get(random.nextInt(RESPONSES.size())), "bot", LocalDateTime.now(), EnumHelper.MessageType.TEXT, null);
    }
}
