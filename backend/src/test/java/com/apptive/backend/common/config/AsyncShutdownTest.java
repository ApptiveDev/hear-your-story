package com.apptive.backend.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.apptive.backend.infra.storage.RecordingStorage;

class AsyncShutdownTest {

	@Test
	void contextCloseFinishesRunningAndQueuedWorkBeforeClosingDatabaseResources() throws Exception {
		var context = new AnnotationConfigApplicationContext(DatabaseFixture.class, AsyncConfig.class);
		ThreadPoolTaskExecutor executor = context.getBean("recordingTaskExecutor", ThreadPoolTaskExecutor.class);
		DatabaseResource database = context.getBean(DatabaseResource.class);
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		var started = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var closer = Executors.newSingleThreadExecutor();
		try {
			var running = executor.submit(() -> {
				started.countDown();
				assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
				assertThat(database.closed).isFalse();
				assertThat(database.storageClosed).isFalse();
				return "running work saved";
			});
			assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
			var queued = executor.submit(() -> {
				assertThat(database.closed).isFalse();
				assertThat(database.storageClosed).isFalse();
				return "queued work saved";
			});

			var closed = closer.submit(context::close);
			await().atMost(Duration.ofSeconds(5)).until(executor.getThreadPoolExecutor()::isShutdown);
			assertThat(closed.isDone()).isFalse();
			assertThat(database.closed).isFalse();
			assertThat(database.storageClosed).isFalse();
			release.countDown();

			assertThat(running.get(5, TimeUnit.SECONDS)).isEqualTo("running work saved");
			assertThat(queued.get(5, TimeUnit.SECONDS)).isEqualTo("queued work saved");
			closed.get(5, TimeUnit.SECONDS);
			assertThat(database.closed).isTrue();
			assertThat(database.storageClosed).isTrue();
		} finally {
			release.countDown();
			context.close();
			closer.shutdownNow();
		}
	}

	@Test
	void shutdownWaitIsBoundedAndDoesNotInterruptUnfinishedWork() throws Exception {
		var context = new AnnotationConfigApplicationContext(DatabaseFixture.class, AsyncConfig.class);
		ThreadPoolTaskExecutor executor = context.getBean("recordingTaskExecutor", ThreadPoolTaskExecutor.class);
		// 실제 20초 예산을 기다리지 않고 제한 시간 만료 동작을 검증한다.
		executor.setAwaitTerminationMillis(50);
		var started = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var interrupted = new AtomicBoolean();
		var closer = Executors.newSingleThreadExecutor();
		try {
			var running = executor.submit(() -> {
				started.countDown();
				try {
					release.await();
				} catch (InterruptedException exception) {
					interrupted.set(true);
					Thread.currentThread().interrupt();
				}
			});
			assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
			closer.submit(context::close).get(5, TimeUnit.SECONDS);
			assertThat(running.isDone()).isFalse();
			assertThat(interrupted).isFalse();
			release.countDown();
			running.get(5, TimeUnit.SECONDS);
		} finally {
			release.countDown();
			context.close();
			closer.shutdownNow();
		}
	}

	@Configuration(proxyBeanMethods = false)
	static class DatabaseFixture {
		// 실제 JPA 대신 종료 순서를 관찰할 수 있는 자원을 같은 Bean 이름으로 등록한다.
		@Bean(name = "entityManagerFactory")
		DatabaseResource database() {
			return new DatabaseResource();
		}

		@Bean(destroyMethod = "close")
		RecordingStorage recordingStorage(DatabaseResource database) throws Exception {
			RecordingStorage storage = mock(RecordingStorage.class,
			    withSettings().extraInterfaces(AutoCloseable.class));
			doAnswer(invocation -> {
				database.storageClosed.set(true);
				return null;
			}).when((AutoCloseable) storage).close();
			return storage;
		}
	}

	static class DatabaseResource implements DisposableBean {
		private final AtomicBoolean closed = new AtomicBoolean();
		private final AtomicBoolean storageClosed = new AtomicBoolean();

		@Override
		public void destroy() {
			closed.set(true);
		}
	}
}
