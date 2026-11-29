package com.apptive.backend.infra.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.apptive.backend.domain.recording.service.AudioProcessingException;

class OpenAiStorySummarizerTest {

	private static final String TRANSCRIPT = "점심에는 우동을 먹었어요. 저녁에는 김밥을 먹었어요. 다음에도 우동을 먹고 싶어요.";

	private MockRestServiceServer server;
	private OpenAiStorySummarizer summarizer;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		OpenAiProperties properties = new OpenAiProperties("test-key", "https://api.openai.test/v1",
		    "gpt-4o-mini-transcribe", "gpt-4o-mini", "gpt-4o-mini-tts", "alloy", Duration.ofSeconds(1),
		    Duration.ofSeconds(5));
		summarizer = new OpenAiStorySummarizer(builder.baseUrl(properties.baseUrl()).build(), properties);
	}

	@Test
	void preservesSingleWordWithoutCallingModel() {
		assertThat(summarizer.summarize("짜장면")).isEqualTo("짜장면");
		server.verify();
	}

	@Test
	void doesNotStoreInventedNarrative() {
		String transcript = "점심에는 우동을 먹었어요. 저녁에는 김밥을 먹었어요.";
		server.expect(requestTo("https://api.openai.test/v1/responses"))
		    .andRespond(withSuccess("{\"output_text\":\"어릴 때 가족과 함께 먹었던 음식이 그리워요.\"}", MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize(transcript)).isEqualTo(transcript);
		server.verify();
	}

	@Test
	void summarizesTranscriptWithoutStoringResponse() {
		server.expect(requestTo("https://api.openai.test/v1/responses")).andExpect(method(HttpMethod.POST))
		    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
		    .andExpect(jsonPath("$.store").value(false)).andExpect(jsonPath("$.text.format.type").value("json_schema"))
		    .andExpect(jsonPath("$.text.format.strict").value(true))
		    .andExpect(jsonPath("$.text.format.schema.additionalProperties").value(false))
		    .andExpect(jsonPath("$.text.format.schema.properties.sentence_ids.items.enum[2]").value(2))
		    .andExpect(jsonPath("$.input", containsString("점심에는 우동을 먹었어요.")))
		    .andRespond(withSuccess("{\"output_text\":\"{\\\"sentence_ids\\\":[0,2]}\"}", MediaType.APPLICATION_JSON));

		String summary = summarizer.summarize(TRANSCRIPT);

		assertThat(summary).isEqualTo("점심에는 우동을 먹었어요. 다음에도 우동을 먹고 싶어요.");
		server.verify();
	}

	@Test
	void readsTextFromRawResponseOutput() {
		server.expect(requestTo("https://api.openai.test/v1/responses")).andRespond(withSuccess("""
		    {
		      "output": [{
		        "content": [{"type":"output_text","text":"{\\"sentence_ids\\":[1]}"}]
		      }]
		    }
		    """, MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize(TRANSCRIPT)).isEqualTo("저녁에는 김밥을 먹었어요.");
		server.verify();
	}

	@ParameterizedTest
	@ValueSource(strings = {" 짜장면 ", "짬뽕이 좋아요.", "아니요.", "이유는 없어요."})
	void preservesShortAnswerAndNegation(String transcript) {
		assertThat(summarizer.summarize(transcript)).isEqualTo(transcript.strip());
		server.verify();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "null", "[]", "{\"sentence_ids\":[]}", "{\"sentence_ids\":null}",
	        "{\"sentence_ids\":[-1]}", "{\"sentence_ids\":[3]}", "{\"sentence_ids\":[1,0]}", "{\"sentence_ids\":[0,0]}",
	        "{\"sentence_ids\":[0.5]}", "{\"sentence_ids\":[\"0\"]}", "{\"sentence_ids\":[2147483648]}",
	        "{\"sentence_ids\":[0],\"story\":\"새로운 이야기\"}", "{\"sentence_ids\":[0]} {\"story\":\"새로운 이야기\"}"})
	void invalidSelectionsKeepOriginalWithoutAddingOrReordering(String selection) {
		var json = new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode();
		json.put("output_text", selection);
		server.expect(requestTo("https://api.openai.test/v1/responses"))
		    .andRespond(withSuccess(json.toString(), MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize(TRANSCRIPT)).isEqualTo(TRANSCRIPT);
		server.verify();
	}

	@Test
	void incompleteResponseKeepsOriginalEvenIfSelectionLooksValid() {
		server.expect(requestTo("https://api.openai.test/v1/responses")).andRespond(withSuccess(
		    "{\"status\":\"incomplete\",\"output_text\":\"{\\\"sentence_ids\\\":[0]}\"}", MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize(TRANSCRIPT)).isEqualTo(TRANSCRIPT);
		server.verify();
	}

	@Test
	void preservesDecimalNumbersInsideSelectedSentences() {
		server.expect(requestTo("https://api.openai.test/v1/responses"))
		    .andRespond(withSuccess("{\"output_text\":\"{\\\"sentence_ids\\\":[0]}\"}", MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize("오늘 3.5km 걸었어요. 산책 후 우유를 마셨어요.")).isEqualTo("오늘 3.5km 걸었어요.");
		server.verify();
	}

	@Test
	void rejectsEmptyModelOutput() {
		server.expect(requestTo("https://api.openai.test/v1/responses"))
		    .andRespond(withSuccess("{\"output_text\":\" \"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> summarizer.summarize(TRANSCRIPT)).isInstanceOf(AudioProcessingException.class)
		    .satisfies(exception -> assertThat(((AudioProcessingException) exception).failureCode())
		        .isEqualTo("OPENAI_LLM_EMPTY"));
		server.verify();
	}

	@Test
	void mapsProviderFailure() {
		server.expect(requestTo("https://api.openai.test/v1/responses")).andRespond(withServerError());

		assertThatThrownBy(() -> summarizer.summarize(TRANSCRIPT)).isInstanceOf(AudioProcessingException.class)
		    .satisfies(exception -> assertThat(((AudioProcessingException) exception).failureCode())
		        .isEqualTo("OPENAI_LLM_FAILED"));
		server.verify();
	}
}
