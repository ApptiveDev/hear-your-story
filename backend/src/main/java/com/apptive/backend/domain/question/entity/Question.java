package com.apptive.backend.domain.question.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.apptive.backend.domain.user.entity.Role;

import lombok.Getter;

@Getter
@Entity
@Table(name = "questions")
public class Question {

	@Id
	@Column(length = 40, nullable = false, updatable = false)
	private String id;

	@Column(name = "scheduled_date", unique = true)
	private LocalDate scheduledDate;

	@Column(name = "day_number", unique = true)
	private Integer dayNumber;

	@Column(length = 500, nullable = false)
	private String text;

	@Column(name = "child_text", length = 500)
	private String childText;

	@Column(length = 50, nullable = false)
	private String category;

	@Column(name = "audio_url", length = 1000)
	private String audioUrl;

	@Column(nullable = false)
	private boolean active;

	protected Question() {
	}

	public Question(String id, LocalDate scheduledDate, String text, String category, String audioUrl, boolean active) {
		this.id = id;
		updateFromSeed(scheduledDate, text, category, audioUrl, active);
	}

	public static Question sequential(String id, int dayNumber, String text, String childText, String category) {
		if (dayNumber < 1) {
			throw new IllegalArgumentException("Question day number must be positive");
		}
		Question question = new Question(id, null, text, category, null, true);
		question.dayNumber = dayNumber;
		question.updateChildText(childText);
		return question;
	}

	public String textFor(Role role) {
		return role == Role.CHILD && childText != null && !childText.isBlank() ? childText : text;
	}

	public void updateChildText(String childText) {
		this.childText = childText == null || childText.isBlank() ? null : childText.trim();
	}

	public void updateFromSeed(LocalDate scheduledDate, String text, String category, String audioUrl, boolean active) {
		this.scheduledDate = scheduledDate;
		this.text = text;
		this.category = category;
		this.audioUrl = audioUrl;
		this.active = active;
	}

}
