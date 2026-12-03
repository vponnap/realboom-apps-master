package com.railcab.train.account;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IrctcAccountWriterTest {
    private final IrctcAccountRepository repo = mock(IrctcAccountRepository.class);
    private final IrctcAccountWriter writer = new IrctcAccountWriter(repo);

    @Test
    void relinkReactivatesTheUsersDeletedRow() {
        IrctcAccount deleted = new IrctcAccount();
        deleted.setId(5L);
        deleted.setUserId("u1");
        deleted.setIrctcUserLogin("rohit");
        deleted.setStatus("DELETED");
        when(repo.findByUserIdAndIrctcUserLogin("u1", "rohit")).thenReturn(Optional.of(deleted));
        when(repo.findPrimaryByUserIdExcludingStatus(anyString(), anyString())).thenReturn(Optional.empty());
        when(repo.save(any(IrctcAccount.class))).thenAnswer(i -> i.getArgument(0));

        IrctcAccount saved = writer.link("u1", "rohit", false);

        assertThat(saved.getId()).isEqualTo(5L);
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getIsPrimary()).isTrue();
    }

    @Test
    void deleteOfSomeoneElsesAccountIsNotFound() {
        when(repo.findByIdAndUserIdExcludingStatus(5L, "intruder", "DELETED")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> writer.softDelete("intruder", 5L)).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(repo, never()).save(any(IrctcAccount.class));
    }

    @Test
    void updateOfSomeoneElsesAccountIsNotFound() {
        when(repo.findByIdAndUserIdExcludingStatus(5L, "intruder", "DELETED")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> writer.update("intruder", 5L, null, true)).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
