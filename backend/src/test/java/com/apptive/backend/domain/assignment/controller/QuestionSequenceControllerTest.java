package com.apptive.backend.domain.assignment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.JwtTokenProvider;
import com.apptive.backend.domain.assignment.entity.Assignment;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.question.repository.QuestionRepository;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

@SpringBootTest(properties = "app.questions.sequence-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class QuestionSequenceControllerTest {
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository users;
	@Autowired
	private FamilyPairRepository pairs;
	@Autowired
	private QuestionRepository questions;
	@Autowired
	private AssignmentRepository assignments;
	@Autowired
	private JwtTokenProvider tokens;
	@Autowired
	private Clock clock;

	@Test
	void differentSignupDatesShareSequenceSincePairingAndPreserveExistingAssignment() throws Exception {
		OffsetDateTime now = OffsetDateTime.now(clock);
		User parent = users.save(new User("usr_seq_parent", "부모", Role.PARENT, "seq-parent", now.minusDays(10)));
		User child = users.save(new User("usr_seq_child", "자녀", Role.CHILD, "seq-child", now.minusDays(20)));
		FamilyPair pair = pairs.save(new FamilyPair("pair_seq", parent, child, now.minusDays(4)));
		Question day5 = questions.save(Question.sequential("qst_seq_5", 5, "어릴 때 놀이", "요즘 놀이", "FAMILY"));
		mockMvc.perform(get("/api/v1/today").header("Authorization", bearer(parent))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.assignment.question.id").value(day5.getId()))
		    .andExpect(jsonPath("$.assignment.question.text").value("어릴 때 놀이"));
		Assignment saved = assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), LocalDate.now(clock))
		    .orElseThrow();
		mockMvc.perform(get("/api/v1/today").header("Authorization", bearer(child))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.assignment.id").value(saved.getId()))
		    .andExpect(jsonPath("$.assignment.question.text").value("요즘 놀이"));
		assertThat(assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), LocalDate.now(clock))).contains(saved);

		// 재페어링은 새 연결일을 기준으로 1번부터 시작한다.
		pair.deactivate(now);
		pairs.flush();
		FamilyPair newPair = pairs.save(new FamilyPair("pair_seq_new", parent, child, now));
		questions.save(Question.sequential("qst_seq_1", 1, "첫 질문", null, "FAMILY"));
		mockMvc.perform(get("/api/v1/today").header("Authorization", bearer(child))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.assignment.question.text").value("첫 질문"));
		assertThat(assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), LocalDate.now(clock))).contains(saved);
		assertThat(assignments.findByFamilyPair_IdAndAssignedDate(newPair.getId(), LocalDate.now(clock))).isPresent();
	}

	@Test
	void alreadyAssignedCalendarQuestionIsKeptWhenSequenceIsEnabled() throws Exception {
		OffsetDateTime now = OffsetDateTime.now(clock);
		User parent = users.save(new User("usr_old_parent", "부모", Role.PARENT, "old-parent", now));
		User child = users.save(new User("usr_old_child", "자녀", Role.CHILD, "old-child", now));
		FamilyPair pair = pairs.save(new FamilyPair("pair_old", parent, child, now));
		Question oldQuestion = questions
		    .save(new Question("qst_old", LocalDate.of(1999, 1, 1), "기존 질문", "FAMILY", null, true));
		assignments.save(new Assignment("asg_old", pair, oldQuestion, LocalDate.now(clock), now));
		mockMvc.perform(get("/api/v1/today").header("Authorization", bearer(child))).andExpect(status().isOk())
		    .andExpect(jsonPath("$.assignment.id").value("asg_old"))
		    .andExpect(jsonPath("$.assignment.question.text").value("기존 질문"));
	}

	private String bearer(User user) {
		return "Bearer " + tokens.issue(user.getId(), user.getRole()).value();
	}
}
