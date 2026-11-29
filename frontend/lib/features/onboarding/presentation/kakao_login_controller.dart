import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data/auth_providers.dart';
import '../data/kakao_sign_in.dart';
import '../domain/auth_repository.dart';
import '../domain/login_result.dart';

/// 로그인 진행 단계. 계약 5.14의 VERIFYING → RESTORING 흐름.
enum LoginPhase {
  idle,

  /// 카카오에서 본인 확인 중
  verifying,

  /// 서버에서 이전 기록을 찾는 중
  restoring,
}

class KakaoLoginState {
  const KakaoLoginState({
    this.phase = LoginPhase.idle,
    this.result,
    this.error,
    this.ageConfirmed = false,
  });

  final LoginPhase phase;

  /// 서버가 알려준 계정 상태. 로그인 전이거나 창을 닫았으면 null
  final LoginResult? result;
  final Object? error;

  /// 사용자가 직접 체크한 만 14세 이상 확인. 기본 미체크이며 가입 요청에 그대로 보낸다.
  ///
  /// 이 provider와 함께 사라지므로 로그아웃·만료·계정 변경·앱 재시작 뒤에는 다시 받는다.
  final bool ageConfirmed;

  bool get busy => phase != LoginPhase.idle;
}

/// 카카오 로그인 요청 상태.
class KakaoLoginController extends Notifier<KakaoLoginState> {
  @override
  KakaoLoginState build() => const KakaoLoginState();

  void setAgeConfirmed(bool value) {
    if (state.busy || state.result != null) return;
    state = KakaoLoginState(ageConfirmed: value);
  }

  /// 가입이 연령 확인 때문에 거절됐을 때. 체크를 풀고 로그인 화면에서 다시 확인받는다.
  void requireAgeConfirmation() {
    state = const KakaoLoginState(error: AgeConfirmationRequired());
  }

  Future<void> login({bool chooseAccount = false}) async {
    if (state.busy) return; // 연타 방지
    // 체크 전에는 카카오 SDK를 부르지 않는다 (개인정보를 받기 전에 연령을 확인한다)
    if (!state.ageConfirmed) {
      state = const KakaoLoginState(error: AgeConfirmationRequired());
      return;
    }

    state = const KakaoLoginState(
      phase: LoginPhase.verifying,
      ageConfirmed: true,
    );
    try {
      final result = await ref
          .read(authRepositoryProvider)
          .loginWithKakao(
            chooseAccount: chooseAccount,
            onVerified: () {
              if (ref.mounted) {
                state = const KakaoLoginState(
                  phase: LoginPhase.restoring,
                  ageConfirmed: true,
                );
              }
            },
          );
      if (!ref.mounted) return;
      // 기존 계정이면 저장한 사용자로 다시 읽게 한다 (홈·페어링 분기에서 사용)
      if (result.user != null) ref.invalidate(currentUserProvider);
      state = KakaoLoginState(result: result, ageConfirmed: true);
    } on KakaoSignInCancelled {
      // 카카오 창을 닫은 것은 오류가 아니다. 안내 없이 처음 상태로 돌아간다
      if (ref.mounted) state = const KakaoLoginState(ageConfirmed: true);
    } on Object catch (e) {
      if (ref.mounted) state = KakaoLoginState(error: e, ageConfirmed: true);
    }
  }
}

final kakaoLoginControllerProvider =
    NotifierProvider.autoDispose<KakaoLoginController, KakaoLoginState>(
      KakaoLoginController.new,
    );
