import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/services.dart';

import '../../../core/config/app_config.dart';
import '../domain/push_messaging.dart';

/// Firebase를 시작한다. 푸시를 켜지 않은 빌드이거나 설정이 잘못됐으면 null.
///
/// Firebase 값은 `android/app/build.gradle.kts`가 `--dart-define`에서 읽어 넣는다.
Future<PushMessaging?> initFirebasePushMessaging() async {
  if (AppConfig.useMock || !AppConfig.pushNotificationApi) return null;
  try {
    await Firebase.initializeApp();
    return FirebasePushMessaging(FirebaseMessaging.instance);
  } on Object {
    return null; // 알림만 못 받을 뿐 앱은 켜져야 한다
  }
}

// firebase_messaging은 새 등록 방식(FID)을 권하며 토큰 API를 deprecated로 표시했다.
// 서버와 합의한 계약이 토큰 방식이라 그대로 쓴다. FID를 켜면 토큰 API가 실패하므로
// 바꿀 때는 서버와 함께 바꾼다.
class FirebasePushMessaging implements PushMessaging {
  FirebasePushMessaging(this._messaging);
  final FirebaseMessaging _messaging;

  /// `MainActivity.kt`가 받는다.
  static const _platform = MethodChannel('life_record/notifications');

  @override
  Future<PushPermission> permission() async =>
      _toPermission(await _messaging.getNotificationSettings());

  @override
  Future<PushPermission> requestPermission() async =>
      _toPermission(await _messaging.requestPermission());

  PushPermission _toPermission(NotificationSettings settings) =>
      switch (settings.authorizationStatus) {
        AuthorizationStatus.authorized ||
        AuthorizationStatus.provisional => PushPermission.granted,
        AuthorizationStatus.notDetermined => PushPermission.notAsked,
        _ => PushPermission.denied,
      };

  @override
  Future<void> openSystemSettings() =>
      _platform.invokeMethod<void>('openSettings');

  @override
  // ignore: deprecated_member_use
  Future<String?> getToken() => _messaging.getToken();

  @override
  // ignore: deprecated_member_use
  Future<void> deleteToken() => _messaging.deleteToken();

  @override
  // ignore: deprecated_member_use
  Stream<void> get onTokenRefresh => _messaging.onTokenRefresh;

  @override
  Stream<String> get onForegroundMessage => FirebaseMessaging.onMessage
      .map((message) => message.notification?.title ?? '')
      .where((title) => title.isNotEmpty);

  @override
  Stream<void> get onOpened => FirebaseMessaging.onMessageOpenedApp;
}
