import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// 푸시 알림에 필요한 기기 상태. 로그인 정보와 따로 둔다.
class PushStorage {
  PushStorage(this._storage);
  final FlutterSecureStorage _storage;
  static const _tokenKey = 'push_registered_token';

  /// 서버에 등록해 둔 토큰. 등록하지 않았거나 해제했으면 null.
  Future<String?> readRegistered() => _storage.read(key: _tokenKey);
  Future<void> saveRegistered(String token) =>
      _storage.write(key: _tokenKey, value: token);
  Future<void> clearRegistered() => _storage.delete(key: _tokenKey);
}
