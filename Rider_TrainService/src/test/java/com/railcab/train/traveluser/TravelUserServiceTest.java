package com.railcab.train.traveluser;

import com.railcab.train.common.TrainException;
import com.railcab.train.traveluser.dto.CreateTravelUserRequest;
import com.railcab.train.traveluser.dto.PatchTravelUserRequest;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TravelUserServiceTest {
    private final TravelUserRepository repo = mock(TravelUserRepository.class);
    private final TravelUserService service = new TravelUserService(repo);
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static CreateTravelUserRequest valid() {
        return new CreateTravelUserRequest("Asha Rao", 30, "F", null, null, "V", null, null);
    }

    @Test
    void validationAcceptsAGoodRequestAndRejectsBadGenderAgeFoodAndName() {
        assertThat(validator.validate(valid())).isEmpty();
        assertThat(validator.validate(new CreateTravelUserRequest("A", 30, "F", null, null, null, null, null))).isNotEmpty();
        assertThat(validator.validate(new CreateTravelUserRequest("Asha", 126, "F", null, null, null, null, null))).isNotEmpty();
        assertThat(validator.validate(new CreateTravelUserRequest("Asha", -1, "F", null, null, null, null, null))).isNotEmpty();
        assertThat(validator.validate(new CreateTravelUserRequest("Asha", 30, "X", null, null, null, null, null))).isNotEmpty();
        assertThat(validator.validate(new CreateTravelUserRequest("Asha", 30, "F", null, null, "Z", null, null))).isNotEmpty();
        assertThat(validator.validate(new PatchTravelUserRequest(null, null, "Q", null, null, null, null, null))).isNotEmpty();
    }

    @Test
    void createStoresTheCallerAsOwnerNotAnythingFromTheBody() {
        when(repo.save(any(TravelUser.class))).thenAnswer(i -> i.getArgument(0));

        service.create(new TravelUserServiceUseCase.CreateInput("caller", valid()));

        org.mockito.ArgumentCaptor<TravelUser> captor = org.mockito.ArgumentCaptor.forClass(TravelUser.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo("caller");
        assertThat(captor.getValue().getCreatedBy()).isEqualTo("caller");
    }

    @Test
    void patchOfAnotherUsersPassengerIsNotFound() {
        when(repo.findByIdAndUserId(4L, "intruder")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.patch(new TravelUserServiceUseCase.PatchInput("intruder", 4L,
                new PatchTravelUserRequest("New Name", null, null, null, null, null, null, null))))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(repo, never()).save(any(TravelUser.class));
    }

    @Test
    void deleteOfAnotherUsersPassengerIsNotFoundAndDeletesNothing() {
        when(repo.findByIdAndUserId(4L, "intruder")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(new TravelUserServiceUseCase.DeleteInput("intruder", 4L)))
                .isInstanceOf(TrainException.class);
        verify(repo, never()).deleteById(any());
    }

    @Test
    void createIsRefusedAtTheCap() {
        when(repo.countByUserId("caller")).thenReturn(TravelUserConstants.MAX_PER_USER);

        assertThatThrownBy(() -> service.create(new TravelUserServiceUseCase.CreateInput("caller", valid())))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }
}
