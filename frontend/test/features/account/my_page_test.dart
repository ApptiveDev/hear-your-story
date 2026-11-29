import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/core/storage/token_storage.dart';
import 'package:life_record/features/account/data/account_providers.dart';
import 'package:life_record/features/account/data/account_repository_impl.dart';
import 'package:life_record/features/account/domain/account_repository.dart';
import 'package:life_record/features/account/presentation/account_deleted_page.dart';
import 'package:life_record/features/account/domain/legal_documents.dart';
import 'package:life_record/features/account/presentation/legal_page.dart';
import 'package:life_record/features/account/presentation/my_page.dart';
import 'package:life_record/features/onboarding/data/auth_data_source.dart';
import 'package:life_record/features/onboarding/data/auth_providers.dart';
import 'package:life_record/features/onboarding/domain/auth_repository.dart';

import '../../helpers/phone_size.dart';
import '../onboarding/fake_auth_data_source.dart';

Future<void> _pump(
  WidgetTester tester, {
  ApiException? deleteError,
  Duration deleteDelay = Duration.zero,
  AccountRepository? repository,
  AuthRepository? auth,
  AuthDataSource? dataSource,
  String role = 'PARENT',
}) async {
  usePhoneSize(tester);
  final stored = {
    'id': 'usr_test',
    'name': '김민지',
    'role': role,
    'pairingStatus': 'PAIRED',
  };
  FlutterSecureStorage.setMockInitialValues({
    'access_token': 'token',
    'refresh_token': 'refresh',
    'current_user': jsonEncode(stored),
  });
  // 들어올 때 다시 받는 `GET /users/me`. 정하지 않으면 저장된 사용자를 그대로 준다.
  dataSource ??= FakeAuthDataSource(me: stored);
  final router = GoRouter(
    initialLocation: '/my',
    routes: [
      GoRoute(path: '/my', builder: (_, _) => const MyPage()),
      GoRoute(
        path: '/my/privacy',
        builder: (_, _) => const LegalPage(document: privacyPolicy),
      ),
      GoRoute(
        path: '/my/terms',
        builder: (_, _) => const LegalPage(document: termsOfService),
      ),
      GoRoute(path: '/onboarding', builder: (_, _) => const Text('가입 화면')),
      GoRoute(
        path: '/account-deleted',
        builder: (_, _) => const AccountDeletedPage(),
      ),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        if (auth != null) authRepositoryProvider.overrideWithValue(auth),
        authDataSourceProvider.overrideWithValue(dataSource),
        accountRepositoryProvider.overrideWithValue(
          repository ??
              MockAccountRepository(failWith: deleteError, delay: deleteDelay),
        ),
      ],
      child: MaterialApp.router(routerConfig: router),
    ),
  );
  await tester.pumpAndSettle();
}

/// ApiException이 아닌 예외(저장소 오류 등)를 던지는 저장소
class _BrokenAccountRepository implements AccountRepository {
  @override
  Future<void> deleteAccount() async => throw StateError('예상 밖 오류');
}

/// 로그아웃이 저장소 오류로 실패하는 인증 저장소. 나머지는 쓰지 않는다.
class _BrokenLogoutAuthRepository implements AuthRepository {
  @override
  Future<void> logout() async => throw StateError('저장소 오류');

  @override
  dynamic noSuchMethod(Invocation invocation) => throw UnimplementedError();
}

bool _canPop(WidgetTester tester) => tester
    .widget<PopScope>(
      find.descendant(of: find.byType(MyPage), matching: find.byType(PopScope)),
    )
    .canPop;

Future<String?> _refreshToken() =>
    TokenStorage(const FlutterSecureStorage()).readRefresh();

Future<String?> _token() => TokenStorage(const FlutterSecureStorage()).read();

