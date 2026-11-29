package com.apptive.backend.domain.auth.entity;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
@Entity
@Table(name = "login_challenges")
public class LoginChallenge {
	@Id
	@Column(length = 40, nullable = false)
	private String id;
	@Column(name = "nonce_hash", length = 64, nullable = false)
	private String nonceHash;
	@Column(name = "expires_at", nullable = false)
	private OffsetDateTime expiresAt;
	protected LoginChallenge() {
	}
	public LoginChallenge(String id, String nonceHash, OffsetDateTime expiresAt) {
		this.id = id;
		this.nonceHash = nonceHash;
		this.expiresAt = expiresAt;
	}
}
