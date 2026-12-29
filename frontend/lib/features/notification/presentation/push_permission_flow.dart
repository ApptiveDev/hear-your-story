import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../onboarding/data/auth_providers.dart';
import '../data/notification_providers.dart';
import '../domain/push_messaging.dart';

/// 알림 권한을 묻고, 허용하면 바로 이 기기를 등록한다.
Future<PushPermission> requestPushPermission(WidgetRef ref) async {
  // 권한 창이 떠 있는 동안 화면이 사라져도 등록을 마치도록 미리 잡아 둔다
  final messaging = ref.read(pushMessagingProvider);
  final registrar = ref.read(pushRegistrarProvider);
  final user = await ref.read(currentUserProvider.future);
  final permission = await messaging.requestPermission();
  if (permission == PushPermission.granted && user != null) {
    await registrar.sync(user.id);
  }
  return permission;
}
