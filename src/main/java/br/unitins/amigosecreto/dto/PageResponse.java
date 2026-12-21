package br.unitins.amigosecreto.dto;

import java.util.List;

public record PageResponse<T>(
    List<T> items,
    int page,
    int pageSize,
    long totalItems,
    int totalPages
) {
    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public static int sanitizePage(Integer page) {
        if (page == null || page < 0) {
            return DEFAULT_PAGE;
        }
        return page;
    }

    public static int sanitizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    public static <T> PageResponse<T> of(List<T> items, int page, int pageSize, long totalItems) {
        int safePage = sanitizePage(page);
        int safeSize = sanitizePageSize(pageSize);
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / safeSize);
        return new PageResponse<>(items, safePage, safeSize, totalItems, totalPages);
    }
}
