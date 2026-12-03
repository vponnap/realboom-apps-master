package com.railcab.franchise.adapter.out.catalog;

import java.util.Locale;

import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.ApplicationPlaceRule;
import com.railcab.franchise.domain.FranchiseConstants;

/**
 * {@link ApplicationPlaceRule} from the fixed list {@link FranchiseConstants#LOCATION_BASED_APPLICATIONS} (Best Ride, Royal Food). The
 * event-type catalog replaces this bean with one that reads its {@code location_based} flag.
 */
@Component
public class ConstantApplicationPlaceRule implements ApplicationPlaceRule {

    @Override
    public boolean isLocationBased(String applicationCode) {
        return applicationCode != null && FranchiseConstants.LOCATION_BASED_APPLICATIONS.contains(applicationCode.trim().toUpperCase(Locale.ROOT));
    }
}
