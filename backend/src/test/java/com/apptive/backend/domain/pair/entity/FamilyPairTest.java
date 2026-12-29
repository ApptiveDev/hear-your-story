package com.apptive.backend.domain.pair.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;

class FamilyPairTest {
	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T11:00:00Z");
	private final User parent = new User("usr_parent", "부모", Role.PARENT, "parent-device", NOW);
	private final User child = new User("usr_child", "자녀", Role.CHILD, "child-device", NOW);
	private final FamilyPair pair = new FamilyPair("pair_test", parent, child, NOW);

	@Test
	void recognizesOnlyItsMembersAndStopsBeingEligibleAfterDisconnection() {
		assertThat(pair.hasMember(parent.getId())).isTrue();
		assertThat(pair.hasMember(child.getId())).isTrue();
		assertThat(pair.hasMember("usr_other")).isFalse();
		assertThat(pair.hasActiveMembers()).isTrue();
		pair.deactivate(NOW);
		assertThat(pair.hasActiveMembers()).isFalse();
	}

	@ParameterizedTest
	@EnumSource(Role.class)
	void eitherMembersDeletionMakesPairIneligible(Role role) {
		(role == Role.PARENT ? parent : child).requestDeletion(NOW);
		assertThat(pair.isActive()).isTrue();
		assertThat(pair.hasActiveMembers()).isFalse();
	}
}
