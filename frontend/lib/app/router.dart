import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter/foundation.dart';
import 'package:go_router/go_router.dart';

import '../features/parent_answer/presentation/parent_answer_page.dart';
import '../features/recording/presentation/recording_args.dart';
import '../features/recording/presentation/recording_page.dart';
import 'parent_only_page.dart';
import '../features/onboarding/presentation/onboarding_page.dart';
import '../features/pairing/presentation/pairing_page.dart';
import '../features/today/presentation/today_page.dart';
import '../core/config/app_config.dart';
import '../features/child_answer/presentation/child_answer_args.dart';
import '../features/child_answer/presentation/child_answer_page.dart';
import '../features/stories/presentation/stories_calendar_page.dart';
import '../features/stories/presentation/stories_page.dart';
import '../features/stories/presentation/story_detail_page.dart';
import '../features/account/presentation/account_deleted_page.dart';
import '../features/account/domain/legal_documents.dart';
import '../features/account/presentation/legal_page.dart';
import '../features/account/presentation/my_page.dart';
import '../features/notification/presentation/notification_settings_page.dart';
import '../core/widgets/app_tab_shell.dart';

final routerProvider = Provider<GoRouter>((ref) {
  const demo = String.fromEnvironment('PART_B_DEMO');
  return GoRouter(
    // debug·Mock 모드의 화면 단독 확인용. 실제 API·release에서는 적용하지 않는다.
    initialLocation: kDebugMode && AppConfig.useMock && demo == 'recording'
        ? '/recording'
        : kDebugMode && AppConfig.useMock && demo == 'answer'
        ? '/parent-answer'
        : '/onboarding',
    routes: [
      GoRoute(
        path: '/onboarding',
        builder: (context, state) => const OnboardingPage(),
      ),
      GoRoute(
        path: '/pairing',
        builder: (context, state) => const PairingPage(),
      ),
      GoRoute(
        path: '/recording',
        redirect: (context, state) =>
            state.extra is! RecordingArgs && !AppConfig.useMock
            ? '/today'
            : null,
        builder: (context, state) => ParentOnlyPage(
          child: RecordingPage(
            args: state.extra is RecordingArgs
                ? state.extra! as RecordingArgs
                : RecordingArgs.demo,
          ),
        ),
      ),
      GoRoute(
        path: '/parent-answer',
        builder: (context, state) =>
            const ParentOnlyPage(child: ParentAnswerPage()),
      ), // 부모가 자녀의 글과 TTS를 확인
      GoRoute(
        path: '/child-answer',
        // 실제 API 모드에서 args 없이 들어오면 홈으로 돌려보낸다.
        redirect: (context, state) =>
            state.extra == null && !AppConfig.useMock ? '/today' : null,
        builder: (context, state) => ChildAnswerPage(
          args: state.extra as ChildAnswerArgs? ?? ChildAnswerArgs.demo,
        ),
      ),
      // 아래 탭 막대가 붙는 화면들 (Figma Tab/Bar: 홈·책장·달력·마이)
      ShellRoute(
        builder: (context, state, child) =>
            AppTabShell(location: state.uri.path, child: child),
        routes: [
          GoRoute(
            path: '/today',
            builder: (context, state) => const TodayPage(),
          ),
          GoRoute(
            path: '/stories',
            builder: (context, state) => const StoriesPage(),
            routes: [
              GoRoute(
                path: 'calendar',
                // 월별 API 배포·연동을 확인하고 기능 플래그를 켠 빌드에서만 연다.
                redirect: (context, state) =>
                    AppConfig.storiesMonthApi ? null : '/stories',
                builder: (context, state) => const StoriesCalendarPage(),
              ),
              // calendar보다 뒤에 둬야 /stories/calendar가 이야기 id로 읽히지 않는다
              GoRoute(
                path: ':storyId',
                builder: (context, state) => StoryDetailPage(
                  storyId: state.pathParameters['storyId']!,
                  month: state.uri.queryParameters['month'],
                ),
              ),
            ],
          ),
          GoRoute(path: '/my', builder: (context, state) => const MyPage()),
        ],
      ),
      // 탭 막대 없이 여는 화면 (마이에서 연다)
      GoRoute(
        path: '/my/notifications',
        redirect: (context, state) =>
            AppConfig.pushNotificationApi ? null : '/my',
        builder: (context, state) => const NotificationSettingsPage(),
      ),
      GoRoute(
        path: '/my/privacy',
        builder: (context, state) => const LegalPage(document: privacyPolicy),
      ),
      GoRoute(
        path: '/my/terms',
        builder: (context, state) => const LegalPage(document: termsOfService),
      ),
      GoRoute(
        path: '/account-deleted',
        builder: (context, state) => const AccountDeletedPage(),
      ),
    ],
  );
});
