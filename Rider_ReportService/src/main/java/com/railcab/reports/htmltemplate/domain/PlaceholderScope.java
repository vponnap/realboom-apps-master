package com.railcab.reports.htmltemplate.domain;

import java.util.Map;
import java.util.Set;

/**
 * The names a template may use at one nesting level of the data model.
 *
 * @param names       names available at this level (values, flags and lists)
 * @param lists       for each list name, the scope of one item of that list
 * @param dynamicMaps names whose value is a map with data-dependent keys ({@code fields}); a dotted name below them
 *                    ({@code fields.amount}) is checked against the known keys when they are known
 * @param itemIsValue whether the current item itself is a value that {@code {{.}}} prints (a cell)
 */
public record PlaceholderScope(Set<String> names, Map<String, PlaceholderScope> lists, Set<String> dynamicMaps,
        boolean itemIsValue) {

    public PlaceholderScope {
        names = Set.copyOf(names);
        lists = Map.copyOf(lists);
        dynamicMaps = Set.copyOf(dynamicMaps);
    }
}
