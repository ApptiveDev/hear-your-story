import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/theme/app_icons.dart';
import '../../../core/theme/app_tokens.dart';
import '../../../core/widgets/app_header.dart';
import '../../../core/widgets/error_retry_view.dart';
import '../../../core/widgets/page_title.dart';
import '../../onboarding/presentation/session.dart';
import '../data/notification_providers.dart';
import '../domain/notification_settings.dart';
import '../domain/push_messaging.dart';
import 'notification_settings_controller.dart';
import 'push_permission_flow.dart';
import 'widgets/reminder_time_dialog.dart';

/// 마이 > 알림: 질문 알림과 시간, 상대방 답변 알림을 정한다.
class NotificationSettingsPage extends ConsumerStatefulWidget {
  const NotificationSettingsPage({super.key});

  static const title = '알림 설정';

  @override
  ConsumerState<NotificationSettingsPage> createState() =>
      _NotificationSettingsPageState();
}

class _NotificationSettingsPageState
    extends ConsumerState<NotificationSettingsPage> {
  late final AppLifecycleListener _lifecycle;

  /// 확인하기 전에는 null
  PushPermission? _permission;

  /// 저장하는 동안 누른 변경이 버려지지 않게 모든 항목을 막는다
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    // 휴대폰 설정에서 알림을 켜고 돌아오면 안내를 지운다
    _lifecycle = AppLifecycleListener(onResume: _checkPermission);
    _checkPermission();
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    super.dispose();
  }

  Future<void> _checkPermission() async {
    final permission = await ref.read(pushMessagingProvider).permission();
    if (mounted) setState(() => _permission = permission);
  }

  Future<void> _turnOnPermission() async {
    final messaging = ref.read(pushMessagingProvider);
    final before = _permission;
    final permission = await requestPushPermission(ref);
    if (!mounted) return;
    setState(() => _permission = permission);
    // 전에 이미 거절했다면 권한 창이 뜨지 않을 수 있어 휴대폰 설정을 연다.
    // 방금 처음 거절한 분은 설정으로 보내지 않는다.
    if (before == PushPermission.denied && permission == before) {
      await messaging.openSystemSettings();
    }
  }

  Future<void> _save(NotificationSettings next) async {
    if (_saving) return;
    setState(() => _saving = true);
    final messenger = ScaffoldMessenger.of(context);
    try {
      await ref
          .read(notificationSettingsControllerProvider.notifier)
          .save(next);
    } on Object catch (e) {
      if (!mounted || await handleSessionExpired(context, ref, e)) return;
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(
              e is ApiException
                  ? '저장하지 못했어요. ${e.userMessage}'
                  : '저장하지 못했어요. 다시 시도해 주세요.',
            ),
          ),
        );
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _pickTime(NotificationSettings settings) async {
    final picked = await showReminderTimeDialog(
      context,
      initial: settings.questionReminderTime,
    );
    if (picked == null || !mounted) return;
    if (picked == settings.questionReminderTime) return;
    await _save(settings.copyWith(questionReminderTime: picked));
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(notificationSettingsControllerProvider, (_, next) {
      final e = next.error;
      if (e != null) handleSessionExpired(context, ref, e);
    });
    final settings = ref.watch(notificationSettingsControllerProvider);
    return Scaffold(
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(
            AppSizes.screenPadding,
            0,
            AppSizes.screenPadding,
            AppSizes.screenPadding,
          ),
          children: [
            AppHeader(
              onBack: () =>
                  context.canPop() ? context.pop() : context.go('/my'),
            ),
            const SizedBox(height: 24),
            const PageTitle(
              title: NotificationSettingsPage.title,
              subtitle: '받고 싶은 소식과 시간을 정해 주세요',
            ),
            const SizedBox(height: 24),
            ...settings.when(
              loading: () => const [
                Padding(
                  padding: EdgeInsets.all(48),
                  child: Center(child: CircularProgressIndicator()),
                ),
              ],
              error: (_, _) => [
                ErrorRetryView(
                  message: '알림 설정을 불러오지 못했어요.',
                  onRetry: () =>
                      ref.invalidate(notificationSettingsControllerProvider),
                ),
              ],
              data: _content,
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _content(NotificationSettings settings) {
    final reminder = settings.questionReminderEnabled;
    return [
      if (_permission == PushPermission.denied ||
          _permission == PushPermission.notAsked) ...[
        _PermissionCard(onTurnOn: _turnOnPermission),
        const SizedBox(height: 16),
      ],
      if (_permission == PushPermission.unavailable) ...[
        const Text('지금은 이 휴대폰에서 알림을 받을 수 없어요.', style: AppText.bodyM),
        const SizedBox(height: 16),
      ],
      _Group(
        children: [
          _SwitchRow(
            title: '오늘의 질문 알림',
            on: '매일 정한 시간에 알려드려요. 이미 답한 날에는 보내지 않아요.',
            value: reminder,
            onChanged: _saving
                ? null
                : (value) =>
                      _save(settings.copyWith(questionReminderEnabled: value)),
          ),
          if (reminder)
            ListTile(
              enabled: !_saving,
              contentPadding: _rowPadding,
              title: Text(
                '알림 시간',
                style: AppText.bodyM.copyWith(color: AppColors.textStrong),
              ),
              subtitle: Text(
                settings.questionReminderTime.label,
                style: AppText.labelL,
              ),
              trailing: const Icon(
                AppIcons.arrowRight,
                size: 24,
                color: AppColors.textBrand,
              ),
              onTap: () => _pickTime(settings),
            ),
        ],
      ),
      const SizedBox(height: 16),
      _Group(
        children: [
          _SwitchRow(
            title: '상대방 답변 알림',
            on: '상대방이 답하면 바로 알려드려요.',
            value: settings.partnerAnswerEnabled,
            onChanged: _saving
                ? null
                : (value) =>
                      _save(settings.copyWith(partnerAnswerEnabled: value)),
          ),
        ],
      ),
    ];
  }
}

const _rowPadding = EdgeInsets.symmetric(horizontal: 20, vertical: 6);

/// 앱에서 켜 두었어도 휴대폰에서 막혀 있으면 알림이 오지 않는다고 알린다.
class _PermissionCard extends StatelessWidget {
  const _PermissionCard({required this.onTurnOn});
  final VoidCallback onTurnOn;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: AppColors.surfaceCard,
        borderRadius: BorderRadius.circular(AppRadius.cardSmall),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Text('휴대폰 알림이 꺼져 있어요', style: AppText.headingM),
          const SizedBox(height: 8),
          const Text('알림을 켜야 아래 소식을 받을 수 있어요.', style: AppText.bodyM),
          const SizedBox(height: 16),
          FilledButton(onPressed: onTurnOn, child: const Text('알림 켜기')),
        ],
      ),
    );
  }
}

class _Group extends StatelessWidget {
  const _Group({required this.children});
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppColors.surfaceWhite,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadius.cardSmall),
        side: const BorderSide(color: AppColors.borderSoft, width: 2),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 6),
        child: Column(children: children),
      ),
    );
  }
}

/// 켜고 끄는 줄. 색만으로 구분하지 않게 꺼진 상태를 글로도 알린다.
class _SwitchRow extends StatelessWidget {
  const _SwitchRow({
    required this.title,
    required this.on,
    required this.value,
    required this.onChanged,
  });

  final String title;

  /// 켜져 있을 때의 설명
  final String on;
  final bool value;

  /// null이면 누를 수 없다
  final ValueChanged<bool>? onChanged;

  @override
  Widget build(BuildContext context) {
    return SwitchListTile(
      contentPadding: _rowPadding,
      title: Text(
        title,
        style: AppText.bodyM.copyWith(color: AppColors.textStrong),
      ),
      subtitle: Text(value ? on : '꺼져 있어요', style: AppText.bodyS),
      value: value,
      onChanged: onChanged,
    );
  }
}
