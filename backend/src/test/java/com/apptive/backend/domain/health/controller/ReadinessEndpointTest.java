package com.apptive.backend.domain.health.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.actuate.health.HealthContributorRegistry;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReadinessEndpointTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HealthContributorRegistry contributors;

	@Autowired
	private ApplicationContext context;

	@Test
	void readyApplicationWithConnectedDatabaseIsPublic() throws Exception {
		mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
		    .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
	}

	@Test
	void readinessDoesNotRequireAValidBearerToken() throws Exception {
		mockMvc.perform(get("/actuator/health/readiness").header("Authorization", "Bearer invalid-token"))
		    .andExpect(status().isOk()).andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
	}

	@Test
	void databaseFailureReturnsUnavailableWithoutExposingDetails() throws Exception {
		HealthContributor database = contributors.getContributor("db");
		try {
			contributors.unregisterContributor("db");
			contributors.registerContributor("db",
			    (HealthIndicator) () -> Health.down().withDetail("database", "private-database-detail").build());
			mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isServiceUnavailable())
			    .andExpect(content().json("{\"status\":\"DOWN\"}", JsonCompareMode.STRICT));
			// 기존 health 계약은 DB 장애와 관계없이 유지한다.
			mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
		} finally {
			contributors.unregisterContributor("db");
			contributors.registerContributor("db", database);
		}
	}

	@Test
	void refusingTrafficReturnsUnavailable() throws Exception {
		try {
			AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);
			mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isServiceUnavailable())
			    .andExpect(content().json("{\"status\":\"OUT_OF_SERVICE\"}", JsonCompareMode.STRICT));
		} finally {
			AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"/actuator", "/actuator/health", "/actuator/health/liveness", "/actuator/env",
	        "/actuator/metrics", "/actuator/health/readiness/db"})
	void otherActuatorPathsAreNotPublic(String path) throws Exception {
		mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@WithMockUser
	@ValueSource(strings = {"/actuator", "/actuator/health", "/actuator/health/liveness", "/actuator/env",
	        "/actuator/metrics", "/actuator/health/readiness/db"})
	void applicationUsersCannotAccessOtherActuatorPaths(String path) throws Exception {
		mockMvc.perform(get(path)).andExpect(status().isForbidden());
	}

	@Test
	void readinessDoesNotAllowUnauthenticatedPost() throws Exception {
		mockMvc.perform(post("/actuator/health/readiness")).andExpect(status().isUnauthorized());
	}
}
