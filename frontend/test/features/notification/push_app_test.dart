import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:life_record/app/app.dart';
import 'package:life_record/app/router.dart';
import 'package:life_record/features/notification/data/notification_providers.dart';
import 'package:life_record/features/notification/domain/push_messaging.dart';

import 'fakes.dart';

void main() {
  late FakeNotificationRepository repository;
  late FakePushMessaging messaging;

  setUp(() {
    repository = FakeNotificationRepository();
    messaging = FakePushMessaging();
  });

  /// 실제 화면 대신 글자만 그려서, 앱 최상단이 알림을 처리하는 것만 본다.
  Future<GoRouter> launch(
    WidgetTester tester, {
    String location = '/stories',
    String pairingStatus = 'PAIRED',
    bool signedIn = true,
  }) async {
    FlutterSecureStorage.setMockInitialValues({
      if (signedIn) 'access_token': 'token',
      if (signedIn)
        'current_user': jsonEncode({
          'id': 'usr_1',
          'name': '김민지',
          'role': 'CHILD',
          'pairingStatus': pairingStatus,
        }),
    });
    GoRoute page(String path, String text) => GoRoute(
      path: path,
      builder: (_, _) => Scaffold(body: Text(text)),
    );
    final router = GoRouter(
      initialLocation: location,
      routes: [
        page('/stories', '책장'),
        page('/recording', '녹음 중'),
        page('/child-answer', '답 쓰는 중'),
        page('/today', '홈'),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          routerProvider.overrideWithValue(router),
          notificationRepositoryProvider.overrideWithValue(repository),
          pushMessagingProvider.overrideWithValue(messaging),
        ],
        child: const App(),
      ),
    );
    await tester.pumpAndSettle();
    return router;
  }

  testWidgets('로그인한 사용자로 기기를 등록한다', (tester) async {
    await launch(tester);
    expect(repository.calls, ['register fcm-1']);
  });

  testWidgets('알림을 누르면 홈으로 간다', (tester) async {
    await launch(tester);
    messaging.opened.add(null);
    await tester.pumpAndSettle();
    expect(find.text('홈'), findsOneWidget);
  });

  for (final (location, text) in [
    ('/recording', '녹음 중'),
    ('/child-answer', '답 쓰는 중'),
  ]) {
    testWidgets('$text에는 알림을 눌러도 화면을 옮기지 않는다', (tester) async {
      await launch(tester, location: location);
      messaging.opened.add(null);
      await tester.pumpAndSettle();
      expect(find.text(text), findsOneWidget);
    });
  }

  testWidgets('앱을 보고 있을 때 온 알림은 앱 안에서 보여준다', (tester) async {
    await launch(tester);
    messaging.foreground.add('상대방의 답변이 도착했어요');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.text('상대방의 답변이 도착했어요'), findsOneWidget);
    expect(find.text('책장'), findsOneWidget);
  });

  testWidgets('가입한 사용자가 생기면 안내 창 없이 바로 권한을 묻는다', (tester) async {
    messaging.current = PushPermission.notAsked;
    await launch(tester, pairingStatus: 'UNPAIRED'); // 연결 전이어도 묻는다

    expect(messaging.requests, 1);
    expect(repository.calls, ['register fcm-1']);
  });

  testWidgets('로그인 전에는 권한을 묻지 않는다', (tester) async {
    messaging.current = PushPermission.notAsked;
    await launch(tester, signedIn: false);

    expect(messaging.requests, 0);
  });
}
