package com.apptive.backend.domain.question;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.apptive.backend.common.config.TimeConfig;
import com.apptive.backend.common.exception.BusinessException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.question.repository.QuestionRepository;

@Service
public class QuestionSelector {
	private final QuestionRepository questionRepository;
	private final boolean sequenceEnabled;

	public QuestionSelector(QuestionRepository questionRepository,
	    @Value("${app.questions.sequence-enabled:false}") boolean sequenceEnabled) {
		this.questionRepository = questionRepository;
		this.sequenceEnabled = sequenceEnabled;
	}

	public Question select(FamilyPair pair, LocalDate today) {
		return findAvailable(pair, today)
		    .orElseThrow(() -> new BusinessException(ErrorCode.TODAY_ASSIGNMENT_NOT_FOUND));
	}

	public Optional<Question> findAvailable(FamilyPair pair, LocalDate today) {
		if (!sequenceEnabled) {
			return questionRepository.findByScheduledDateAndActiveTrue(today);
		}
		LocalDate pairedDate = pair.getPairedAt().atZoneSameInstant(TimeConfig.SERVICE_ZONE_ID).toLocalDate();
		long dayNumber = ChronoUnit.DAYS.between(pairedDate, today) + 1;
		if (dayNumber < 1 || dayNumber > Integer.MAX_VALUE) {
			return Optional.empty();
		}
		return questionRepository.findByDayNumberAndActiveTrue((int) dayNumber);
	}
}
