package com.apptive.backend.domain.question;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.user.entity.Role;

class QuestionTextTest {
	@Test
	void oldAndBlankChildTextFallBackToCommonQuestion() {
		Question question = new Question("qst_common", LocalDate.of(2026, 11, 29), "공통 질문", "FAMILY", null, true);
		assertThat(question.textFor(Role.CHILD)).isEqualTo("공통 질문");
		question.updateChildText("  ");
		assertThat(question.textFor(Role.CHILD)).isEqualTo("공통 질문");
		question.updateChildText("  자녀 질문  ");
		assertThat(question.textFor(Role.PARENT)).isEqualTo("공통 질문");
		assertThat(question.textFor(Role.CHILD)).isEqualTo("자녀 질문");
	}
}