Future<void> _tapAndConfirm(
  WidgetTester tester, {
  required String item,
  required String action,
}) async {
  await tester.tap(find.text(item));
  await tester.pumpAndSettle();
  await tester.tap(find.text(action));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('이름·역할·앱 버전을 보여준다', (tester) async {
    await _pump(tester);

    expect(find.text('김민지'), findsOneWidget);
    expect(find.text('부모'), findsOneWidget);
    expect(find.text('1.0.0'), findsOneWidget);
    // Flaticon 라이선스상 아이콘 출처를 앱 안에 표기해야 한다
    expect(find.text(uiconsAttribution), findsOneWidget);
  });

  group('연결 상태', () {
    Map<String, dynamic> me({String status = 'PAIRED', String? partner}) => {
      'id': 'usr_test',
      'name': '김민지',
      'role': 'PARENT',
      'pairingStatus': status,
      'partnerName': partner,
    };

    testWidgets('들어오면 서버에서 받은 상대 이름으로 보여준다', (tester) async {
      final source = FakeAuthDataSource(me: me(partner: '이수민'));
      await _pump(tester, dataSource: source);

      expect(source.meCalls, 1);
      expect(find.text('이수민님과 연결되어 있어요'), findsOneWidget);
    });

    testWidgets('상대가 연결을 끊었으면 연결되지 않았다고 보여준다', (tester) async {
      await _pump(
        tester,
        dataSource: FakeAuthDataSource(me: me(status: 'UNPAIRED')),
      );

      expect(find.text('아직 연결되지 않았어요'), findsOneWidget);
    });

    testWidgets('서버에 닿지 않으면 저장된 정보로 역할 문구를 보여준다', (tester) async {
      await _pump(
        tester,
        dataSource: FakeAuthDataSource(meError: ApiException()),
      );

      expect(find.text('자녀와 연결되어 있어요'), findsOneWidget);
    });

    testWidgets('로그인이 만료되면(401) 가입 화면으로 보낸다', (tester) async {
      await _pump(
        tester,
        dataSource: FakeAuthDataSource(
          meError: ApiException(statusCode: 401, errorCode: 'TOKEN_EXPIRED'),
        ),
      );

      expect(find.text('가입 화면'), findsOneWidget);
    });
  });

  testWidgets('자녀는 자녀로 보인다', (tester) async {
    await _pump(tester, role: 'CHILD');

    expect(find.text('자녀'), findsOneWidget);
  });

  testWidgets('개인정보 처리방침과 이용약관을 열어 읽고 이전으로 돌아온다', (tester) async {
    await _pump(tester);

    await tester.tap(find.text('개인정보 처리방침'));
    await tester.pumpAndSettle();
    expect(find.text('1. 수집하는 정보'), findsOneWidget);
    // 긴 본문은 스크롤해야 보인다
    await tester.scrollUntilVisible(find.text('4. 맡겨서 처리하는 곳'), 300);
    await tester.scrollUntilVisible(
      find.textContaining('· R2 이전 국가: 운영 음성 파일은 미국 관할'),
      200,
    );
    expect(find.textContaining('미국 관할로 지정한 R2 버킷'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.textContaining('· OpenAI OpCo, LLC:'),
      200,
    );
    expect(find.textContaining('· OpenAI OpCo, LLC:'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.textContaining('· OpenAI 이전 국가와 지역 설정: Global'),
      200,
    );
    expect(find.textContaining('Global 설정을 사용해 미국을 포함한 해외'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('· 개인정보 문의 이메일: jesuji030502@naver.com'),
      200,
    );
    expect(find.text('· 운영 대표 및 개인정보 보호책임자: 제수지'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('이전'),
      -300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('이전'));
    await tester.pumpAndSettle();
    expect(find.text(MyPage.title), findsOneWidget);

    await tester.tap(find.text('이용약관'));
    await tester.pumpAndSettle();
    expect(find.text('1. 목적'), findsOneWidget);
    expect(find.text('10. 문의와 변경'), findsNothing); // 아래로 스크롤해야 보인다
    await tester.scrollUntilVisible(find.text('10. 문의와 변경'), 300);
    expect(find.text('10. 문의와 변경'), findsOneWidget);
  });

  testWidgets('문의 주소가 정해지기 전에는 준비 중 안내를 보여준다', (tester) async {
    await _pump(tester);

    await tester.tap(find.text('문의하기'));
    await tester.pumpAndSettle();
    expect(find.text('준비 중이에요.'), findsOneWidget);
  });

  group('로그아웃', () {
    testWidgets('확인하면 카카오 안내를 보여주고 로그인 정보를 지운다', (tester) async {
      await _pump(tester);

      await tester.tap(find.text('로그아웃'));
      await tester.pumpAndSettle();
      expect(find.text(kakaoLogoutConfirmMessage), findsOneWidget);
      await tester.tap(find.text('로그아웃').last);
      await tester.pumpAndSettle();

      expect(find.text('가입 화면'), findsOneWidget);
      expect(await _token(), isNull);
      expect(await _refreshToken(), isNull);
      final container = ProviderScope.containerOf(
        tester.element(find.text('가입 화면')),
      );
      expect(await container.read(currentUserProvider.future), isNull);
    });

    testWidgets('정리하지 못하면 안내하고 이 화면에서 다시 시도할 수 있다', (tester) async {
      await _pump(tester, auth: _BrokenLogoutAuthRepository());

      await tester.tap(find.text('로그아웃'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('로그아웃').last);
      await tester.pumpAndSettle();

      expect(find.text('로그아웃하지 못했어요. 다시 시도해 주세요.'), findsOneWidget);
      expect(find.text(MyPage.title), findsOneWidget);
      expect(find.text('가입 화면'), findsNothing);
    });

    testWidgets('취소하면 그대로 둔다', (tester) async {
      await _pump(tester);

      await _tapAndConfirm(tester, item: '로그아웃', action: '취소');

      expect(find.text(MyPage.title), findsOneWidget);
      expect(await _token(), 'token');
    });
  });

  group('탈퇴', () {
    testWidgets('확인하면 로그인 정보를 지우고 완료 화면으로 간다', (tester) async {
      await _pump(tester);

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      expect(find.text(deleteConfirmMessage), findsOneWidget);
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(find.text('탈퇴를 시작했어요'), findsOneWidget);
      expect(await _token(), isNull);
      expect(await _refreshToken(), isNull); // 갱신 토큰도 남기지 않는다
    });

    testWidgets('취소하면 아무것도 지우지 않는다', (tester) async {
      await _pump(tester);

      await _tapAndConfirm(tester, item: '탈퇴하기', action: '취소');

      expect(find.text(MyPage.title), findsOneWidget);
      expect(await _token(), 'token');
    });

    testWidgets('실패하면 안내하고 로그인 정보는 그대로 둔다', (tester) async {
      await _pump(tester, deleteError: ApiException(statusCode: 500));

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(find.text('잠시 후 다시 시도해 주세요.'), findsOneWidget);
      expect(find.text(MyPage.title), findsOneWidget);
      expect(await _token(), 'token');
    });

    testWidgets('이미 탈퇴를 처리하는 중(409)이면 완료로 본다', (tester) async {
      await _pump(
        tester,
        deleteError: ApiException(
          statusCode: 409,
          errorCode: 'ACCOUNT_DELETION_IN_PROGRESS',
        ),
      );

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(find.text('탈퇴를 시작했어요'), findsOneWidget);
      expect(await _token(), isNull);
    });

    testWidgets('로그인이 만료되면(401) 가입 화면으로 보낸다', (tester) async {
      await _pump(tester, deleteError: ApiException(statusCode: 401));

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(find.text('가입 화면'), findsOneWidget);
    });

    testWidgets('완료 화면에서 처음으로 가면 가입 화면이 열린다', (tester) async {
      await _pump(tester);

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('처음으로'));
      await tester.pumpAndSettle();

      expect(find.text('가입 화면'), findsOneWidget);
    });
    testWidgets('요청하는 동안에는 뒤로 가지 못하고, 끝나면 완료 화면으로 간다', (tester) async {
      await _pump(tester, deleteDelay: const Duration(seconds: 1));
      expect(_canPop(tester), isTrue);

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pump(const Duration(milliseconds: 100)); // 요청 중
      expect(_canPop(tester), isFalse);

      await tester.pump(const Duration(seconds: 2));
      await tester.pumpAndSettle();
      expect(find.text('탈퇴를 시작했어요'), findsOneWidget);
      expect(await _token(), isNull);
    });

    testWidgets('실패하면 뒤로 갈 수 있게 풀고 다시 시도할 수 있다', (tester) async {
      await _pump(tester, deleteError: ApiException(statusCode: 500));

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(_canPop(tester), isTrue);
    });

    testWidgets('예상 밖 오류여도 안내하고 화면이 막히지 않는다', (tester) async {
      await _pump(tester, repository: _BrokenAccountRepository());

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pumpAndSettle();

      expect(find.text('문제가 생겼어요. 다시 시도해 주세요.'), findsOneWidget);
      expect(_canPop(tester), isTrue);
      expect(await _token(), 'token');
      // 다른 항목을 다시 누를 수 있다
      await tester.tap(find.text('문의하기'));
      await tester.pumpAndSettle();
      expect(find.text('준비 중이에요.'), findsOneWidget);
    });

    testWidgets('요청 중 화면이 사라져도 로그인 정보를 지운다', (tester) async {
      await _pump(tester, deleteDelay: const Duration(seconds: 1));

      await tester.tap(find.text('탈퇴하기'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('탈퇴하기').last);
      await tester.pump(const Duration(milliseconds: 100));

      // 다른 곳(예: 401 처리)에서 화면을 닫은 상황
      final router = GoRouter.of(tester.element(find.byType(MyPage)));
      router.go('/onboarding');
      await tester.pump(const Duration(seconds: 2));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(await _token(), isNull);
    });
  });
}
