package com.railcab.franchise.application;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.BlankText;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.eventtype.EventType;
import com.railcab.franchise.domain.eventtype.EventTypeCatalogView;
import com.railcab.franchise.domain.eventtype.EventTypeConstants;
import com.railcab.franchise.domain.eventtype.EventTypeStore;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;

/**
 * Keeps the event type catalog: legacy unowned rows (seeded by migration) belong only to default, and every other
 * organization has its own rows. Default may override a legacy row. Every change is audited with its before and after.
 */
@Service
public class EventTypeService implements EventTypeUseCase, EventTypeCatalog {

    private final EventTypeStore store;
    private final AuditRecorder audit;
    private final Clock clock;

    public EventTypeService(EventTypeStore store, AuditRecorder audit, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public List<View> list(String tenantId, String applicationCode, boolean activeOnly) {
        String application = BlankText.toNull(applicationCode);
        return view(tenantId).all().stream()
                .filter(e -> application == null || e.applicationCode().equalsIgnoreCase(application))
                .filter(e -> !activeOnly || e.active())
                .map(EventTypeService::asView)
                .toList();
    }

    @Override
    public View create(String tenantId, String actorUserId, Command command) {
        EventType candidate = new EventType(UUID.randomUUID().toString(), requireTenant(tenantId), command.code(), command.applicationCode(),
                command.description(), Boolean.TRUE.equals(command.locationBased()), command.active() == null || command.active(), 1);
        if (EventTypeConstants.DEFAULT_TENANT_ID.equals(tenantId) && store.findShared(candidate.code()).isPresent()) {
            throw FranchiseException.conflict("Event type " + candidate.code() + " is in the shared catalog; change it instead of adding it");
        }
        if (!store.insert(candidate, actorUserId, clock.instant())) {
            throw FranchiseException.conflict("Event type " + candidate.code() + " already exists");
        }
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "EVENT_TYPE_CREATED", EventTypeConstants.AUDIT_SUBJECT,
                candidate.code(), null, candidate));
        return asView(candidate);
    }

    @Override
    public View update(String tenantId, String actorUserId, String code, Command command) {
        requireTenant(tenantId);
        String normalized = EventType.normalizedCode(code);
        if (command.version() == null) {
            throw FranchiseException.invalid("version is required");
        }
        if (BlankText.toNull(command.code()) != null && !EventType.normalizedCode(command.code()).equals(normalized)) {
            throw FranchiseException.invalid("The code of an event type cannot be changed");
        }
        Optional<EventType> own = store.findOwn(tenantId, normalized);
        EventType current = own.or(() -> EventTypeConstants.DEFAULT_TENANT_ID.equals(tenantId)
                        ? store.findShared(normalized) : Optional.empty())
                .orElseThrow(() -> FranchiseException.notFound("Event type not found: " + normalized));
        if (BlankText.toNull(command.applicationCode()) != null && !command.applicationCode().trim().equalsIgnoreCase(current.applicationCode())) {
            throw FranchiseException.invalid("The application of an event type cannot be changed");
        }
        if (command.version() != current.version()) {
            throw FranchiseException.conflict("Event type " + normalized + " was changed by someone else; reload it");
        }
        EventType changed = current.withSettings(command.description() == null ? current.description() : command.description(),
                command.locationBased() == null ? current.locationBased() : command.locationBased(),
                command.active() == null ? current.active() : command.active());
        EventType saved;
        if (own.isPresent()) {
            if (!store.update(changed, current.version(), actorUserId, clock.instant())) {
                throw FranchiseException.conflict("Event type " + normalized + " was changed by someone else; reload it");
            }
            saved = store.findOwn(tenantId, normalized).orElseThrow();
        } else {
            // A shared code is never changed for every organization from one organization's screen: it gets its own row instead.
            saved = new EventType(UUID.randomUUID().toString(), tenantId, changed.code(), changed.applicationCode(), changed.description(),
                    changed.locationBased(), changed.active(), 1);
            if (!store.insert(saved, actorUserId, clock.instant())) {
                throw FranchiseException.conflict("Event type " + normalized + " was changed by someone else; reload it");
            }
        }
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "EVENT_TYPE_UPDATED", EventTypeConstants.AUDIT_SUBJECT,
                normalized, current, saved));
        return asView(saved);
    }

    @Override
    public boolean isLocationBased(String applicationCode) {
        return applicationCode != null && EventTypeCatalogView.of(store.shared()).locationBased(applicationCode.trim());
    }

    @Override
    public boolean hasApplication(String applicationCode) {
        return applicationCode != null && !applicationCode.isBlank() && store.shared().stream()
                .anyMatch(e -> e.applicationCode().equalsIgnoreCase(applicationCode.trim()));
    }

    @Override
    public boolean isLocationBased(String tenantId, String applicationCode) {
        return applicationCode != null && view(tenantId).locationBased(applicationCode.trim());
    }

    @Override
    public EventType requireKnown(String tenantId, String code) {
        String normalized = codeOrRefuse(code);
        return view(tenantId).find(normalized).orElseThrow(() -> new UnknownEventTypeException(normalized,
                "Unknown event type " + normalized + ": add it to the event type catalog first"));
    }

    @Override
    public EventType requireActive(String tenantId, String code) {
        EventType found = requireKnown(tenantId, code);
        if (!found.active()) {
            throw new UnknownEventTypeException(found.code(), "Event type " + found.code() + " is switched off for this organization");
        }
        return found;
    }

    private EventTypeCatalogView view(String tenantId) {
        return EventTypeCatalogView.of(tenantId == null || tenantId.isBlank() ? store.shared() : store.visibleTo(tenantId));
    }

    private static String codeOrRefuse(String code) {
        try {
            return EventType.normalizedCode(code);
        } catch (FranchiseException e) {
            throw new UnknownEventTypeException(code, "Unknown event type " + code + ": " + e.getMessage());
        }
    }

    private static View asView(EventType e) {
        return new View(e, e.shared());
    }

    private static String requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw FranchiseException.invalid("The organization is required");
        }
        return tenantId;
    }

}
