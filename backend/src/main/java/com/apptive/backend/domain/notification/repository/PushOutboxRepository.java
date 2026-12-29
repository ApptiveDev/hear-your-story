package com.apptive.backend.domain.notification.repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.apptive.backend.domain.notification.service.PushKind;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PushOutboxRepository {
	private final JdbcTemplate jdbc;
	public record Device(String hash, OffsetDateTime registeredAt) {
	}
	// 토큰 원문이 자동 생성 toString/로그에 포함되지 않게 한다.
	public static final class Delivery {
		public final String eventId, userId, pairId, assignmentId, tokenHash, token;
		public final LocalDate date;
		public final PushKind kind;
		public final int attempts;
		public final OffsetDateTime registeredAt;
		Delivery(ResultSet rs) throws SQLException {
			eventId = rs.getString("event_id");
			userId = rs.getString("user_id");
			pairId = rs.getString("pair_id");
			assignmentId = rs.getString("assignment_id");
			tokenHash = rs.getString("token_hash");
			token = rs.getString("token");
			date = rs.getObject("service_date", LocalDate.class);
			kind = PushKind.valueOf(rs.getString("kind"));
			attempts = rs.getInt("attempts");
			registeredAt = rs.getObject("token_registered_at", OffsetDateTime.class);
		}
	}
	public List<Device> devices(String userId) {
		return jdbc.query("select token_hash, registered_at from push_tokens where user_id = ?",
		    (rs, n) -> new Device(rs.getString(1), rs.getObject(2, OffsetDateTime.class)), userId);
	}
	public boolean exists(String key) {
		return Boolean.TRUE.equals(
		    jdbc.queryForObject("select count(*) > 0 from push_events where event_key = ?", Boolean.class, key));
	}
	// 호출자는 가족/사용자 잠금을 보유한다. 외부 통신 없이 제출과 같은 트랜잭션에 저장한다.
	public void enqueue(String userId, String pairId, String assignmentId, LocalDate date, PushKind kind, String key,
	    OffsetDateTime now) {
		if (exists(key))
			return;
		List<Device> devices = devices(userId);
		if (devices.isEmpty())
			return;
		String eventId = "pev_" + UUID.randomUUID().toString().replace("-", "");
		jdbc.update(
		    "insert into push_events(id,user_id,pair_id,assignment_id,service_date,kind,event_key,created_at) values(?,?,?,?,?,?,?,?)",
		    eventId, userId, pairId, assignmentId, date, kind.name(), key, now);
		for (Device device : devices)
			jdbc.update(
			    "insert into push_deliveries(id,event_id,token_hash,token_registered_at,next_attempt_at) values(?,?,?,?,?)",
			    "pdl_" + UUID.randomUUID().toString().replace("-", ""), eventId, device.hash(), device.registeredAt(),
			    now);
	}
	public List<String> reminderCandidates(LocalDate date, String time) {
		return reminderCandidates(date, time, "");
	}
	public List<String> reminderCandidates(LocalDate date, String time, String afterUserId) {
		return jdbc.queryForList(
		    """
		        select u.id from app_users u
		        join family_pairs p on p.deactivated_at is null and (p.parent_id = u.id or p.child_id = u.id)
		        join app_users parent on parent.id = p.parent_id and parent.account_status = 'ACTIVE'
		        join app_users child on child.id = p.child_id and child.account_status = 'ACTIVE'
		        where u.account_status = 'ACTIVE' and u.question_reminder_enabled = true and u.question_reminder_time <= ?
		        and u.id > ?
		        and exists(select 1 from push_tokens t where t.user_id = u.id)
		        and not exists(select 1 from push_events e where e.user_id = u.id and e.service_date = ? and e.kind = 'QUESTION_REMINDER')
		        and not exists(select 1 from assignments a where a.pair_id = p.id and a.assigned_date = ?
		            and ((u.role = 'PARENT' and exists(select 1 from recordings r where r.assignment_id = a.id))
		              or (u.role = 'CHILD' and exists(select 1 from child_answers ca where ca.assignment_id = a.id))))
		        order by u.id limit 200
		        """,
		    String.class, time, afterUserId, date, date);
	}
	public void recoverExpired(OffsetDateTime now) {
		jdbc.update(
		    "update push_deliveries set status = case when attempts >= 5 then 'FAILED' else 'PENDING' end, claim_id = null, lease_until = null where status = 'SENDING' and lease_until <= ?",
		    now);
	}
	public List<String> due(OffsetDateTime now) {
		return jdbc.queryForList(
		    "select id from push_deliveries where status = 'PENDING' and attempts < 5 and next_attempt_at <= ? order by next_attempt_at,id limit 50",
		    String.class, now);
	}
	public boolean claim(String id, String claim, OffsetDateTime now) {
		return jdbc.update(
		    "update push_deliveries set status = 'SENDING', attempts = attempts + 1, claim_id = ?, lease_until = ? where id = ? and status = 'PENDING' and attempts < 5 and next_attempt_at <= ?",
		    claim, now.plusMinutes(2), id, now) == 1;
	}
	public Delivery delivery(String id, String claim) {
		return jdbc.query(
		    """
		        select d.*,e.user_id,e.pair_id,e.assignment_id,e.service_date,e.kind,t.token
		        from push_deliveries d join push_events e on e.id = d.event_id
		        join push_tokens t on t.token_hash = d.token_hash and t.user_id = e.user_id and t.registered_at = d.token_registered_at
		        where d.id = ? and d.claim_id = ? and d.status = 'SENDING'
		        """,
		    (rs, n) -> new Delivery(rs), id, claim).stream().findFirst().orElse(null);
	}
	public void finish(String id, String claim, String status, OffsetDateTime next) {
		jdbc.update(
		    "update push_deliveries set status = ?, next_attempt_at = ?, claim_id = null, lease_until = null where id = ? and claim_id = ? and status = 'SENDING'",
		    status, next, id, claim);
	}
	public void removeInvalidToken(Delivery d) {
		jdbc.update("delete from push_tokens where token_hash = ? and user_id = ? and registered_at = ?", d.tokenHash,
		    d.userId, d.registeredAt);
	}
	public void deleteForUser(String userId) {
		jdbc.update("delete from push_events where user_id = ?", userId);
	}
	public void purge(LocalDate before) {
		jdbc.update("delete from push_events where service_date < ?", before);
	}
}
