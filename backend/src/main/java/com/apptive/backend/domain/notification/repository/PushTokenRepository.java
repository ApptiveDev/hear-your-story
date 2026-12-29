package com.apptive.backend.domain.notification.repository;

import java.time.OffsetDateTime;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Repository
public class PushTokenRepository {

	private final JdbcTemplate jdbcTemplate;

	public int updateOwner(String tokenHash, String userId, OffsetDateTime now) {
		return jdbcTemplate.update(
		    """
		        update push_tokens set registered_at = case when user_id = ? then registered_at else ? end, user_id = ? where token_hash = ?
		        """,
		    userId, now, userId, tokenHash);
	}

	public void insert(String tokenHash, String token, String userId, OffsetDateTime now) {
		jdbcTemplate.update("""
		    insert into push_tokens (token_hash, token, user_id, registered_at) values (?, ?, ?, ?)
		    """, tokenHash, token, userId, now);
	}

	public void deleteOwnedToken(String userId, String tokenHash) {
		jdbcTemplate.update("delete from push_tokens where user_id = ? and token_hash = ?", userId, tokenHash);
	}

	public void deleteAllByUserId(String userId) {
		jdbcTemplate.update("delete from push_tokens where user_id = ?", userId);
	}
}
