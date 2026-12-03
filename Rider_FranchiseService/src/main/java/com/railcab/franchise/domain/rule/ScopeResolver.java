package com.railcab.franchise.domain.rule;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Finds the rule that applies by walking the scopes from the most specific to the platform default. */
public final class ScopeResolver {

    private ScopeResolver() {
    }

    /** The rule found and the scope it came from. */
    public record Resolved<T>(RuleScope scope, T rule) {
    }

    /**
     * @param candidates scopes in precedence order, see {@link RuleScope#precedence}
     * @param lookup     the rule in force in one scope on the day being resolved
     * @return the first rule found, or empty when no scope has one
     */
    public static <T> Optional<Resolved<T>> resolve(List<RuleScope> candidates, Function<RuleScope, Optional<T>> lookup) {
        for (RuleScope scope : candidates) {
            Optional<T> found = lookup.apply(scope);
            if (found.isPresent()) {
                return Optional.of(new Resolved<>(scope, found.get()));
            }
        }
        return Optional.empty();
    }
}
