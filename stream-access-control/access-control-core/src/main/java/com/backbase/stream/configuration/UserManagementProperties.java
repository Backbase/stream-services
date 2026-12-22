package com.backbase.stream.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Setter
@Getter
@ConfigurationProperties("backbase.stream.user.management")
public class UserManagementProperties {

    private boolean updateIdentity = true;

    /**
     * When {@code true}, an identity update that user-manager refuses because a change for this user is waiting for
     * approval ({@code 403 APPROVAL_ALREADY_EXISTS}) is skipped with a warning, and the ingestion goes on. When
     * {@code false}, the default, such a refusal fails the ingestion.
     */
    private boolean skipPendingApprovals = false;

}
