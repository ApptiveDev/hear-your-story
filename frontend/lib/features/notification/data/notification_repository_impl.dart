import '../domain/notification_repository.dart';
import '../domain/notification_settings.dart';
import 'notification_data_source.dart';
import 'notification_settings_dto.dart';

class NotificationRepositoryImpl implements NotificationRepository {
  NotificationRepositoryImpl(this._dataSource);
  final NotificationDataSource _dataSource;

  @override
  Future<NotificationSettings> fetchSettings() async =>
      NotificationSettingsDto.fromJson(await _dataSource.fetchSettings());

  @override
  Future<NotificationSettings> updateSettings(
    NotificationSettings settings,
  ) async => NotificationSettingsDto.fromJson(
    await _dataSource.putSettings(NotificationSettingsDto.toJson(settings)),
  );

  @override
  Future<void> registerToken(String token) => _dataSource.putToken(token);

  @override
  Future<void> removeToken(String token) => _dataSource.deleteToken(token);
}
