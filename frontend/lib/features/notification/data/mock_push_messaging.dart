import '../domain/push_messaging.dart';

/// Firebase 없이 화면을 확인할 때 쓴다. 실제 알림은 오지 않는다.
///
/// 다른 상태를 볼 때: flutter run --dart-define=MOCK_PUSH_PERMISSION=DENIED
/// 지원 값: GRANTED(기본), DENIED(알림 설정에 켜기 안내가 뜬다)
class MockPushMessaging implements PushMessaging {
  static const _scenario = String.fromEnvironment(
    'MOCK_PUSH_PERMISSION',
    defaultValue: 'GRANTED',
  );

  @override
  Future<PushPermission> permission() async =>
      _scenario == 'DENIED' ? PushPermission.denied : PushPermission.granted;

  @override
  Future<PushPermission> requestPermission() => permission();

  @override
  Future<void> openSystemSettings() async {}

  @override
  Future<String?> getToken() async => null;

  @override
  Future<void> deleteToken() async {}

  @override
  Stream<void> get onTokenRefresh => const Stream.empty();

  @override
  Stream<String> get onForegroundMessage => const Stream.empty();

  @override
  Stream<void> get onOpened => const Stream.empty();
}

/// 푸시를 켜지 않은 빌드이거나 Firebase를 시작하지 못했을 때 쓴다.
class UnavailablePushMessaging implements PushMessaging {
  const UnavailablePushMessaging();

  @override
  Future<PushPermission> permission() async => PushPermission.unavailable;

  @override
  Future<PushPermission> requestPermission() => permission();

  @override
  Future<void> openSystemSettings() async {}

  @override
  Future<String?> getToken() async => null;

  @override
  Future<void> deleteToken() async {}

  @override
  Stream<void> get onTokenRefresh => const Stream.empty();

  @override
  Stream<String> get onForegroundMessage => const Stream.empty();

  @override
  Stream<void> get onOpened => const Stream.empty();
}
