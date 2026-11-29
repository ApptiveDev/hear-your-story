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
    this.termsAgreed = false,
    this.privacyAgreed = false,
  });

  /// 필수 확인을 모두 마친 뒤의 상태 (로그인 중·로그인 뒤)
  const KakaoLoginState.agreed({
    this.phase = LoginPhase.idle,
    this.result,
    this.error,
  }) : ageConfirmed = true,
       termsAgreed = true,
       privacyAgreed = true;

  final LoginPhase phase;

  /// 서버가 알려준 계정 상태. 로그인 전이거나 창을 닫았으면 null
  final LoginResult? result;
  final Object? error;

  /// 사용자가 직접 체크한 만 14세 이상 확인. 기본 미체크이며 가입 요청에 그대로 보낸다.
  ///
  /// 체크 상태는 모두 이 provider와 함께 사라지므로 로그아웃·만료·계정 변경·앱 재시작
  /// 뒤에는 다시 받는다.
  final bool ageConfirmed;

  /// [필수] 이용약관 동의. 연령 확인과 별개이며 서버로 보내지 않는다.
  final bool termsAgreed;

  /// [필수] 개인정보 수집·이용 동의. 연령 확인과 별개이며 서버로 보내지 않는다.
  final bool privacyAgreed;

  bool get busy => phase != LoginPhase.idle;
}

/// 필수 동의(이용약관, 개인정보 수집·이용)를 받지 못해 로그인을 시작할 수 없다.
class ConsentRequired implements Exception {
  const ConsentRequired();
}

/// 카카오 로그인 요청 상태.
class KakaoLoginController extends Notifier<KakaoLoginState> {
  @override
  KakaoLoginState build() => const KakaoLoginState();

  /// 로그인 화면의 필수 체크를 바꾼다. 넘기지 않은 항목은 그대로 둔다.
  void setChecks({bool? age, bool? terms, bool? privacy}) {
    if (state.busy || state.result != null) return;
    state = KakaoLoginState(
      ageConfirmed: age ?? state.ageConfirmed,
      termsAgreed: terms ?? state.termsAgreed,
      privacyAgreed: privacy ?? state.privacyAgreed,
    );
  }

  /// 가입이 연령 확인 때문에 거절됐을 때. 연령 체크를 풀고 로그인 화면에서 다시 확인받는다.
  void requireAgeConfirmation() {
    state = KakaoLoginState(
      error: const AgeConfirmationRequired(),
      termsAgreed: state.termsAgreed,
      privacyAgreed: state.privacyAgreed,
    );
  }

  Future<void> login({bool chooseAccount = false}) async {
    if (state.busy) return; // 연타 방지
    // 체크 전에는 카카오 SDK를 부르지 않는다 (개인정보를 받기 전에 연령·동의를 확인한다)
    final Object? missing = !state.ageConfirmed
        ? const AgeConfirmationRequired()
        : !state.termsAgreed || !state.privacyAgreed
        ? const ConsentRequired()
        : null;
    if (missing != null) {
      state = KakaoLoginState(
        error: missing,
        ageConfirmed: state.ageConfirmed,
        termsAgreed: state.termsAgreed,
        privacyAgreed: state.privacyAgreed,
      );
      return;
    }

    state = const KakaoLoginState.agreed(phase: LoginPhase.verifying);
    try {
      final result = await ref
          .read(authRepositoryProvider)
          .loginWithKakao(
            chooseAccount: chooseAccount,
            onVerified: () {
              if (ref.mounted) {
                state = const KakaoLoginState.agreed(
                  phase: LoginPhase.restoring,
                );
              }
            },
          );
      if (!ref.mounted) return;
      // 기존 계정이면 저장한 사용자로 다시 읽게 한다 (홈·페어링 분기에서 사용)
      if (result.user != null) ref.invalidate(currentUserProvider);
      state = KakaoLoginState.agreed(result: result);
    } on KakaoSignInCancelled {
      // 카카오 창을 닫은 것은 오류가 아니다. 안내 없이 처음 상태로 돌아간다
      if (ref.mounted) state = const KakaoLoginState.agreed();
    } on Object catch (e) {
      if (ref.mounted) state = KakaoLoginState.agreed(error: e);
    }
  }
}

final kakaoLoginControllerProvider =
    NotifierProvider.autoDispose<KakaoLoginController, KakaoLoginState>(
      KakaoLoginController.new,
    );
