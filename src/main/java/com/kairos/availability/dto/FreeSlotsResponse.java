package com.kairos.availability.dto;

import java.util.List;

public record FreeSlotsResponse(List<FreeInterval> intervals) {
}
