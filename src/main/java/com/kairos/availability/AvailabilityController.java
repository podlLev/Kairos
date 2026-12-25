package com.kairos.availability;

import com.kairos.availability.dto.BusySlotRequest;
import com.kairos.availability.dto.BusySlotResponse;
import com.kairos.availability.dto.FreeSlotsRequest;
import com.kairos.availability.dto.FreeSlotsResponse;
import com.kairos.availability.dto.SaveWorkingHoursRequest;
import com.kairos.availability.dto.WorkingHoursResponse;
import com.kairos.common.config.OpenApiConfig;
import com.kairos.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A user's own working hours and busy slots, plus the free-window search across users. */
@RestController
@RequestMapping("/api/availability")
@RequiredArgsConstructor
@Tag(name = "Availability")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AvailabilityController {

    private static final Duration DEFAULT_LIST_RANGE = Duration.ofDays(30);

    private final WorkingHoursService workingHoursService;
    private final BusySlotService busySlotService;
    private final FreeIntervalService freeIntervalService;
    private final Clock clock;

    @GetMapping("/working-hours")
    @Operation(summary = "Get my weekly working hours (the default schedule if none is configured)")
    public WorkingHoursResponse workingHours(@AuthenticationPrincipal Jwt jwt) {
        return workingHoursService.get(AuthenticatedUser.from(jwt).id());
    }

    @PutMapping("/working-hours")
    @Operation(summary = "Replace my weekly working hours; days that are not listed are days off")
    public WorkingHoursResponse replaceWorkingHours(@AuthenticationPrincipal Jwt jwt,
                                                    @Valid @RequestBody SaveWorkingHoursRequest request) {
        return workingHoursService.replace(AuthenticatedUser.from(jwt).id(), request);
    }

    @GetMapping("/busy-slots")
    @Operation(summary = "List my busy slots in a range (default: the next 30 days)")
    public List<BusySlotResponse> busySlots(@AuthenticationPrincipal Jwt jwt,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to) {
        Instant start = from != null ? from : clock.instant();
        Instant end = to != null ? to : start.plus(DEFAULT_LIST_RANGE);
        return busySlotService.list(AuthenticatedUser.from(jwt).id(), start, end);
    }

    @PostMapping("/busy-slots")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Mark a period as busy (type PERSONAL or OUT_OF_OFFICE)")
    public BusySlotResponse createBusySlot(@AuthenticationPrincipal Jwt jwt,
                                           @Valid @RequestBody BusySlotRequest request) {
        return busySlotService.create(AuthenticatedUser.from(jwt).id(), request);
    }

    @DeleteMapping("/busy-slots/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete one of my busy slots")
    public void deleteBusySlot(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        busySlotService.delete(AuthenticatedUser.from(jwt).id(), id);
    }

    @PostMapping("/free-slots")
    @Operation(summary = "Find windows in which all the given users are free for a given duration")
    public FreeSlotsResponse freeSlots(@Valid @RequestBody FreeSlotsRequest request) {
        return freeIntervalService.find(request);
    }
}
