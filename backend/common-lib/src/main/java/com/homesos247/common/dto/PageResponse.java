package com.homesos247.common.dto;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        int safeSize = Math.max(1, size);
        int totalPages = (int) ((totalElements + safeSize - 1) / safeSize);
        return new PageResponse<>(content == null ? List.of() : content, Math.max(0, page), safeSize, totalElements, totalPages);
    }
}
