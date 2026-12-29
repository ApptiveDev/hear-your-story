import 'dart:async';

import 'package:life_record/features/notification/domain/notification_repository.dart';
import 'package:life_record/features/notification/domain/notification_settings.dart';
import 'package:life_record/features/notification/domain/push_messaging.dart';

const defaultSettings = NotificationSettings(
  questionReminderEnabled: true,
  questionReminderTime: ReminderTime(20, 0),
  partnerAnswerEnabled: true,
);

/// 서버 대신 설정을 기억하고, 받은 요청을 차례대로 기록한다.
class FakeNotificationRepository implements NotificationRepository {
  NotificationSettings settings = defaultSettings;
  Object? fetchError;
  Object? updateError;

  /// 넣어 두면 끝날 때까지 저장이 기다린다
  Completer<void>? updateGate;
  Object? registerError;
  Object? removeError;
  final updates = <NotificationSettings>[];
  final calls = <String>[];

  @override
  Future<NotificationSettings> fetchSettings() async {
    if (fetchError != null) throw fetchError!;
    return settings;
  }

  @override
  Future<NotificationSettings> updateSettings(
    NotificationSettings settings,
  ) async {
    updates.add(settings);
    await updateGate?.future;
    if (updateError != null) throw updateError!;
    return this.settings = settings;
  }

  @override
  Future<void> registerToken(String token) async {
    calls.add('register $token');
    if (registerError != null) throw registerError!;
  }

  @override
  Future<void> removeToken(String token) async {
    calls.add('remove $token');
    if (removeError != null) throw removeError!;
  }
}

/// Firebase 대신 권한·토큰·알림을 마음대로 만든다.
class FakePushMessaging implements PushMessaging {
  FakePushMessaging({
    this.current = PushPermission.granted,
    this.afterRequest = PushPermission.granted,
  });

  PushPermission current;

  /// 권한 창을 띄운 뒤의 상태
  PushPermission afterRequest;
  String? token = 'fcm-1';
  Object? deleteError;
  int requests = 0;
  int deletes = 0;
  int settingsOpened = 0;

  final opened = StreamController<void>.broadcast();
  final foreground = StreamController<String>.broadcast();
  final refreshed = StreamController<void>.broadcast();

  @override
  Future<PushPermission> permission() async => current;

  @override
  Future<PushPermission> requestPermission() async {
    requests++;
    return current = afterRequest;
  }

  @override
  Future<void> openSystemSettings() async {
    settingsOpened++;
  }

  @override
  Future<String?> getToken() async => token;

  @override
  Future<void> deleteToken() async {
    if (deleteError != null) throw deleteError!;
    deletes++;
  }

  @override
  Stream<void> get onTokenRefresh => refreshed.stream;

  @override
  Stream<String> get onForegroundMessage => foreground.stream;

  @override
  Stream<void> get onOpened => opened.stream;
}
