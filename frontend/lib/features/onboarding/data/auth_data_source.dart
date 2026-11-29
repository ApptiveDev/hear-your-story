import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/services.dart';

import '../../../core/network/api_exception.dart';
import '../domain/app_user.dart';
import 'kakao_login_response.dart';
import 'user_storage.dart';

abstract class AuthDataSource {
  Future<Map<String, dynamic>> signUp({
    required String name,
    required String role,
    required String registrationToken,
    required bool age14OrOlderConfirmed,
  });

  /// 로그인한 사용자를 서버에서 다시 받는다.
  Future<Map<String, dynamic>> fetchMe();

  Future<Map<String, dynamic>> issueKakaoChallenge();

  /// 카카오 id token으로 로그인한다. 응답은 [KakaoLoginResponse] 참고.
  Future<Map<String, dynamic>> loginWithKakao({
    required String idToken,
    required String challengeId,
  });

  Future<void> logout({required String refreshToken});
}

/// 만 14세 이상 확인 없이 가입하면 서버가 주는 오류 (계약 5.1).
ApiException ageNotConfirmedError() => ApiException(
  statusCode: 400,
  errorCode: 'VALIDATION_ERROR',
  invalidFields: const [ageConfirmedField],
);

const ageConfirmedField = 'age14OrOlderConfirmed';

class MockAuthDataSource implements AuthDataSource {
  /// 카카오 로그인 결과를 바꿀 때: --dart-define=MOCK_KAKAO=RESTORED
  /// 지원 값: NEW(기본, 처음 로그인), RESTORED(기존 계정)
  static const _kakaoScenario = String.fromEnvironment(
    'MOCK_KAKAO',
    defaultValue: 'NEW',
  );

  /// 다른 상태를 볼 때: flutter run --dart-define=MOCK_ME=UNPAIRED
  /// 지원 값: SAME(기본, 저장된 사용자 그대로), UNPAIRED(상대가 연결을 끊음),
  /// TOKEN_EXPIRED(401), NETWORK
  MockAuthDataSource(this._userStorage);

  final UserStorage _userStorage;

  static const _meScenario = String.fromEnvironment(
    'MOCK_ME',
    defaultValue: 'SAME',
  );

  @override
  Future<Map<String, dynamic>> signUp({
    required String name,
    required String role,
    required String registrationToken,
    required bool age14OrOlderConfirmed,
  }) async {
    await Future.delayed(const Duration(milliseconds: 500)); // 로딩 확인용
    // 서버처럼 만 14세 이상 확인이 없으면 가입을 거절한다 (계약 5.1)
    if (!age14OrOlderConfirmed) throw ageNotConfirmedError();
    final file = role == 'PARENT' ? 'user_parent' : 'user_child';
    final raw = await rootBundle.loadString('assets/mocks/$file.json');
    final json = jsonDecode(raw) as Map<String, dynamic>;
    // 서버처럼 입력한 이름을 돌려준다
    (json['user'] as Map<String, dynamic>)['name'] = name;
    json['authStatus'] = 'AUTHENTICATED';
    json['refreshToken'] = 'mock-refresh-token';
    return json;
  }

  @override
  Future<Map<String, dynamic>> fetchMe() async {
    await Future.delayed(const Duration(milliseconds: 300));
    switch (_meScenario) {
      case 'TOKEN_EXPIRED':
        throw ApiException(statusCode: 401, errorCode: _meScenario);
      case 'NETWORK':
        throw ApiException();
    }
    // 서버 대신 기기에 저장된 사용자를 돌려준다. 가입 전이면 서버도 401을 준다.
    final user = await _userStorage.read();
    if (user == null) {
      throw ApiException(statusCode: 401, errorCode: 'TOKEN_EXPIRED');
    }
    final json = user.toJson();
    if (_meScenario == 'UNPAIRED') json['pairingStatus'] = 'UNPAIRED';
    // 서버처럼 연결된 상대의 이름은 연결됐을 때만 준다
    json['partnerName'] = json['pairingStatus'] == 'PAIRED'
        ? (user.role == UserRole.parent ? '김민지' : '김영희')
        : null;
    return json;
  }

  var _challengeCount = 0;
  @override
  Future<Map<String, dynamic>> issueKakaoChallenge() async {
    final raw = await rootBundle.loadString(
      'assets/mocks/auth_kakao_challenge.json',
    );
    final json = jsonDecode(raw) as Map<String, dynamic>;
    json['challengeId'] = 'lch_mock_${++_challengeCount}';
    json['expiresAt'] = DateTime.now()
        .toUtc()
        .add(const Duration(minutes: 5))
        .toIso8601String();
    return json;
  }

  @override
  Future<Map<String, dynamic>> loginWithKakao({
    required String idToken,
    required String challengeId,
  }) async {
    await Future.delayed(const Duration(milliseconds: 500));
    final file = switch (_kakaoScenario) {
      'RESTORED' => 'auth_recovery_draft',
      _ => 'auth_kakao_new',
    };
    final raw = await rootBundle.loadString('assets/mocks/$file.json');
    return jsonDecode(raw) as Map<String, dynamic>;
  }

  @override
  Future<void> logout({required String refreshToken}) async {}
}

class ApiAuthDataSource implements AuthDataSource {
  ApiAuthDataSource(this._dio);
  final Dio _dio;

  @override
  Future<Map<String, dynamic>> signUp({
    required String name,
    required String role,
    required String registrationToken,
    required bool age14OrOlderConfirmed,
  }) async {
    try {
      final res = await _dio.post(
        '/users',
        data: {
          'name': name,
          'role': role,
          'registrationToken': registrationToken,
          'age14OrOlderConfirmed': age14OrOlderConfirmed,
        },
      );
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<Map<String, dynamic>> fetchMe() async {
    try {
      final res = await _dio.get<dynamic>('/users/me');
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<Map<String, dynamic>> issueKakaoChallenge() async {
    try {
      final res = await _dio.post<dynamic>(
        '/auth/kakao/challenges',
        options: Options(extra: {'auth.public': true}),
      );
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<Map<String, dynamic>> loginWithKakao({
    required String idToken,
    required String challengeId,
  }) async {
    try {
      final res = await _dio.post<dynamic>(
        '/auth/kakao',
        data: {'idToken': idToken, 'challengeId': challengeId},
        options: Options(extra: {'auth.public': true}),
      );
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<void> logout({required String refreshToken}) async {
    try {
      await _dio.post<void>(
        '/auth/logout',
        data: {'refreshToken': refreshToken},
      );
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }
}
