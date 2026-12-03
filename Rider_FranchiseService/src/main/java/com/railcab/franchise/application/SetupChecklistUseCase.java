package com.railcab.franchise.application;

import com.railcab.franchise.domain.setup.SetupChecklist;

/** The organization set-up checklist (Rider_Web → Access management → Setup checklist). */
public interface SetupChecklistUseCase {

    /** What the organization has and still lacks for its operating model today. Reads only. */
    SetupChecklist checklist(String tenantId);
}
