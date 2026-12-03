package com.rider.admin.shared.dto;

import lombok.Data;
import org.springframework.data.domain.Page;

import java.util.List;

@Data
public class PageResponse<T> {

    private List<T> content;
    private long totalElements;
    private int totalPages;
    private int currentPage;
    private int pageSize;
    private boolean first;
    private boolean last;

    public static <T> PageResponse<T> of(Page<T> page) {
        PageResponse<T> r = new PageResponse<>();
        r.setContent(page.getContent());
        r.setTotalElements(page.getTotalElements());
        r.setTotalPages(page.getTotalPages());
        r.setCurrentPage(page.getNumber());
        r.setPageSize(page.getSize());
        r.setFirst(page.isFirst());
        r.setLast(page.isLast());
        return r;
    }
}
