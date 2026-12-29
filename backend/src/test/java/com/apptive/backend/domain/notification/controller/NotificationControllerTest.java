package com.apptive.backend.domain.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.apptive.backend.common.auth.JwtTokenProvider;
import com.apptive.backend.domain.user.entity.AuthProvider;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationControllerTest {

	private static final String SETTINGS_PATH = "/api/v1/users/me/notification-settings";
	private static final String TOKEN_PATH = "/api/v1/users/me/push-token";
	private static final String SETTINGS = """
	    {"questionReminderEnabled":false,"questionReminderTime":"07:10","partnerAnswerEnabled":false}
	    """;
	private static final String TOKEN_BODY = """
	    {"token":"test-fcm-token"}
	    """;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private User parent;
	private User child;

	@BeforeEach
	void setUp() {
		parent = saveUser("usr_push_parent", Role.PARENT);
		child = saveUser("usr_push_child", Role.CHILD);
	}

	@AfterEach
	void tearDown() {
		userRepository.deleteById(parent.getId());
		userRepository.deleteById(child.getId());
	}

	@Test
	void defaultsAndUpdatesAreScopedToCurrentUser() throws Exception {
		mockMvc.perform(get(SETTINGS_PATH).header("Authorization", bearer(parent))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.questionReminderEnabled").value(true))
		    .andExpect(jsonPath("$.questionReminderTime").value("20:00"))
		    .andExpect(jsonPath("$.partnerAnswerEnabled").value(true));

		mockMvc
		    .perform(put(SETTINGS_PATH).header("Authorization", bearer(parent)).contentType(MediaType.APPLICATION_JSON)
		        .content(SETTINGS))
		    .andExpect(status().isOk()).andExpect(jsonPath("$.questionReminderEnabled").value(false))
		    .andExpect(jsonPath("$.questionReminderTime").value("07:10"))
		    .andExpect(jsonPath("$.partnerAnswerEnabled").value(false));

		mockMvc.perform(get(SETTINGS_PATH).header("Authorization", bearer(parent))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.questionReminderEnabled").value(false))
		    .andExpect(jsonPath("$.questionReminderTime").value("07:10"))
		    .andExpect(jsonPath("$.partnerAnswerEnabled").value(false));

		mockMvc.perform(get(SETTINGS_PATH).header("Authorization", bearer(child))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.questionReminderEnabled").value(true))
		    .andExpect(jsonPath("$.questionReminderTime").value("20:00"))
		    .andExpect(jsonPath("$.partnerAnswerEnabled").value(true));
	}

	@Test
	void rejectsInvalidTimesAndMissingFieldsWithoutSaving() throws Exception {
		for (String body : List.of(SETTINGS.replace("07:10", "07:15"), SETTINGS.replace("07:10", "24:00"),
		    SETTINGS.replace("07:10", "7:10"), """
		        {"questionReminderEnabled":true,"questionReminderTime":"20:00"}
		        """)) {
			mockMvc
			    .perform(put(SETTINGS_PATH).header("Authorization", bearer(parent))
			        .contentType(MediaType.APPLICATION_JSON).content(body))
			    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
		}

		mockMvc.perform(get(SETTINGS_PATH).header("Authorization", bearer(parent))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.questionReminderTime").value("20:00"));
	}

	@Test
	void tokenRegistrationIsIdempotentAndTransfersOwnership() throws Exception {
		register(parent);
		register(parent);
		assertThat(tokenOwners()).containsExactly(parent.getId());

		register(child);
		assertThat(tokenOwners()).containsExactly(child.getId());

		remove(parent);
		assertThat(tokenOwners()).containsExactly(child.getId());

		remove(child);
		remove(child);
		assertThat(tokenOwners()).isEmpty();
	}

	@Test
	void concurrentRegistrationsOfOneTokenKeepOneOwner() throws Exception {
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			Future<?> first = executor.submit(() -> registerAfterSignal(parent, ready, start));
			Future<?> second = executor.submit(() -> registerAfterSignal(child, ready, start));
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			first.get(10, TimeUnit.SECONDS);
			second.get(10, TimeUnit.SECONDS);
		} finally {
			executor.shutdownNow();
		}

		assertThat(tokenOwners()).hasSize(1).allMatch(id -> id.equals(parent.getId()) || id.equals(child.getId()));
	}

	@Test
	void rejectsBlankTokensAndRequiresAuthenticationForAllEndpoints() throws Exception {
		mockMvc
		    .perform(put(TOKEN_PATH).header("Authorization", bearer(parent)).contentType(MediaType.APPLICATION_JSON)
		        .content("""
		            {"token":" "}
		            """))
		    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
		mockMvc.perform(get(SETTINGS_PATH)).andExpect(status().isUnauthorized());
		mockMvc.perform(put(SETTINGS_PATH).contentType(MediaType.APPLICATION_JSON).content(SETTINGS))
		    .andExpect(status().isUnauthorized());
		mockMvc.perform(put(TOKEN_PATH).contentType(MediaType.APPLICATION_JSON).content(TOKEN_BODY))
		    .andExpect(status().isUnauthorized());
		mockMvc.perform(delete(TOKEN_PATH).contentType(MediaType.APPLICATION_JSON).content(TOKEN_BODY))
		    .andExpect(status().isUnauthorized());
	}

	private void register(User user) throws Exception {
		mockMvc.perform(put(TOKEN_PATH).header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
		    .content(TOKEN_BODY)).andExpect(status().isNoContent());
	}

	private void remove(User user) throws Exception {
		mockMvc.perform(delete(TOKEN_PATH).header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
		    .content(TOKEN_BODY)).andExpect(status().isNoContent());
	}

	private void registerAfterSignal(User user, CountDownLatch ready, CountDownLatch start) {
		try {
			ready.countDown();
			if (!start.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("등록 동시 실행 대기 시간 초과");
			}
			register(user);
		} catch (Exception exception) {
			throw new IllegalStateException(exception);
		}
	}

	private List<String> tokenOwners() {
		return jdbcTemplate.queryForList("select user_id from push_tokens where user_id in (?, ?)", String.class,
		    parent.getId(), child.getId());
	}

	private User saveUser(String id, Role role) {
		return userRepository.save(new User(id, "테스터", role, AuthProvider.KAKAO, id + "-subject",
		    OffsetDateTime.parse("2026-12-29T10:00:00+09:00")));
	}

	private String bearer(User user) {
		return "Bearer " + jwtTokenProvider.issue(user.getId(), user.getRole()).value();
	}
}
