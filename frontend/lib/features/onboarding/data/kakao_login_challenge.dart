class KakaoLoginChallenge {
  const KakaoLoginChallenge(this.challengeId, this.nonce, this.expiresAt);
  final String challengeId;
  final String nonce;
  final DateTime expiresAt;
  factory KakaoLoginChallenge.fromJson(Map<String, dynamic> json) {
    final id = json['challengeId'] as String;
    final nonce = json['nonce'] as String;
    if (id.isEmpty ||
        id.length > 40 ||
        !RegExp(r'^[A-Za-z0-9_-]{43}$').hasMatch(nonce)) {
      throw const FormatException('로그인 확인값 응답이 올바르지 않습니다.');
    }
    return KakaoLoginChallenge(
      id,
      nonce,
      DateTime.parse(json['expiresAt'] as String),
    );
  }
}
