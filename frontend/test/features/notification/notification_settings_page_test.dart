import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/features/notification/data/notification_providers.dart';
import 'package:life_record/features/notification/domain/notification_settings.dart';
import 'package:life_record/features/notification/domain/push_messaging.dart';
import 'package:life_record/features/notification/presentation/notification_settings_page.dart';
import 'package:life_record/features/onboarding/data/auth_providers.dart';
import 'package:life_record/features/onboarding/domain/app_user.dart';

import '../../helpers/phone_size.dart';
import 'fakes.dart';

const _user = AppUser(
  id: 'usr_1',
  name: '김영희',
  role: UserRole.parent,
  pairingStatus: PairingStatus.paired,
);

void main() {
  late FakeNotificationRepository repository;
  late FakePushMessaging messaging;

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({'access_token': 'token'});
    repository = FakeNotificationRepository();
    messaging = FakePushMessaging();
  });

  Future<void> pump(WidgetTester tester) async {
    usePhoneSize(tester);
    final router = GoRouter(
      initialLocation: '/my/notifications',
      routes: [
        GoRoute(
          path: '/my/notifications',
          builder: (_, _) => const NotificationSettingsPage(),
        ),
        GoRoute(path: '/onboarding', builder: (_, _) => const Text('가입 화면')),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          currentUserProvider.overrideWith((ref) async => _user),
          notificationRepositoryProvider.overrideWithValue(repository),
          pushMessagingProvider.overrideWithValue(messaging),
        ],
        child: MaterialApp.router(routerConfig: router),
      ),
    );
    await tester.pumpAndSettle();
  }

  Finder switchOf(String title) => find.widgetWithText(SwitchListTile, title);

  testWidgets('저장된 설정을 보여준다', (tester) async {
    await pump(tester);

    expect(find.text('오후 8시'), findsOneWidget);
    expect(tester.widget<SwitchListTile>(switchOf('오늘의 질문 알림')).value, isTrue);
    expect(find.text('알림 켜기'), findsNothing);
  });

  testWidgets('질문 알림을 끄면 저장하고 시간 항목을 숨긴다', (tester) async {
    await pump(tester);
    await tester.tap(switchOf('오늘의 질문 알림'));
    await tester.pumpAndSettle();

    expect(repository.updates.single.questionReminderEnabled, isFalse);
    expect(repository.updates.single.partnerAnswerEnabled, isTrue);
    expect(find.text('알림 시간'), findsNothing);
    expect(find.text('꺼져 있어요'), findsOneWidget);
  });

  testWidgets('시간을 10분 단위로 골라 저장한다', (tester) async {
    await pump(tester);
    await tester.tap(find.text('알림 시간'));
    await tester.pumpAndSettle();
    // 분 칸을 한 줄(44)보다 조금 더 위로 굴린다
    await tester.drag(
      find.byKey(const ValueKey('reminder-분')),
      const Offset(0, -70),
      warnIfMissed: false,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('저장'));
    await tester.pumpAndSettle();

    final saved = repository.updates.single.questionReminderTime;
    expect(saved.hour, 20);
    expect(saved.minute, greaterThan(0));
    expect(saved.minute % ReminderTime.minuteStep, 0);
    expect(find.text(saved.label), findsOneWidget);
  });

  testWidgets('시간 고르기를 취소하면 저장하지 않는다', (tester) async {
    await pump(tester);
    await tester.tap(find.text('알림 시간'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();

    expect(repository.updates, isEmpty);
  });

  testWidgets('저장에 실패하면 원래 값으로 되돌리고 알린다', (tester) async {
    repository.updateError = ApiException();
    await pump(tester);
    await tester.tap(switchOf('상대방 답변 알림'));
    await tester.pumpAndSettle();

    expect(tester.widget<SwitchListTile>(switchOf('상대방 답변 알림')).value, isTrue);
    expect(find.textContaining('저장하지 못했어요'), findsOneWidget);
  });

  for (final fails in [false, true]) {
    testWidgets('저장하는 동안 다른 설정을 막고 ${fails ? '실패' : '성공'}하면 다시 받는다', (
      tester,
    ) async {
      final gate = repository.updateGate = Completer<void>();
      if (fails) repository.updateError = ApiException();
      await pump(tester);
      await tester.tap(switchOf('상대방 답변 알림'));
      await tester.pump();

      for (final title in ['오늘의 질문 알림', '상대방 답변 알림']) {
        expect(
          tester.widget<SwitchListTile>(switchOf(title)).onChanged,
          isNull,
        );
      }
      await tester.tap(find.text('알림 시간'));
      await tester.pump();
      expect(find.text('취소'), findsNothing);

      gate.complete();
      repository.updateGate = null;
      await tester.pumpAndSettle();
      repository.updateError = null;
      await tester.tap(switchOf('오늘의 질문 알림'));
      await tester.pumpAndSettle();

      expect(repository.updates, hasLength(2));
      expect(repository.settings.questionReminderEnabled, isFalse);
      // 앞선 저장이 성공했으면 그 값이 남고, 실패했으면 원래 값이다
      expect(repository.settings.partnerAnswerEnabled, fails);
    });
  }

  testWidgets('불러오지 못하면 다시 시도할 수 있다', (tester) async {
    repository.fetchError = ApiException(statusCode: 400);
    await pump(tester);
    expect(find.text('알림 설정을 불러오지 못했어요.'), findsOneWidget);

    repository.fetchError = null;
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(find.text('오후 8시'), findsOneWidget);
  });

  testWidgets('로그인이 만료되면 가입 화면으로 간다', (tester) async {
    repository.fetchError = ApiException(statusCode: 401);
    await pump(tester);

    expect(find.text('가입 화면'), findsOneWidget);
  });

  group('휴대폰 알림이 꺼져 있을 때', () {
    testWidgets('허용하면 안내를 지우고 이 기기를 등록한다', (tester) async {
      messaging.current = PushPermission.notAsked;
      await pump(tester);
      await tester.tap(find.text('알림 켜기'));
      await tester.pumpAndSettle();

      expect(find.text('알림 켜기'), findsNothing);
      expect(repository.calls, ['register fcm-1']);
    });

    testWidgets('방금 거절했으면 휴대폰 설정을 열지 않는다', (tester) async {
      messaging
        ..current = PushPermission.notAsked
        ..afterRequest = PushPermission.denied;
      await pump(tester);
      await tester.tap(find.text('알림 켜기'));
      await tester.pumpAndSettle();
      expect(messaging.settingsOpened, 0);

      // 다시 누르면 권한 창이 뜨지 않을 수 있어 설정을 연다
      await tester.tap(find.text('알림 켜기'));
      await tester.pumpAndSettle();
      expect(messaging.settingsOpened, 1);
    });
  });
}
