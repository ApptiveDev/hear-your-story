import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../helpers/no_month_records.dart';

import 'package:life_record/app/app.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/core/network/session_expired_signal.dart';
import 'package:life_record/features/onboarding/data/auth_providers.dart';
import 'package:life_record/features/onboarding/data/kakao_sign_in.dart';
import 'package:life_record/features/onboarding/presentation/onboarding_page.dart';
import 'package:life_record/features/pairing/data/pairing_providers.dart';
import 'package:life_record/features/today/data/today_providers.dart';

import '../../helpers/login_checks.dart';
import '../../helpers/phone_size.dart';
import '../pairing/fake_pairing_data_source.dart';
import '../today/today_fixtures.dart';
import 'fake_auth_data_source.dart';

const _storage = FlutterSecureStorage();
const _question = '어릴 때 가장 좋아했던 놀이는 무엇이었나요?';

Future<void> _pumpApp(
  WidgetTester tester, {
  required FakeAuthDataSource auth,
  FakeKakao? kakao,
  Map<String, String> stored = const {},
  FakeTodayDataSource? today,
}) async {
  usePhoneSize(tester);
  FlutterSecureStorage.setMockInitialValues(Map.of(stored));
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        noMonthRecords,
        authDataSourceProvider.overrideWithValue(auth),
        kakaoSignInProvider.overrideWithValue(kakao ?? FakeKakao()),
        pairingDataSourceProvider.overrideWithValue(
          FakePairingDataSource(pairedAfterChecks: 99),
        ),
        todayDataSourceProvider.overrideWithValue(
          today ?? FakeTodayDataSource(json: todayFixture('waiting_for_both')),
        ),
      ],
      child: const App(),
    ),
  );
  await _settle(tester);
}

/// 페어링 화면은 대기 표시가 계속 돌아서 pumpAndSettle 대신 시간을 넘긴다
Future<void> _settle(WidgetTester tester) async {
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 300));
  }
}

Future<void> _tapLogin(WidgetTester tester) async {
  await checkLoginRequirements(tester);
  await tester.tap(find.text('카카오 로그인'));
  await _settle(tester);
}

Map<String, String> _signedIn({String role = 'CHILD'}) => {
  'access_token': 'kakao-access',
  'refresh_token': 'kakao-refresh',
  'device_id': 'device-1',
  'current_user': jsonEncode({
    'id': 'usr_kakao',
    'name': '김민지',
    'role': role,
    'pairingStatus': 'PAIRED',
  }),
};

