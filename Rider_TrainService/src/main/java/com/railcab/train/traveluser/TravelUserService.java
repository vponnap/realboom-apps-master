package com.railcab.train.traveluser;

import com.railcab.train.common.TrainException;
import com.railcab.train.traveluser.dto.CreateTravelUserRequest;
import com.railcab.train.traveluser.dto.PatchTravelUserRequest;
import com.railcab.train.traveluser.dto.TravelUserItem;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Saved passengers. The owner is always the authenticated caller; a row that belongs to somebody else
 * is reported as not found, never as forbidden. Passenger data is never logged.
 */
@Service
public class TravelUserService implements TravelUserServiceUseCase {
    private static final Logger log = LoggerFactory.getLogger(TravelUserService.class);

    private final TravelUserRepository travelUsers;

    /**
     * Creates the service.
     *
     * @param travelUsers travel user port
     */
    public TravelUserService(TravelUserRepository travelUsers) {
        this.travelUsers = travelUsers;
    }

    @Override
    public ListOutput list(ListInput input) {
        return new ListOutput(travelUsers.findByUserId(input.userId()).stream().map(TravelUserService::toItem).toList());
    }

    @Override
    public ItemOutput create(CreateInput input) {
        CreateTravelUserRequest r = input.request();
        if (travelUsers.countByUserId(input.userId()) >= TravelUserConstants.MAX_PER_USER) {
            throw TrainException.conflict("You can save at most " + TravelUserConstants.MAX_PER_USER + " passengers");
        }
        String name = r.fullName() == null ? "" : r.fullName().trim();
        if (name.length() < TravelUserConstants.MIN_NAME_LENGTH) {
            throw new TrainException("fullName is required (min " + TravelUserConstants.MIN_NAME_LENGTH + " chars)");
        }
        TravelUser passenger = new TravelUser();
        passenger.setUserId(input.userId());
        passenger.setFullName(name);
        passenger.setAge(r.age());
        passenger.setGender(r.gender());
        if (r.berthPreference() != null) {
            passenger.setBerthPreference(r.berthPreference());
        }
        if (r.nationality() != null) {
            passenger.setNationality(r.nationality());
        }
        if (r.passengerFoodChoice() != null) {
            passenger.setPassengerFoodChoice(r.passengerFoodChoice());
        }
        passenger.setBedrollChoice(Boolean.TRUE.equals(r.passengerBedrollChoice()));
        passenger.setChildBerthFlag(Boolean.TRUE.equals(r.childBerthFlag()));
        passenger.setCreatedBy(input.userId());
        passenger.setUpdatedBy(input.userId());
        TravelUser saved = travelUsers.save(passenger);
        log.info("[travel-user] user {} saved passenger {}", input.userId(), saved.getId());
        return new ItemOutput(toItem(saved));
    }

    @Override
    public ItemOutput patch(PatchInput input) {
        TravelUser passenger = travelUsers.findByIdAndUserId(input.id(), input.userId())
                .orElseThrow(() -> TrainException.notFound("Passenger not found"));
        PatchTravelUserRequest r = input.request();
        if (r.fullName() != null) {
            String name = r.fullName().trim();
            if (name.length() < TravelUserConstants.MIN_NAME_LENGTH) {
                throw new TrainException("fullName must have at least " + TravelUserConstants.MIN_NAME_LENGTH + " characters");
            }
            passenger.setFullName(name);
        }
        if (r.age() != null) {
            passenger.setAge(r.age());
        }
        if (r.gender() != null) {
            passenger.setGender(r.gender());
        }
        if (r.berthPreference() != null) {
            passenger.setBerthPreference(r.berthPreference());
        }
        if (r.nationality() != null) {
            passenger.setNationality(r.nationality());
        }
        if (r.passengerFoodChoice() != null) {
            passenger.setPassengerFoodChoice(r.passengerFoodChoice());
        }
        if (r.passengerBedrollChoice() != null) {
            passenger.setBedrollChoice(r.passengerBedrollChoice());
        }
        if (r.childBerthFlag() != null) {
            passenger.setChildBerthFlag(r.childBerthFlag());
        }
        passenger.setUpdatedBy(input.userId());
        return new ItemOutput(toItem(travelUsers.save(passenger)));
    }

    @Override
    public DeleteOutput delete(DeleteInput input) {
        TravelUser passenger = travelUsers.findByIdAndUserId(input.id(), input.userId())
                .orElseThrow(() -> TrainException.notFound("Passenger not found"));
        travelUsers.deleteById(passenger.getId());
        return new DeleteOutput(input.id());
    }

    private static TravelUserItem toItem(TravelUser p) {
        return new TravelUserItem(p.getId(), p.getUserId(), p.getFullName(), p.getAge(), p.getGender(),
                p.getBerthPreference(), p.getNationality(), p.getPassengerFoodChoice(),
                Boolean.TRUE.equals(p.getBedrollChoice()), Boolean.TRUE.equals(p.getChildBerthFlag()),
                p.getCreatedAt() == null ? null : p.getCreatedAt().toString(),
                p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString());
    }
}
