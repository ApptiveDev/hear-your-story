import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/features/onboarding/data/auth_data_source.dart';
import 'package:life_record/features/onboarding/data/user_storage.dart';
import 'package:life_record/features/onboarding/domain/app_user.dart';

void main() {
  const secure = FlutterSecureStorage();

  setUp(() => FlutterSecureStorage.setMockInitialValues({}));

  test('Mock GET /users/me는 기기에 저장된 사용자를 서버 응답처럼 돌려준다', () async {
    final storage = UserStorage(secure);
    await storage.save(
      const AppUser(
        id: 'usr_test',
        name: '김민지',
        role: UserRole.child,
        pairingStatus: PairingStatus.paired,
      ),
    );

    final json = await MockAuthDataSource(storage).fetchMe();

    expect(AppUser.fromJson(json).toJson(), {
      'id': 'usr_test',
      'name': '김민지',
      'role': 'CHILD',
      'pairingStatus': 'PAIRED',
      'partnerName': '김영희',
    });
  });

  test('partnerName이 없던 이전 저장 정보도 null로 읽는다', () {
    final user = AppUser.fromJson({
      'id': 'usr_test',
      'name': '김민지',
      'role': 'CHILD',
      'pairingStatus': 'PAIRED',
    });

    expect(user.partnerName, isNull);
  });

  test('Mock GET /users/me는 가입 전이면 서버처럼 401을 준다', () async {
    await expectLater(
      MockAuthDataSource(UserStorage(secure)).fetchMe(),
      throwsA(isA<ApiException>().having((e) => e.statusCode, 'status', 401)),
    );
  });

  for (final role in ['PARENT', 'CHILD']) {
    test('Mock POST /users는 $role도 만 14세 이상 확인이 없으면 400으로 거절한다', () async {
      await expectLater(
        MockAuthDataSource(UserStorage(secure)).signUp(
          name: '김민지',
          role: role,
          registrationToken: 'registration-token',
          age14OrOlderConfirmed: false,
        ),
        throwsA(
          isA<ApiException>()
              .having((e) => e.statusCode, 'status', 400)
              .having((e) => e.errorCode, 'errorCode', 'VALIDATION_ERROR')
              .having((e) => e.invalidFields, 'fields', [ageConfirmedField]),
        ),
      );
    });
  }
}
