package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

import com.railcab.ims.location.LocationOccupancyPort;

/** Answers the location module's occupancy questions from the ledger's balance projection (DIP: location owns the port, ledger provides the adapter). */
@Component
public class LocationOccupancyAdapter implements LocationOccupancyPort {

    private final StockBucketBalanceRepository balanceRepository;

    public LocationOccupancyAdapter(StockBucketBalanceRepository balanceRepository) {
        this.balanceRepository = balanceRepository;
    }

    @Override
    public boolean isEmpty(String locationId) {
        return balanceRepository.findByLocationId(locationId).stream()
                .allMatch(b -> b.getQuantity() == null || b.getQuantity().signum() == 0);
    }

    @Override
    public OccupancySnapshot currentOccupancy(String locationId) {
        List<StockBucketBalance> balances = balanceRepository.findByLocationId(locationId);
        BigDecimal weight = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        // Phase 1 has no per-unit weight/volume lookup wired in here (that's Item's dimensions,
        // FR-ITM-004-adjacent, deferred) — capacity totals stay zero until that's connected; the
        // hard/soft capacity guard itself (Location.checkCapacity) is fully implemented and ready.
        boolean hasStock = balances.stream().anyMatch(b -> b.getQuantity() != null && b.getQuantity().signum() > 0);
        StockBucketBalance first = balances.stream()
                .filter(b -> b.getQuantity() != null && b.getQuantity().signum() > 0)
                .findFirst().orElse(null);
        return new OccupancySnapshot(weight, volume, hasStock,
                first == null ? null : first.getItemId(), first == null ? null : first.getLot());
    }
}
