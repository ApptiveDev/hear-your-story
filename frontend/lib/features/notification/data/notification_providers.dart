import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../../../core/config/app_config.dart';
import '../../../core/network/dio_provider.dart';
import '../../../core/storage/token_storage.dart';
import '../domain/notification_repository.dart';
import '../domain/push_messaging.dart';
import 'mock_push_messaging.dart';
import 'notification_data_source.dart';
import 'notification_repository_impl.dart';
import 'push_registrar.dart';
import 'push_storage.dart';

final notificationDataSourceProvider = Provider<NotificationDataSource>((ref) {
  if (AppConfig.useMock) return MockNotificationDataSource();
  return ApiNotificationDataSource(
    ref.read(dioProvider),
    ref.read(tokenStorageProvider),
  );
});

final notificationRepositoryProvider = Provider<NotificationRepository>(
  (ref) => NotificationRepositoryImpl(ref.read(notificationDataSourceProvider)),
);

/// `main`에서 Firebase를 시작하면 실제 구현으로 바꿔 끼운다.
final pushMessagingProvider = Provider<PushMessaging>(
  (ref) => AppConfig.useMock
      ? MockPushMessaging()
      : const UnavailablePushMessaging(),
);

final pushStorageProvider = Provider<PushStorage>(
  (ref) => PushStorage(const FlutterSecureStorage()),
);

final pushRegistrarProvider = Provider<PushRegistrar>(
  (ref) => PushRegistrar(
    ref.read(pushMessagingProvider),
    ref.read(notificationRepositoryProvider),
    ref.read(pushStorageProvider),
  ),
);
