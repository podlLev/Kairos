package com.kairos.scheduling;

import com.kairos.common.config.OpenApiConfig;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.scheduling.dto.SlotProposalResponse;
import com.kairos.scheduling.dto.SuggestSlotsRequest;
import com.kairos.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meetings/{id}")
@RequiredArgsConstructor
@Tag(name = "Scheduling")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class SchedulingController {

    private final SlotSuggestionService suggestionService;

    @PostMapping("/suggest-slots")
    @Operation(summary = "Find the best times for a draft meeting; the result replaces earlier suggestions")
    public List<SlotProposalResponse> suggest(@AuthenticationPrincipal Jwt jwt,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody SuggestSlotsRequest request) {
        return suggestionService.suggest(id, request, AuthenticatedUser.from(jwt));
    }

    @GetMapping("/proposals")
    @Operation(summary = "The stored suggestions of a meeting, best first")
    public List<SlotProposalResponse> proposals(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return suggestionService.proposals(id, AuthenticatedUser.from(jwt));
    }

    @PostMapping("/proposals/{proposalId}/select")
    @Operation(summary = "Choose a suggestion: confirms the meeting at that time")
    public MeetingResponse select(@AuthenticationPrincipal Jwt jwt,
                                  @PathVariable UUID id,
                                  @PathVariable UUID proposalId) {
        return suggestionService.select(id, proposalId, AuthenticatedUser.from(jwt));
    }
}
