package com.apptive.backend.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
class PushClaimConcurrencyTest {
	@Autowired
	UserRepository users;
	@Autowired
	FamilyPairRepository pairs;
	@Autowired
	PushTokenService tokens;
	@Autowired
	PushOutboxRepository outbox;
	@Autowired
	JdbcTemplate jdbc;

	@Test
	void twoWorkersCannotClaimTheSameDeviceDelivery() throws Exception {
		// timestamp(6)에 정확히 표현되는 고정 시각으로 저장/조회 경계의 반올림을 피한다.
		var now = OffsetDateTime.parse("2026-12-29T11:00:00.123456Z");
		var parent = users.save(new User("usr_push_claim_parent", "부모", Role.PARENT, "claim-parent", now));
		var child = users.save(new User("usr_push_claim_child", "자녀", Role.CHILD, "claim-child", now));
		var pair = pairs.save(new FamilyPair("pair_push_claim", parent, child, now));
		var executor = Executors.newFixedThreadPool(2);
		try {
			tokens.registerToken(new AuthenticatedUser(parent.getId(), parent.getRole()), "test-claim-token");
			outbox.enqueue(parent.getId(), pair.getId(), null, now.toLocalDate(), PushKind.QUESTION_REMINDER,
			    "claim-race", now);
			String id = outbox.due(now).get(0);
			var ready = new CountDownLatch(2);
			var start = new CountDownLatch(1);
			var first = executor.submit(() -> {
				ready.countDown();
				start.await();
				return outbox.claim(id, "first", now);
			});
			var second = executor.submit(() -> {
				ready.countDown();
				start.await();
				return outbox.claim(id, "second", now);
			});
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(first.get(5, TimeUnit.SECONDS) ^ second.get(5, TimeUnit.SECONDS)).isTrue();
			assertThat(jdbc.queryForObject("select attempts from push_deliveries where id = ?", Integer.class, id))
			    .isEqualTo(1);
		} finally {
			executor.shutdownNow();
			outbox.deleteForUser(parent.getId());
			jdbc.update("delete from push_tokens where user_id = ?", parent.getId());
			pairs.deleteById(pair.getId());
			users.deleteById(parent.getId());
			users.deleteById(child.getId());
		}
	}
}
