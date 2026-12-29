import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/services.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/storage/token_storage.dart';

abstract class NotificationDataSource {
  Future<Map<String, dynamic>> fetchSettings();
  Future<Map<String, dynamic>> putSettings(Map<String, dynamic> settings);
  Future<void> putToken(String token);
  Future<void> deleteToken(String token);
}

class MockNotificationDataSource implements NotificationDataSource {
  /// 에뮬레이터에서 에러 화면을 볼 때는:
  /// flutter run --dart-define=MOCK_NOTIFICATION_ERROR=NETWORK
  /// 지원 값: NETWORK(조회·저장 실패), SAVE(저장만 실패)
  MockNotificationDataSource({this.delay = const Duration(milliseconds: 300)});

  final Duration delay;
  static const _error = String.fromEnvironment('MOCK_NOTIFICATION_ERROR');

  /// 서버처럼 저장한 값을 앱을 끌 때까지 기억한다.
  Map<String, dynamic>? _saved;

  @override
  Future<Map<String, dynamic>> fetchSettings() async {
    await Future.delayed(delay); // 로딩 확인용
    if (_error == 'NETWORK') throw ApiException();
    return _saved ??= jsonDecode(
      await rootBundle.loadString('assets/mocks/notification_settings.json'),
    ) as Map<String, dynamic>;
  }

  @override
  Future<Map<String, dynamic>> putSettings(
    Map<String, dynamic> settings,
  ) async {
    await Future.delayed(delay);
    if (_error.isNotEmpty) throw ApiException();
    return _saved = settings;
  }

  @override
  Future<void> putToken(String token) async {}

  @override
  Future<void> deleteToken(String token) async {}
}

class ApiNotificationDataSource implements NotificationDataSource {
  ApiNotificationDataSource(this._dio, this._tokenStorage);
  final Dio _dio;
  final TokenStorage _tokenStorage;

  static const _settingsPath = '/users/me/notification-settings';
  static const _tokenPath = '/users/me/push-token';

  @override
  Future<Map<String, dynamic>> fetchSettings() async {
    try {
      final res = await _dio.get<dynamic>(_settingsPath);
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<Map<String, dynamic>> putSettings(
    Map<String, dynamic> settings,
  ) async {
    try {
      final res = await _dio.put<dynamic>(_settingsPath, data: settings);
      return res.data as Map<String, dynamic>;
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  @override
  Future<void> putToken(String token) async {
    try {
      await _dio.put<void>(_tokenPath, data: {'token': token});
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }

  /// 로그아웃·탈퇴 중에만 부른다. 이때의 401을 interceptor가 로그인 만료로 처리하면
  /// 탈퇴 완료 화면 대신 가입 화면으로 가 버리므로, 토큰을 직접 붙이고 처리를 건너뛴다.
  @override
  Future<void> deleteToken(String token) async {
    final accessToken = await _tokenStorage.read();
    if (accessToken == null) return;
    try {
      await _dio.delete<void>(
        _tokenPath,
        data: {'token': token},
        options: Options(
          headers: {'Authorization': 'Bearer $accessToken'},
          extra: {'auth.public': true},
        ),
      );
    } on DioException catch (e) {
      throw ApiException.fromDio(e);
    }
  }
}
