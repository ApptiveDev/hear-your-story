package com.apptive.backend.domain.auth.repository;
import java.time.OffsetDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.apptive.backend.domain.auth.entity.LoginChallenge;
public interface LoginChallengeRepository extends JpaRepository<LoginChallenge, String> {
	@Modifying
	@Query("delete from LoginChallenge c where c.id=:id and c.nonceHash=:hash and c.expiresAt>:now")
	int consume(@Param("id") String id, @Param("hash") String hash, @Param("now") OffsetDateTime now);
	@Modifying
	@Query("delete from LoginChallenge c where c.expiresAt<=:now")
	int deleteExpired(@Param("now") OffsetDateTime now);
}
