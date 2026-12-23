package com.kairos.ai;

import com.kairos.common.entity.BaseEntity;
import com.kairos.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Audit record of one request to the language model (used for admin statistics and quality analysis). */
@Entity
@Table(name = "ai_request_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiRequestLog extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "raw_prompt", nullable = false, columnDefinition = "text")
    private String rawPrompt;

    @Column(name = "parsed_json", columnDefinition = "text")
    private String parsedJson;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "success", nullable = false)
    private boolean success;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;
}
