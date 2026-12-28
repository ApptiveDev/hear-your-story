/// 휴대폰의 알림 권한 상태
enum PushPermission {
  granted,

  /// 아직 묻지 않았다
  notAsked,

  denied,

  /// 푸시를 쓸 수 없는 빌드이거나 Firebase를 시작하지 못했다
  unavailable,
}

/// 푸시 알림 SDK와의 경계. 화면과 테스트가 Firebase를 직접 알지 않게 한다.
abstract class PushMessaging {
  Future<PushPermission> permission();

  /// 권한 창을 띄운다. 이미 허용했거나 더 물을 수 없으면 창 없이 상태만 돌려준다.
  Future<PushPermission> requestPermission();

  /// 휴대폰 설정의 이 앱 알림 화면을 연다.
  Future<void> openSystemSettings();

  /// 이 기기로 알림을 보낼 때 쓰는 토큰. 받을 수 없으면 null.
  Future<String?> getToken();

  Future<void> deleteToken();

  /// 토큰이 바뀌었을 때
  Stream<void> get onTokenRefresh;

  /// 앱을 보고 있을 때 온 알림의 제목. 이때는 휴대폰이 알림을 띄우지 않는다.
  Stream<String> get onForegroundMessage;

  /// 뒤에 있던 앱을 알림을 눌러 열었을 때
  Stream<void> get onOpened;
}
