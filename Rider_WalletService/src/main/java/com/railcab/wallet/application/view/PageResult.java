package com.railcab.wallet.application.view;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a list (contract {@code PageResult<T>}).
 *
 * @param content       items of this page
 * @param page          zero-based page number
 * @param size          page size
 * @param totalElements total number of items
 * @param totalPages    total number of pages
 * @param <T>           item type
 */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    /** @return a page computed from the total */
    public static <T> PageResult<T> of(List<T> content, int page, int size, long totalElements) {
        int pages = size <= 0 ? 0 : (int) ((totalElements + size - 1) / size);
        return new PageResult<>(content, page, size, totalElements, pages);
    }

    /** @return the same page with mapped items */
    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(content.stream().map(mapper).toList(), page, size, totalElements, totalPages);
    }
}
