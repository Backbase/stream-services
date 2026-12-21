package com.backbase.stream.configuration;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Setter
@Getter
@ConfigurationProperties("backbase.stream.access.control")
@Validated
public class AccessControlConfigurationProperties {

    @Min(1)
    private int userContextPageSize = 10;

    @Min(1)
    private int concurrency = 1;

    /**
     * When {@code true}, a user whose permission assignment access-control refuses because another assignment for
     * this user and service agreement is waiting for approval is skipped with a warning, and the other users are still
     * assigned. When {@code false}, the default, such a refusal fails the ingestion.
     */
    private boolean skipPendingApprovals = false;
}
