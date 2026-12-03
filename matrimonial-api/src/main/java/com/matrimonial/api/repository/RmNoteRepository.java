package com.matrimonial.api.repository;

import com.matrimonial.api.domain.RmNote;

import java.util.List;

public interface RmNoteRepository {
    RmNote save(RmNote rmNote);

    List<RmNote> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
