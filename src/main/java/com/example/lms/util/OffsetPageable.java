package com.example.lms.util;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Pageable with an arbitrary row offset (a page-number based request cannot start mid-page). */
public final class OffsetPageable implements Pageable {

    private final long offset;
    private final int limit;

    public OffsetPageable(long offset, int limit) {
        if (offset < 0 || limit < 1) {
            throw new IllegalArgumentException("offset must be >= 0 and limit >= 1");
        }
        this.offset = offset;
        this.limit = limit;
    }

    @Override public int getPageNumber() { return (int) (offset / limit); }
    @Override public int getPageSize() { return limit; }
    @Override public long getOffset() { return offset; }
    @Override public Sort getSort() { return Sort.unsorted(); }
    @Override public Pageable next() { return new OffsetPageable(offset + limit, limit); }
    @Override public Pageable previousOrFirst() { return hasPrevious() ? new OffsetPageable(offset - limit, limit) : first(); }
    @Override public Pageable first() { return new OffsetPageable(0, limit); }
    @Override public Pageable withPage(int pageNumber) { return new OffsetPageable((long) pageNumber * limit, limit); }
    @Override public boolean hasPrevious() { return offset >= limit; }
}