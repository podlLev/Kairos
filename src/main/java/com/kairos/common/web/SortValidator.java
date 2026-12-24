package com.kairos.common.web;

import com.kairos.common.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.TreeSet;

/**
 * Restricts client-supplied sorting to a whitelist of properties, so that API users cannot
 * sort by (and thereby probe) internal fields such as password hashes.
 */
public final class SortValidator {

    private SortValidator() {
    }

    public static Pageable restrict(Pageable pageable, Set<String> allowed, Sort defaultSort) {
        if (pageable.getSort().isUnsorted()) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), defaultSort);
        }
        for (Sort.Order order : pageable.getSort()) {
            if (!allowed.contains(order.getProperty())) {
                throw new BadRequestException("Sorting by '" + order.getProperty()
                        + "' is not allowed. Allowed properties: " + new TreeSet<>(allowed));
            }
        }
        return pageable;
    }
}
