package com.apptive.backend.domain.question;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.apptive.backend.common.exception.BusinessException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.question.repository.QuestionRepository;

class QuestionSelectorTest {
	private final QuestionRepository repository = mock(QuestionRepository.class);
	private final FamilyPair pair = new FamilyPair("pair_sequence", null, null,
	    OffsetDateTime.parse("2026-11-28T15:05:00Z"));

	@ParameterizedTest
	@CsvSource({"2026-11-29,1", "2026-11-30,2", "2026-12-05,7", "2027-03-08,100"})
	void selectsCalendarDaySincePairingInKorea(String today, int expectedDay) {
		Question question = Question.sequential("qst_seq", expectedDay, "부모 질문", "자녀 질문", "FAMILY");
		when(repository.findByDayNumberAndActiveTrue(expectedDay)).thenReturn(Optional.of(question));
		assertThat(new QuestionSelector(repository, true).select(pair, LocalDate.parse(today))).isSameAs(question);
		verify(repository, never()).findByScheduledDateAndActiveTrue(any());
	}

	@Test
	void missingOrInactiveDayDoesNotLoopOrFallBackToCalendarQuestions() {
		when(repository.findByDayNumberAndActiveTrue(101)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> new QuestionSelector(repository, true).select(pair, LocalDate.of(2027, 3, 9)))
		    .isInstanceOfSatisfying(BusinessException.class,
		        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TODAY_ASSIGNMENT_NOT_FOUND));
		verify(repository, never()).findByScheduledDateAndActiveTrue(any());
	}

	@Test
	void datesBeforePairingAreRejected() {
		assertThatThrownBy(() -> new QuestionSelector(repository, true).select(pair, LocalDate.of(2026, 11, 28)))
		    .isInstanceOf(BusinessException.class);
		verifyNoInteractions(repository);
	}

	@Test
	void disabledFlagPreservesCalendarSelection() {
		LocalDate today = LocalDate.of(2026, 11, 30);
		Question question = new Question("qst_calendar", today, "공통 질문", "FAMILY", null, true);
		when(repository.findByScheduledDateAndActiveTrue(today)).thenReturn(Optional.of(question));
		assertThat(new QuestionSelector(repository, false).select(pair, today)).isSameAs(question);
		verify(repository, never()).findByDayNumberAndActiveTrue(anyInt());
	}

	@Test
	void availabilityLookupRepresentsMissingQuestionsWithoutBusinessFailure() {
		when(repository.findByScheduledDateAndActiveTrue(any())).thenReturn(Optional.empty());
		when(repository.findByDayNumberAndActiveTrue(anyInt())).thenReturn(Optional.empty());
		assertThat(new QuestionSelector(repository, false).findAvailable(pair, LocalDate.of(2026, 11, 30))).isEmpty();
		assertThat(new QuestionSelector(repository, true).findAvailable(pair, LocalDate.of(2026, 11, 30))).isEmpty();
		assertThat(new QuestionSelector(repository, true).findAvailable(pair, LocalDate.of(2026, 11, 28))).isEmpty();
	}
}
