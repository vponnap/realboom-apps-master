package com.railcab.ims.ledger;

import java.util.Optional;

/** Single JPA-backed adapter, not swappable — see {@link ReasonCode}'s class comment. */
public interface ReasonCodeRepository {
    Optional<ReasonCode> findByCode(String code);
}
