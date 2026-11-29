import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/features/onboarding/data/auth_data_source.dart';

void main() {
  /// [respond]로 요청에 답하는 DataSource와, 받은 요청을 돌려준다.
  ({ApiAuthDataSource source, List<RequestOptions> requests}) build(
    void Function(RequestInterceptorHandler handler, RequestOptions options)
    respond,
  ) {
    final requests = <RequestOptions>[];
    final dio = Dio(BaseOptions(baseUrl: 'https://api.test/api/v1'));
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) {
          requests.add(options);
          respond(handler, options);
        },
      ),
    );
    return (source: ApiAuthDataSource(dio), requests: requests);
  }

  for (final confirmed in [true, false]) {
    test(
      'POST /users body에 age14OrOlderConfirmed=$confirmed를 그대로 담는다',
      () async {
        final (:source, :requests) = build(
          (handler, options) => handler.resolve(
            Response(
              requestOptions: options,
              statusCode: 201,
              data: <String, dynamic>{},
            ),
          ),
        );

        await source.signUp(
          name: '김영희',
          role: 'PARENT',
          registrationToken: 'registration-token',
          age14OrOlderConfirmed: confirmed,
        );

        expect(requests.single.uri.path, '/api/v1/users');
        expect(requests.single.data, {
          'name': '김영희',
          'role': 'PARENT',
          'registrationToken': 'registration-token',
          'age14OrOlderConfirmed': confirmed,
        });
      },
    );
  }

  test('연령 확인 거절(400)의 fieldErrors를 ApiException으로 전달한다', () async {
    final (:source, requests: _) = build(
      (handler, options) => handler.reject(
        DioException(
          requestOptions: options,
          type: DioExceptionType.badResponse,
          response: Response(
            requestOptions: options,
            statusCode: 400,
            data: {
              'status': 400,
              'errorCode': 'VALIDATION_ERROR',
              'message': '요청값이 올바르지 않습니다.',
              'traceId': 'trace_1',
              'fieldErrors': [
                {'field': 'age14OrOlderConfirmed', 'reason': 'assert_true'},
              ],
            },
          ),
        ),
      ),
    );

    await expectLater(
      source.signUp(
        name: '김민지',
        role: 'CHILD',
        registrationToken: 'registration-token',
        age14OrOlderConfirmed: false,
      ),
      throwsA(
        isA<ApiException>()
            .having((e) => e.errorCode, 'errorCode', 'VALIDATION_ERROR')
            .having((e) => e.invalidFields, 'fields', [ageConfirmedField]),
      ),
    );
  });
}
