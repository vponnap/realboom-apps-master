package com.railcab.franchise.domain;

import java.util.List;

/** Paging shared by every list: a zero-based page and a capped size. */
public final class Paging {

    /** Size used when the caller gives none. */
    public static final int DEFAULT_SIZE = 20;
    /** Largest page a caller can ask for. */
    public static final int MAX_SIZE = 100;

    private Paging() {
    }

    /** Which page to read; a missing or oversize request is brought into range rather than refused. */
    public record Query(int page, int size) {

        public Query {
            page = Math.max(page, 0);
            size = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        }

        /** Offset of the first row of the page. */
        public long offset() {
            return (long) page * size;
        }
    }

    /** One page of a list with the total number of rows that match. */
    public record Result<T>(List<T> items, int page, int size, long totalElements) {

        public Result {
            items = List.copyOf(items);
        }

        /** Same page with its rows mapped. */
        public <R> Result<R> map(java.util.function.Function<T, R> mapper) {
            return new Result<>(items.stream().map(mapper).toList(), page, size, totalElements);
        }
    }
}
