package com.kairos.common;

import com.kairos.common.exception.BadRequestException;
import com.kairos.common.web.SortValidator;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortValidatorTest {

    private static final Set<String> ALLOWED = Set.of("name", "createdAt");

    @Test
    void appliesDefaultSortWhenClientSentNone() {
        Pageable result = SortValidator.restrict(PageRequest.of(2, 10), ALLOWED, Sort.by("name"));

        assertThat(result.getPageNumber()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getSort()).isEqualTo(Sort.by("name"));
    }

    @Test
    void keepsAllowedSortUntouched() {
        Pageable requested = PageRequest.of(0, 5, Sort.by("createdAt").descending());

        assertThat(SortValidator.restrict(requested, ALLOWED, Sort.by("name"))).isSameAs(requested);
    }

    @Test
    void rejectsSortingByNonWhitelistedProperty() {
        Pageable requested = PageRequest.of(0, 5, Sort.by("passwordHash"));

        assertThatThrownBy(() -> SortValidator.restrict(requested, ALLOWED, Sort.by("name")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("passwordHash");
    }
}
