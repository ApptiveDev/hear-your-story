package com.apptive.backend.infra.firebase;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.UUID;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import com.apptive.backend.domain.notification.service.PushGateway;
import com.apptive.backend.domain.notification.service.PushProperties;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
@Configuration
@EnableConfigurationProperties(PushProperties.class)
public class FirebasePushConfig {
	@Bean(destroyMethod = "close")
	public PushGateway pushGateway(PushProperties properties) {
		if (!properties.enabled())
			return (token, kind, id, ttl) -> PushGateway.Result.FAILED;
		try {
			byte[] json = Base64.getDecoder().decode(properties.firebaseServiceAccountBase64());
			var credentials = ServiceAccountCredentials.fromStream(new ByteArrayInputStream(json));
			var options = FirebaseOptions.builder().setCredentials(credentials).setProjectId(credentials.getProjectId())
			    .setConnectTimeout(5000).setReadTimeout(10000).setWriteTimeout(10000).build();
			return new FirebasePushGateway(FirebaseApp.initializeApp(options, "family-push-" + UUID.randomUUID()));
		} catch (Exception exception) {
			// 원본 자격증명 파싱 예외의 메시지를 시작 로그에 남기지 않는다.
			throw new IllegalStateException(
			    "PUSH_NOTIFICATION_ENABLED=true requires valid FIREBASE_SERVICE_ACCOUNT_BASE64 service-account JSON");
		}
	}
	// 기존 비동기 복구/삭제 작업의 기본 스케줄러와 FCM 통신을 분리한다.
	@Bean(name = "taskScheduler")
	public ThreadPoolTaskScheduler taskScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setPoolSize(1);
		scheduler.setThreadNamePrefix("scheduled-");
		return scheduler;
	}
	@Bean(name = "pushTaskScheduler")
	public ThreadPoolTaskScheduler pushTaskScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setPoolSize(1);
		scheduler.setThreadNamePrefix("push-");
		scheduler.setAwaitTerminationSeconds(10);
		return scheduler;
	}
}
