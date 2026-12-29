class AppConfig {
  static const apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://10.0.2.2:8080/api/v1',
  );

  // 기본 실행은 외부 서버 없이 화면을 확인하는 Mock 모드다.
  static const useMock = bool.fromEnvironment('USE_MOCK', defaultValue: true);

  // 월별 API는 구현되어 있다. 대상 서버 배포를 확인한 빌드에서 명시적으로 켠다.
  static const storiesMonthApi = bool.fromEnvironment(
    'STORIES_MONTH_API',
    defaultValue: useMock,
  );

  // 카카오 개발자 콘솔의 네이티브 앱 키. 저장소에 넣지 않고 빌드할 때 넘긴다.
  // flutter build apk --dart-define=KAKAO_NATIVE_APP_KEY=...
  static const kakaoNativeAppKey = String.fromEnvironment(
    'KAKAO_NATIVE_APP_KEY',
  );

  // 카카오 SDK 대신 가짜 로그인을 쓴다. Mock 모드와, 앱 키 없이 에뮬레이터에서
  // 확인할 때 쓴다. 실제 출시 빌드에서는 켜지 않는다.
  static const kakaoFakeLogin = bool.fromEnvironment(
    'KAKAO_FAKE_LOGIN',
    defaultValue: useMock,
  );

  // 회원 탈퇴 API와 앱 연동은 구현되어 있다. 메뉴 노출은 이 빌드 플래그로 제어한다.
  // 실제 API 모드에서는 기본 false이며, 대상 서버 배포·연동 확인 후 명시적으로 켠다.
  static const accountDeletionApi = bool.fromEnvironment(
    'ACCOUNT_DELETION_API',
    defaultValue: useMock,
  );

  // 푸시 알림(알림 설정 화면과 기기 토큰 등록). 대상 서버의 API와 Firebase 설정이
  // 준비된 빌드에서만 켠다. Firebase 값은 android/app/build.gradle.kts가 읽는다.
  static const pushNotificationApi = bool.fromEnvironment(
    'PUSH_NOTIFICATION_API',
    defaultValue: useMock,
  );

  // 마이페이지에 보여주는 값. 주소·연락처가 정해지면 --dart-define으로 넣는다.
  static const privacyPolicyUrl = String.fromEnvironment('PRIVACY_POLICY_URL');
  static const supportContact = String.fromEnvironment('SUPPORT_CONTACT');

  // pubspec.yaml의 version과 같게 맞춘다.
  static const appVersion = '1.0.0';
}
