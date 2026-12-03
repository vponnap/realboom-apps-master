package com.railcab.ims.location;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;

@Service
public class LocationService implements LocationServiceUseCase {

    /** FR-LOC-001: "a hierarchy of up to six levels from site to bin" — six hops below the site root. */
    private static final int MAX_DEPTH_BELOW_ROOT = 6;

    private final LocationRepository repository;
    private final LocationOccupancyPort occupancyPort;
    private final AuditRecorder auditRecorder;

    public LocationService(LocationRepository repository, LocationOccupancyPort occupancyPort,
            AuditRecorder auditRecorder) {
        this.repository = repository;
        this.occupancyPort = occupancyPort;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public CreateOutput createSite(CreateSiteInput input) {
        if (repository.existsRootByCodeIgnoreCase(input.code())) {
            throw new BusinessRuleViolationException("UNIQUE-SITE-CODE",
                    "A site with code '" + input.code() + "' already exists");
        }
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Location site = Location.builder()
                .id(id)
                .siteId(id)
                .parentId(null)
                .code(input.code())
                .name(input.name())
                .level(LocationLevel.SITE)
                .pickable(false)
                .countable(false)
                .status(LocationStatus.ACTIVE)
                .owningEntityId(input.legalEntityId())
                .timezone(input.timezone())
                .version(0)
                .audit(AuditInfo.createdBy(input.actorId(), now))
                .build();
        Location saved = repository.save(site);
        auditRecorder.record("Location", saved.getId(), "CREATE_SITE", input.actorId(), null, saved.getCode(), null);
        return new CreateOutput(saved);
    }

    @Override
    public CreateOutput createChild(CreateChildInput input) {
        Location parent = repository.findById(input.parentId())
                .orElseThrow(() -> new NotFoundException("Parent location " + input.parentId() + " not found"));
        String siteId = parent.isSiteRoot() ? parent.getId() : parent.getSiteId();
        if (repository.existsBySiteIdAndCodeIgnoreCase(siteId, input.code())) {
            throw new BusinessRuleViolationException("FR-LOC-001",
                    "A location with code '" + input.code() + "' already exists at this site");
        }
        int parentDepth = depthBelowRoot(parent);
        if (parentDepth + 1 > MAX_DEPTH_BELOW_ROOT) {
            throw new BusinessRuleViolationException("FR-LOC-001",
                    "Location hierarchy cannot exceed " + MAX_DEPTH_BELOW_ROOT + " levels below the site root");
        }
        Instant now = Instant.now();
        Location child = Location.builder()
                .id(UUID.randomUUID().toString())
                .siteId(siteId)
                .parentId(parent.getId())
                .code(input.code())
                .name(input.name())
                .level(input.level())
                .locationType(input.locationType())
                .pickSequence(input.pickSequence())
                .capacityWeight(input.capacityWeight())
                .capacityVolume(input.capacityVolume())
                .mixingRule(input.mixingRule() == null ? com.railcab.ims.enums.ImsEnums.MixingRule.ANY : input.mixingRule())
                .temperatureBand(input.temperatureBand())
                .hazmatAllowed(input.hazmatAllowed())
                .pickable(input.pickable())
                .countable(input.countable())
                .status(LocationStatus.ACTIVE)
                .version(0)
                .audit(AuditInfo.createdBy(input.actorId(), now))
                .build();
        Location saved = repository.save(child);
        auditRecorder.record("Location", saved.getId(), "CREATE", input.actorId(), null, saved.getCode(), null);
        return new CreateOutput(saved);
    }

    @Override
    public GetOutput get(GetInput input) {
        return new GetOutput(repository.findById(input.id())
                .orElseThrow(() -> new NotFoundException("Location " + input.id() + " not found")));
    }

    @Override
    public ListOutput listBySite(ListBySiteInput input) {
        return new ListOutput(repository.findBySiteId(input.siteId()));
    }

    @Override
    public ListOutput listSites(ListSitesInput input) {
        return new ListOutput(repository.findSiteRoots());
    }

    @Override
    public ChangeStatusOutput changeStatus(ChangeStatusInput input) {
        Location location = repository.findById(input.id())
                .orElseThrow(() -> new NotFoundException("Location " + input.id() + " not found"));
        LocationStatus from = location.getStatus();
        LocationStatus to = nextStatus(from, input.action(), location, input.id());
        Location updated = location.toBuilder()
                .status(to)
                .version(location.getVersion() + 1)
                .audit(location.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        Location saved = repository.save(updated);
        auditRecorder.record("Location", saved.getId(), input.action().name(), input.actorId(),
                from.name(), to.name(), input.reason());
        return new ChangeStatusOutput(saved);
    }

    /** §6 state machine for LocationStatus: transitions not listed here are invalid and refused. */
    private LocationStatus nextStatus(LocationStatus from, StatusAction action, Location location, String locationId) {
        return switch (action) {
            case BLOCK -> {
                if (from != LocationStatus.ACTIVE && from != LocationStatus.MAINTENANCE) {
                    throw invalidTransition(from, action);
                }
                yield LocationStatus.BLOCKED;
            }
            case UNBLOCK -> {
                if (from != LocationStatus.BLOCKED && from != LocationStatus.MAINTENANCE) {
                    throw invalidTransition(from, action);
                }
                yield LocationStatus.ACTIVE;
            }
            case START_MAINTENANCE -> {
                if (from != LocationStatus.ACTIVE) {
                    throw invalidTransition(from, action);
                }
                yield LocationStatus.MAINTENANCE;
            }
            case RETIRE -> {
                if (from == LocationStatus.RETIRED) {
                    throw invalidTransition(from, action);
                }
                // FR-LOC-013: retiring a non-empty location is refused.
                if (!occupancyPort.isEmpty(locationId)) {
                    throw new BusinessRuleViolationException("FR-LOC-013",
                            "Location " + locationId + " cannot be retired while it still holds stock");
                }
                yield LocationStatus.RETIRED;
            }
        };
    }

    private BusinessRuleViolationException invalidTransition(LocationStatus from, StatusAction action) {
        return new BusinessRuleViolationException("LOCATION-STATE-MACHINE",
                "Cannot apply " + action + " to a location in status " + from);
    }

    private int depthBelowRoot(Location location) {
        int depth = 0;
        Location current = location;
        int guard = 0;
        while (!current.isSiteRoot()) {
            String currentId = current.getId();
            current = repository.findById(current.getParentId())
                    .orElseThrow(() -> new IllegalStateException("Broken location parent chain at " + currentId));
            depth++;
            if (++guard > MAX_DEPTH_BELOW_ROOT + 2) {
                throw new IllegalStateException("Location parent chain did not terminate at a site root");
            }
        }
        return depth;
    }
}