void main() {
  testWidgets('로그인 전이면 카카오 로그인부터 보여준다', (tester) async {
    await _pumpApp(tester, auth: FakeAuthDataSource());

    expect(find.text('카카오 로그인'), findsOneWidget);
    expect(find.text('누구로 시작할까요?'), findsNothing);
  });

  testWidgets('만 14세 이상을 체크하기 전에는 카카오 로그인을 시작하지 않는다', (tester) async {
    final auth = FakeAuthDataSource()..kakao = kakaoLoginJson(role: 'CHILD');
    final kakao = FakeKakao();
    await _pumpApp(tester, auth: auth, kakao: kakao);

    expect(loginChecks(tester), [false, false, false]); // 기본 미체크
    await tester.tap(find.text('카카오 로그인'));
    await _settle(tester);

    expect(auth.challengeCalls, 0);
    expect(kakao.signInCalls, 0);
    expect(find.text('만 14세 이상인지 확인해 주세요.'), findsOneWidget);
    expect(find.text(keepWords('만 14세 미만은 가입할 수 없어요.')), findsOneWidget);

    // 체크를 풀면 다시 막는다
    await tester.tap(find.text('만 14세 이상입니다'));
    await tester.pump();
    await tester.tap(find.text('만 14세 이상입니다'));
    await tester.pump();
    expect(loginChecks(tester).first, isFalse);
    await tester.tap(find.text('카카오 로그인'));
    await _settle(tester);
    expect(kakao.signInCalls, 0);

    await _tapLogin(tester);
    expect(kakao.signInCalls, 1);
    expect(find.text(_question), findsOneWidget);
  });

  for (final skipped in loginCheckLabels.skip(1)) {
    testWidgets('$skipped 체크 전에는 카카오 로그인을 시작하지 않는다', (tester) async {
      final auth = FakeAuthDataSource()..kakao = kakaoLoginJson(role: 'CHILD');
      final kakao = FakeKakao();
      await _pumpApp(tester, auth: auth, kakao: kakao);

      for (final label in loginCheckLabels.where((l) => l != skipped)) {
        await tester.tap(find.text(label));
        await tester.pump();
      }
      await tester.tap(find.text('카카오 로그인'));
      await _settle(tester);

      expect(auth.challengeCalls, 0);
      expect(kakao.signInCalls, 0);
      expect(find.text('필수 항목에 모두 동의해 주세요.'), findsOneWidget);
      // 연령 확인과 동의는 따로 받는다
      expect(find.text('만 14세 이상인지 확인해 주세요.'), findsNothing);
    });
  }

  testWidgets('로그인 화면에서 약관 보기를 누르면 전문을 열고 돌아올 수 있다', (tester) async {
    await _pumpApp(tester, auth: FakeAuthDataSource());
    expect(find.text('들려줘요'), findsOneWidget);
    expect(find.text(keepWords('하루 한 질문으로 이어지는\n우리 가족 이야기')), findsOneWidget);

    for (final (link, title) in [
      ('이용약관 보기', '이용약관'),
      ('개인정보 처리방침 보기', '개인정보 처리방침'),
    ]) {
      await tester.tap(find.bySemanticsLabel(link));
      await tester.pumpAndSettle();
      expect(find.text(title), findsOneWidget);
      expect(find.text('카카오 로그인'), findsNothing);

      await tester.tap(find.text('이전'));
      await tester.pumpAndSettle();
      expect(find.text('카카오 로그인'), findsOneWidget);
    }
  });

  testWidgets('기존 계정이면 로그인하자마자 오늘 질문으로 간다', (tester) async {
    final auth = FakeAuthDataSource()..kakao = kakaoLoginJson(role: 'CHILD');

    await _pumpApp(tester, auth: auth);
    await _tapLogin(tester);

    expect(find.text(_question), findsOneWidget);
    expect(await _storage.read(key: 'refresh_token'), 'kakao-refresh');
  });

  testWidgets('기존 계정이 연결 전이면 페어링으로 간다', (tester) async {
    final auth = FakeAuthDataSource()
      ..kakao = kakaoLoginJson(role: 'CHILD', pairingStatus: 'UNPAIRED');

    await _pumpApp(tester, auth: auth);
    await _tapLogin(tester);

    expect(find.text('초대 코드가 만들어졌어요'), findsOneWidget);
  });

  for (final (label, role, name) in [
    ('자녀', 'CHILD', '김민지'),
    ('부모', 'PARENT', '김영희'),
  ]) {
    testWidgets('처음이면 $label도 연령 확인 후 역할·이름을 받아 가입을 마친다', (tester) async {
      final auth = FakeAuthDataSource()
        ..kakao = kakaoLoginJson(status: 'REGISTRATION_REQUIRED');

      await _pumpApp(tester, auth: auth);
      await _tapLogin(tester);
      expect(find.text('누구로 시작할까요?'), findsOneWidget);

      await tester.tap(find.text(label));
      await tester.pump();
      await tester.tap(find.text('다음'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), name);
      await tester.pump(); // 이름이 들어가야 시작하기가 켜진다
      await tester.tap(find.text('시작하기'));
      await _settle(tester);

      expect(auth.requests.single['role'], role);
      expect(auth.requests.single['registrationToken'], 'registration-token');
      // 화면에서 체크한 값이 가입 요청에 실린다
      expect(auth.requests.single['age14OrOlderConfirmed'], isTrue);
      expect(await _storage.read(key: 'refresh_token'), 'refresh_for_$name');
    });
  }

  testWidgets('로그인만 하고 가입을 마치지 않은 채 다시 켜면 카카오 로그인부터 한다', (tester) async {
    await _pumpApp(tester, auth: FakeAuthDataSource());

    expect(find.text('카카오 로그인'), findsOneWidget);
  });

  testWidgets('카카오 창을 닫으면 안내 없이 로그인 화면에 머문다', (tester) async {
    final kakao = FakeKakao(error: const KakaoSignInCancelled());

    await _pumpApp(tester, auth: FakeAuthDataSource(), kakao: kakao);
    await _tapLogin(tester);

    expect(kakao.signInCalls, 1);
    expect(find.text('카카오 로그인'), findsOneWidget);
    expect(find.byIcon(Icons.error_outline), findsNothing);
  });

  for (final (label, kakaoError, serverError, message) in [
    (
      '카카오 로그인이 실패하면',
      const KakaoSignInFailed('test') as Object?,
      null as Object?,
      '카카오 로그인에 실패했어요. 다시 시도해 주세요.',
    ),
    (
      '서버가 본인 확인을 거절하면',
      null,
      ApiException(statusCode: 400, errorCode: 'INVALID_ID_TOKEN'),
      '카카오 로그인에 실패했어요. 다시 시도해 주세요.',
    ),
    ('인터넷이 끊기면', null, ApiException(), '인터넷 연결을 확인해 주세요.'),
  ]) {
    testWidgets('$label 안내하고 다시 누를 수 있다', (tester) async {
      final auth = FakeAuthDataSource()..kakaoError = serverError;
      final kakao = FakeKakao(error: kakaoError);

      await _pumpApp(tester, auth: auth, kakao: kakao);
      await _tapLogin(tester);

      expect(find.text(message), findsOneWidget);
      // 고쳐지면 다시 눌러서 들어갈 수 있다
      kakao.error = null;
      auth
        ..kakaoError = null
        ..kakao = kakaoLoginJson(role: 'CHILD');
      // 같은 사람이 다시 시도하므로 체크는 유지된다
      expect(loginChecks(tester), [true, true, true]);
      await tester.tap(find.text('카카오 로그인'));
      await _settle(tester);
      expect(find.text(_question), findsOneWidget);
    });
  }

  testWidgets('로그아웃하면 확인을 받고 로그인 정보를 지운 뒤 로그인 화면으로 간다', (tester) async {
    final kakao = FakeKakao();
    await _pumpApp(
      tester,
      auth: FakeAuthDataSource(),
      kakao: kakao,
      stored: _signedIn(),
    );
    expect(find.text(_question), findsOneWidget);

    // 로그아웃은 마이 탭에 있다
    await tester.tap(find.text('마이'));
    await tester.pumpAndSettle();
    // 메뉴가 길면 탭 막대에 가려지므로 스크롤해서 누른다
    await tester.ensureVisible(find.text('로그아웃'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('로그아웃'));
    await tester.pumpAndSettle();
    expect(find.text('로그아웃할까요?'), findsOneWidget);
    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();
    expect(await _storage.read(key: 'access_token'), 'kakao-access');

    await tester.tap(find.text('로그아웃'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, '로그아웃'));
    await _settle(tester);

    expect(find.text('카카오 로그인'), findsOneWidget);
    expect(await _storage.read(key: 'access_token'), isNull);
    expect(await _storage.read(key: 'refresh_token'), isNull);
    expect(await _storage.read(key: 'current_user'), isNull);
    expect(kakao.signOutCalls, 1);
  });

  testWidgets('페어링 화면에서도 로그아웃할 수 있다', (tester) async {
    final auth = FakeAuthDataSource()
      ..kakao = kakaoLoginJson(role: 'CHILD', pairingStatus: 'UNPAIRED');
    await _pumpApp(tester, auth: auth);
    await _tapLogin(tester);

    await tester.tap(find.text('로그아웃'));
    await _settle(tester);
    await tester.tap(find.widgetWithText(TextButton, '로그아웃').last);
    await _settle(tester);

    expect(find.text('카카오 로그인'), findsOneWidget);
    // 다음 사람이 쓸 수 있으므로 연령 확인을 다시 받는다
    expect(loginChecks(tester), [false, false, false]);
  });

  testWidgets('로그인이 만료되면 다시 로그인하라고 안내한다', (tester) async {
    await _pumpApp(
      tester,
      auth: FakeAuthDataSource(),
      stored: _signedIn(),
      today: FakeTodayDataSource(
        error: ApiException(statusCode: 401, errorCode: 'TOKEN_EXPIRED'),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('카카오 로그인'), findsOneWidget);
    expect(find.textContaining('다시 로그인해 주세요.'), findsOneWidget);
    expect(await _storage.read(key: 'refresh_token'), isNull);
  });

  testWidgets('가입을 마치기 전에 로그인이 만료되면 카카오 로그인으로 돌아간다', (tester) async {
    final auth = FakeAuthDataSource()
      ..kakao = kakaoLoginJson(status: 'REGISTRATION_REQUIRED');
    await _pumpApp(tester, auth: auth);
    await _tapLogin(tester);
    expect(find.text('누구로 시작할까요?'), findsOneWidget);

    // 가입 요청이 401을 받고 refresh도 실패한 상황 (interceptor가 보내는 신호)
    ProviderScope.containerOf(tester.element(find.byType(App)))
        .read(sessionExpiredSignalProvider.notifier)
        .emit();
    await tester.pumpAndSettle();

    expect(find.text('카카오 로그인'), findsOneWidget);
    expect(loginChecks(tester), [false, false, false]);
    expect(await _storage.read(key: 'refresh_token'), isNull);
  });

  testWidgets('로그인하는 동안 카카오 확인 → 기록 찾기 단계를 알려준다', (tester) async {
    final kakaoGate = Completer<void>();
    final serverGate = Completer<void>();
    final kakao = FakeKakao()..gate = kakaoGate.future;
    final auth = FakeAuthDataSource()
      ..kakao = kakaoLoginJson(role: 'CHILD')
      ..kakaoGate = serverGate.future;

    await _pumpApp(tester, auth: auth, kakao: kakao);
    await checkLoginRequirements(tester);
    await tester.tap(find.text('카카오 로그인'));
    await tester.pump();
    expect(find.text('카카오에서 확인하고 있어요'), findsOneWidget);
    // 로그인하는 동안에는 버튼을 다시 누를 수 없다
    expect(
      tester.widget<ElevatedButton>(find.byType(ElevatedButton)).onPressed,
      isNull,
    );

    kakaoGate.complete();
    await tester.pump();
    expect(find.text('이전 기록을 찾고 있어요'), findsOneWidget);

    serverGate.complete();
    await _settle(tester);
    expect(find.text(_question), findsOneWidget);
  });

  test('keepWords는 띄어쓰기와 줄바꿈만 남기고 낱말 안 글자를 잇는다', () {
    const text = '이어지는 우리\n가족';
    final kept = keepWords(text);
    expect(kept.replaceAll('\u2060', ''), text);
    expect(kept, '이\u2060어\u2060지\u2060는 우\u2060리\u2060\n\u2060가\u2060족');
  });
}
