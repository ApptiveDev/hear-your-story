import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/core/storage/token_storage.dart';
import 'package:life_record/features/notification/data/notification_data_source.dart';

void main() {
  setUp(
    () => FlutterSecureStorage.setMockInitialValues({'access_token': 'access'}),
  );

  ({ApiNotificationDataSource source, List<RequestOptions> requests}) build({
    int status = 200,
    Object? data,
  }) {
    final requests = <RequestOptions>[];
    final dio = Dio(BaseOptions(baseUrl: 'https://api.test/api/v1'));
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) {
          requests.add(options);
          final response = Response<dynamic>(
            requestOptions: options,
            statusCode: status,
            data: data,
          );
          if (status < 400) {
            handler.resolve(response);
          } else {
            handler.reject(
              DioException(requestOptions: options, response: response),
            );
          }
        },
      ),
    );
    final storage = TokenStorage(const FlutterSecureStorage());
    return (
      source: ApiNotificationDataSource(dio, storage),
      requests: requests,
    );
  }

  test('설정을 PUT으로 저장한다', () async {
    final body = {'questionReminderTime': '20:00'};
    final (:source, :requests) = build(data: body);

    expect(await source.putSettings(body), body);
    expect(requests.single.method, 'PUT');
    expect(requests.single.uri.path, '/api/v1/users/me/notification-settings');
    expect(requests.single.data, body);
  });

  test('토큰은 URL이 아니라 본문으로 보낸다', () async {
    final (:source, :requests) = build(status: 204);

    await source.putToken('fcm-1');
    await source.deleteToken('fcm-1');

    expect([for (final r in requests) r.method], ['PUT', 'DELETE']);
    for (final request in requests) {
      expect(request.uri.toString(), endsWith('/users/me/push-token'));
      expect(request.data, {'token': 'fcm-1'});
    }
  });

  test('토큰 해제의 401은 로그인 만료로 처리하지 않게 표시한다', () async {
    final (:source, :requests) = build(status: 401);

    await expectLater(
      source.deleteToken('fcm-1'),
      throwsA(isA<ApiException>()),
    );
    expect(requests.single.extra['auth.public'], isTrue);
    expect(requests.single.headers['Authorization'], 'Bearer access');
  });
}
