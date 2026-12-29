import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:life_record/core/network/api_exception.dart';
import 'package:life_record/features/notification/data/push_registrar.dart';
import 'package:life_record/features/notification/data/push_storage.dart';
import 'package:life_record/features/notification/domain/push_messaging.dart';

import 'fakes.dart';

void main() {
  late FakePushMessaging messaging;
  late FakeNotificationRepository repository;
  late PushStorage storage;
  late PushRegistrar registrar;

  setUp(() {
    FlutterSecureStorage.setMockInitialValues({});
    messaging = FakePushMessaging();
    repository = FakeNotificationRepository();
    storage = PushStorage(const FlutterSecureStorage());
    registrar = PushRegistrar(messaging, repository, storage);
  });

  test('알림을 허용했으면 한 번만 등록한다', () async {
    await registrar.sync('usr_1');
    await registrar.sync('usr_1');

    expect(repository.calls, ['register fcm-1']);
    expect(await storage.readRegistered(), 'fcm-1');
  });

  test('토큰이나 사용자가 바뀌면 다시 등록한다', () async {
    await registrar.sync('usr_1');
    messaging.token = 'fcm-2';
    await registrar.sync('usr_1');
    await registrar.sync('usr_2');

    expect(repository.calls, [
      'register fcm-1',
      'register fcm-2',
      'register fcm-2',
    ]);
  });

  test('아직 묻지 않았으면 권한 창을 띄우고, 허용하면 등록한다', () async {
    messaging.current = PushPermission.notAsked;
    // 권한 창이 떠 있는 동안 다시 불려도 한 번만 묻는다
    await Future.wait([registrar.sync('usr_1'), registrar.sync('usr_1')]);

    expect(messaging.requests, 1);
    expect(repository.calls, ['register fcm-1']);
  });

  test('권한 창에서 거절하면 등록하지 않고 다시 묻지 않는다', () async {
    messaging
      ..current = PushPermission.notAsked
      ..afterRequest = PushPermission.denied;
    await registrar.sync('usr_1');
    await registrar.sync('usr_1');

    expect(messaging.requests, 1);
    expect(repository.calls, isEmpty);
  });

  test('등록에 실패해도 예외를 던지지 않고 다음에 다시 시도한다', () async {
    repository.registerError = ApiException();
    await registrar.sync('usr_1');
    expect(await storage.readRegistered(), isNull);

    repository.registerError = null;
    await registrar.sync('usr_1');
    expect(await storage.readRegistered(), 'fcm-1');
  });

  test('로그아웃하면 서버와 기기에서 모두 해제한다', () async {
    await registrar.sync('usr_1');
    await registrar.release();

    expect(repository.calls.last, 'remove fcm-1');
    expect(messaging.deletes, 1);
    expect(await storage.readRegistered(), isNull);
  });

  test('서버에서 해제하지 못해도 기기의 토큰은 지운다', () async {
    await registrar.sync('usr_1');
    repository.removeError = ApiException(statusCode: 401);
    await registrar.release();

    expect(messaging.deletes, 1);
    expect(await storage.readRegistered(), isNull);
  });

  test('오프라인이라 지우지 못한 토큰은 다음에 다시 지운다', () async {
    await registrar.sync('usr_1');
    messaging.deleteError = StateError('오프라인');
    await registrar.release();
    expect(await storage.readRegistered(), 'fcm-1');

    messaging.deleteError = null;
    await registrar.forget();
    expect(messaging.deletes, 1);
    expect(await storage.readRegistered(), isNull);
  });

  test('등록한 적이 없으면 로그아웃할 때 아무것도 하지 않는다', () async {
    await registrar.release();
    await registrar.forget();

    expect(repository.calls, isEmpty);
    expect(messaging.deletes, 0);
  });
}
