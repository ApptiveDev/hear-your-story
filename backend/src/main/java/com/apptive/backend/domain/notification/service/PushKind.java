package com.apptive.backend.domain.notification.service;
public enum PushKind {
	QUESTION_REMINDER("오늘의 질문이 도착했어요", "편할 때 이야기를 들려주세요"), PARTNER_ANSWERED("상대방의 답변이 도착했어요",
	    "나도 답하면 함께 열려요"), STORY_REVEALED("두 사람의 이야기가 열렸어요", "지금 함께 확인해 보세요");
	private final String title;
	private final String body;
	PushKind(String title, String body) {
		this.title = title;
		this.body = body;
	}
	public String title() {
		return title;
	}
	public String body() {
		return body;
	}
}
