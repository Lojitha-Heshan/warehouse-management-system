package com.scwms.common.web;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Clean, version-stable pagination envelope for all list endpoints.
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static <T> PageResponse<T> from(Page<T> springPage) {
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages(),
                springPage.isFirst(),
                springPage.isLast()
        );
    }

    public static <S, T> PageResponse<T> from(Page<S> springPage, List<T> mappedItems) {
        return new PageResponse<>(
                mappedItems,
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages(),
                springPage.isFirst(),
                springPage.isLast()
        );
    }
}