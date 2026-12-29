import 'notification_settings.dart';

abstract class NotificationRepository {
  Future<NotificationSettings> fetchSettings();

  /// 저장하고 서버가 돌려준 설정을 받는다.
  Future<NotificationSettings> updateSettings(NotificationSettings settings);

  /// 로그인한 사용자가 이 기기로 알림을 받게 한다.
  Future<void> registerToken(String token);

  /// 이 기기로 더는 알림을 보내지 않게 한다.
  Future<void> removeToken(String token);
}
