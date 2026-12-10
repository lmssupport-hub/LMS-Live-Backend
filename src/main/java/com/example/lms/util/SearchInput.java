package com.example.lms.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

/**
 * Safe handling of search / sort / paging values that come from the client.
 *
 * Search text is always passed to the database as a bound parameter (never added to a query string).
 * These helpers add two more guards on top of that:
 *  - LIKE wildcards in the text are escaped, so "%" or "_" are searched as plain characters;
 *  - a client-supplied "?sort=" can only use fields from a whitelist, so it can not sort by (or probe) fields such as
 *    "password", and an unknown field falls back to the default sort instead of causing a 500.
 */
public final class SearchInput {

    public static final int MAX_SEARCH_CHARS = 100;
    public static final int MAX_PAGE_SIZE = 100;

    private SearchInput() { }

    /**
     * Trims, caps the length and escapes LIKE wildcards with '!'.
     * The query MUST use: LIKE LOWER(CONCAT('%', :search, '%')) ESCAPE '!'.
     * null stays null (the queries treat null as "no search text").
     */
    public static String escapeLike(String search) {
        if (search == null) return null;
        String s = search.trim();
        if (s.length() > MAX_SEARCH_CHARS) s = s.substring(0, MAX_SEARCH_CHARS);
        return s.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    /** Keeps only whitelisted sort fields, limits the page size, and falls back to {@code fallbackSort}. */
    public static Pageable safePageable(Pageable pageable, Set<String> allowedSortFields, Sort fallbackSort) {
        List<Sort.Order> orders = pageable.getSort().stream()
                .filter(order -> allowedSortFields.contains(order.getProperty()))
                .toList();
        Sort sort = orders.isEmpty() ? fallbackSort : Sort.by(orders);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        return PageRequest.of(Math.max(pageable.getPageNumber(), 0), size, sort);
    }
}