package com.backbase.stream.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class SkipPendingApprovalsPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void skippingPendingApprovalsIsOffByDefault() {
        contextRunner.run(context -> {
            assertThat(context.getBean(UserManagementProperties.class).isSkipPendingApprovals()).isFalse();
            assertThat(context.getBean(AccessControlConfigurationProperties.class).isSkipPendingApprovals()).isFalse();
        });
    }

    @Test
    void skippingPendingApprovalsIsSwitchedOnPerService() {
        contextRunner
            .withPropertyValues(
                "backbase.stream.user.management.skip-pending-approvals=true",
                "backbase.stream.access.control.skip-pending-approvals=true")
            .run(context -> {
                assertThat(context.getBean(UserManagementProperties.class).isSkipPendingApprovals()).isTrue();
                assertThat(context.getBean(AccessControlConfigurationProperties.class).isSkipPendingApprovals())
                    .isTrue();
            });
    }

    @Configuration
    @EnableConfigurationProperties({UserManagementProperties.class, AccessControlConfigurationProperties.class})
    static class PropertiesConfiguration {

    }
}
