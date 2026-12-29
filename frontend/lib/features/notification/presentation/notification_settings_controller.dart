import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/retry_policy.dart';
import '../data/notification_providers.dart';
import '../domain/notification_settings.dart';

class NotificationSettingsController
    extends AsyncNotifier<NotificationSettings> {
  @override
  Future<NotificationSettings> build() =>
      ref.read(notificationRepositoryProvider).fetchSettings();

  /// 화면에 먼저 반영하고 저장한다. 실패하면 원래 값으로 되돌리고 오류를 던진다.
  Future<void> save(NotificationSettings next) async {
    final previous = state.requireValue;
    state = AsyncData(next);
    try {
      final saved = await ref
          .read(notificationRepositoryProvider)
          .updateSettings(next);
      if (ref.mounted) state = AsyncData(saved);
    } on Object {
      if (ref.mounted) state = AsyncData(previous);
      rethrow;
    }
  }
}

final notificationSettingsControllerProvider =
    AsyncNotifierProvider.autoDispose<
      NotificationSettingsController,
      NotificationSettings
    >(NotificationSettingsController.new, retry: retryTransientOnly);
