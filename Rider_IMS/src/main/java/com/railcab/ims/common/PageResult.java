package com.railcab.ims.common;

import java.util.List;

import org.springframework.data.domain.Page;

/** Transport-layer page shape, decoupled from Spring Data's {@link Page} at the API boundary. */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResult<T> from(Page<T> page) {
        return new PageResult<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
