package com.apptive.backend.infra.firebase;
import com.apptive.backend.domain.notification.service.PushGateway;
import com.apptive.backend.domain.notification.service.PushKind;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
public class FirebasePushGateway implements PushGateway {
	private final FirebaseApp app;
	private final FirebaseMessaging messaging;
	public FirebasePushGateway(FirebaseApp app) {
		this.app = app;
		this.messaging = FirebaseMessaging.getInstance(app);
	}
	FirebasePushGateway(FirebaseMessaging messaging) {
		this.app = null;
		this.messaging = messaging;
	}
	@Override
	public void close() {
		if (app != null)
			app.delete();
	}
	@Override
	public Result send(String token, PushKind kind, String eventId, long ttlMillis) {
		Message message = Message.builder().setToken(token)
		    .setNotification(Notification.builder().setTitle(kind.title()).setBody(kind.body()).build())
		    .putData("type", kind.name())
		    .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).setTtl(ttlMillis)
		        .setNotification(AndroidNotification.builder().setTag(eventId).build()).build())
		    .build();
		try {
			messaging.send(message);
			return Result.SENT;
		} catch (FirebaseMessagingException exception) {
			if (exception.getMessagingErrorCode() == null)
				return Result.RETRY;
			return switch (exception.getMessagingErrorCode()) {
				case UNREGISTERED -> Result.UNREGISTERED;
				case INTERNAL, UNAVAILABLE, QUOTA_EXCEEDED -> Result.RETRY;
				default -> Result.FAILED;
			};
		}
	}
}
