package com.apptive.backend.common.config;

import java.util.Map;

import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.apptive.backend.infra.storage.RecordingStorage;

@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

	@Bean(name = "recordingTaskExecutor")
	@DependsOn("entityManagerFactory")
	public ThreadPoolTaskExecutor recordingTaskExecutor(RecordingStorage recordingStorage) {
		// 저장소 주입은 R2 클라이언트도 executor의 대기 이후 종료되도록 의존성을 등록한다.
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(2);
		executor.setMaxPoolSize(4);
		executor.setQueueCapacity(100);
		executor.setThreadNamePrefix("recording-");
		// HTTP 종료 대기 30초 + 작업 대기 20초 + 여유 시간을 Railway Draining 60초 안에 둔다.
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(20);
		executor.setTaskDecorator(task -> {
			Map<String, String> context = MDC.getCopyOfContextMap();
			return () -> {
				Map<String, String> previous = MDC.getCopyOfContextMap();
				try {
					if (context == null)
						MDC.clear();
					else
						MDC.setContextMap(context);
					task.run();
				} finally {
					if (previous == null)
						MDC.clear();
					else
						MDC.setContextMap(previous);
				}
			};
		});
		return executor;
	}
}
