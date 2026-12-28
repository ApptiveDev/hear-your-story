import '../domain/notification_repository.dart';
import '../domain/push_messaging.dart';
import 'push_storage.dart';

/// 이 기기의 푸시 토큰을 로그인한 사용자에게 등록하고, 로그아웃하면 해제한다.
///
/// 알림 등록에 실패해도 앱은 그대로 쓸 수 있어야 하므로 예외를 밖으로 던지지 않는다.
/// 등록에 실패하면 앱을 다시 켜거나 돌아왔을 때 다시 시도한다.
class PushRegistrar {
  PushRegistrar(this._messaging, this._repository, this._storage);

  final PushMessaging _messaging;
  final NotificationRepository _repository;
  final PushStorage _storage;

  /// 로그아웃이 토큰 해제를 기다리는 최대 시간
  static const releaseTimeout = Duration(seconds: 3);

  /// 이번 실행에서 등록을 마친 사용자와 토큰. 같은 요청을 반복하지 않게 한다.
  (String, String)? _synced;

  /// 등록과 해제가 겹치지 않게 차례로 실행한다.
  Future<void> _last = Future.value();

  Future<void> _enqueue(Future<void> Function() job) =>
      _last = _last.then((_) async {
        try {
          await job();
        } on Object {
          // 위 클래스 설명대로 다음 기회에 다시 시도한다
        }
      });

  /// 알림을 허용했으면 이 기기를 [userId]에게 등록한다.
  ///
  /// 아직 묻지 않았으면 휴대폰의 권한 창부터 띄운다. 가입을 마치면 바로 불리므로
  /// 그때 한 번 뜨고, 거절한 분께는 다시 묻지 않는다(마이 > 알림 설정에서 켤 수 있다).
  Future<void> sync(String userId) => _enqueue(() async {
    var permission = await _messaging.permission();
    if (permission == PushPermission.notAsked) {
      permission = await _messaging.requestPermission();
    }
    if (permission != PushPermission.granted) return;
    final token = await _messaging.getToken();
    if (token == null || _synced == (userId, token)) return;
    await _repository.registerToken(token);
    await _storage.saveRegistered(token);
    _synced = (userId, token);
  });

  /// 로그아웃하기 직전, 아직 로그인 토큰이 있을 때 부른다.
  Future<void> release() => _enqueue(() async {
    final token = await _storage.readRegistered();
    if (token == null) return;
    try {
      await _repository.removeToken(token);
    } on Object {
      // 서버에서 해제하지 못해도 아래에서 기기의 토큰을 없애면 알림이 오지 않는다
    }
    await _forget();
  }).timeout(releaseTimeout, onTimeout: () {});

  /// 로그인이 끝난 상태에서 남은 토큰을 지운다. (로그인 만료, 오프라인 로그아웃)
  Future<void> forget() => _enqueue(() async {
    if (await _storage.readRegistered() != null) await _forget();
  });

  Future<void> _forget() async {
    _synced = null;
    await _messaging.deleteToken();
    await _storage.clearRegistered();
  }
}
