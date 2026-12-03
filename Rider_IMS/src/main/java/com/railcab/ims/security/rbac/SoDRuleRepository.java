package com.railcab.ims.security.rbac;

import java.util.List;

public interface SoDRuleRepository {
    SoDRule save(SoDRule rule);

    List<SoDRule> findAll();
}
