package com.railcab.franchise.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * A money rule as the API shows it, with the name of the named plan it belongs to: the rule's own fields unchanged plus
 * {@code planName} (null for every rule that is not a named plan).
 */
record NamedRuleView(@JsonUnwrapped Object rule, String planName) {
}
