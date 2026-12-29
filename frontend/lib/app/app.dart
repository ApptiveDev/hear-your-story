import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../core/config/app_config.dart';
import '../core/network/session_expired_signal.dart';
import '../core/storage/token_storage.dart';
import '../core/text_scale/text_scale.dart';
import '../core/theme/app_theme.dart';
import '../features/notification/data/notification_providers.dart';
import '../features/onboarding/data/auth_providers.dart';
import '../features/onboarding/domain/app_user.dart';
import '../features/onboarding/presentation/session.dart';
import '../features/today/presentation/today_provider.dart';
import 'router.dart';

class App extends ConsumerStatefulWidget {
  const App({super.key});

  @override
  ConsumerState<App> createState() => _AppState();
}

class _AppState extends ConsumerState<App> {
  final _messengerKey = GlobalKey<ScaffoldMessengerState>();
  final _pushSubscriptions = <StreamSubscription<void>>[];
  AppLifecycleListener? _lifecycle;

  /// 알림을 눌러도 옮기지 않는 화면. 보내지 않은 녹음이나 쓰던 글이 사라지지 않게 한다.
  static const _unsavedWork = {'/recording', '/child-answer'};

  @override
  void initState() {
    super.initState();
    if (!AppConfig.pushNotificationApi) return;
    final messaging = ref.read(pushMessagingProvider);
    _pushSubscriptions.addAll([
      messaging.onOpened.listen((_) => _openToday()),
      messaging.onForegroundMessage.listen(_showPushMessage),
      messaging.onTokenRefresh.listen((_) => _syncPushToken()),
    ]);
    // 휴대폰 설정에서 알림을 켜고 돌아온 경우에도 등록한다
    _lifecycle = AppLifecycleListener(onResume: _syncPushToken);
  }

  @override
  void dispose() {
    for (final subscription in _pushSubscriptions) {
      subscription.cancel();
    }
    _lifecycle?.dispose();
    super.dispose();
  }

  /// 로그인한 사용자로 이 기기를 등록한다. 로그인이 끝났으면 남은 토큰을 지운다.
  void _syncPushToken() {
    final user = ref.read(currentUserProvider);
    if (user case AsyncData<AppUser?>(:final value, isLoading: false)) {
      final registrar = ref.read(pushRegistrarProvider);
      unawaited(value == null ? registrar.forget() : registrar.sync(value.id));
    }
  }

  Future<void> _openToday() async {
    if (await ref.read(tokenStorageProvider).read() == null) return;
    if (!mounted) return;
    final router = ref.read(routerProvider);
    if (_unsavedWork.contains(router.state.matchedLocation)) return;
    ref.invalidate(todayProvider);
    router.go('/today');
  }

  void _showPushMessage(String title) {
    _messengerKey.currentState
      ?..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(title)));
    // 다른 화면에 있으면 홈으로 돌아올 때 다시 불러온다
    if (ref.read(routerProvider).state.matchedLocation == '/today') {
      ref.invalidate(todayProvider);
    }
  }

  /// 어느 화면에서 난 401이든 여기서 로그인 정보를 지우고 가입 화면으로 보낸다.
  Future<void> _onSessionExpired() async {
    // 화면이 같은 401을 먼저 처리할 수 있게 한 박자 늦춘다. (예: 자녀 답변 화면은
    // 쓰던 글을 childAnswerDraftProvider에 맡긴 뒤 이동해야 한다)
    await Future<void>.delayed(Duration.zero);
    if (!mounted) return;
    await ref
        .read(sessionExpiryProvider)
        .expire(
          router: ref.read(routerProvider),
          messenger: _messengerKey.currentState,
        );
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(sessionExpiredSignalProvider, (_, _) => _onSessionExpired());
    if (AppConfig.pushNotificationApi) {
      ref.listen(currentUserProvider, (_, _) => _syncPushToken());
    }
    final textSize = ref.watch(textSizeProvider);
    return MaterialApp.router(
      title: '들려줘요',
      theme: AppTheme.light(),
      scaffoldMessengerKey: _messengerKey,
      routerConfig: ref.watch(routerProvider),
      // 앱에서 고른 글자 크기를 휴대폰 글씨 설정에 곱해 모든 화면에 적용한다
      builder: (context, child) {
        final media = MediaQuery.of(context);
        return MediaQuery(
          data: media.copyWith(
            textScaler: applyTextSize(media.textScaler, textSize),
          ),
          child: child!,
        );
      },
    );
  }
}
