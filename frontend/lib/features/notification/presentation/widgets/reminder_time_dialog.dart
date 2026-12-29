import 'package:flutter/cupertino.dart' show CupertinoPicker;
import 'package:flutter/material.dart';

import '../../../../core/theme/app_tokens.dart';
import '../../domain/notification_settings.dart';

/// 알림 시간을 오전·오후, 시, 분(10분 단위)으로 고른다. 취소하면 null.
Future<ReminderTime?> showReminderTimeDialog(
  BuildContext context, {
  required ReminderTime initial,
}) => showDialog<ReminderTime>(
  context: context,
  builder: (_) => _ReminderTimeDialog(initial: initial),
);

class _ReminderTimeDialog extends StatefulWidget {
  const _ReminderTimeDialog({required this.initial});
  final ReminderTime initial;

  @override
  State<_ReminderTimeDialog> createState() => _ReminderTimeDialogState();
}

class _ReminderTimeDialogState extends State<_ReminderTimeDialog> {
  static const _noons = ['오전', '오후'];
  static final _hours = [for (var h = 1; h <= 12; h++) '$h시'];
  static final _minutes = [
    for (var m = 0; m < 60; m += ReminderTime.minuteStep) '$m분',
  ];

  late int _noon = widget.initial.isAfternoon ? 1 : 0;
  late int _hour = widget.initial.hour12 - 1;
  late int _minute = widget.initial.minute ~/ ReminderTime.minuteStep;

  ReminderTime get _selected => ReminderTime.from12Hour(
    afternoon: _noon == 1,
    hour12: _hour + 1,
    minute: _minute * ReminderTime.minuteStep,
  );

  @override
  Widget build(BuildContext context) {
    return Dialog(
      backgroundColor: AppColors.surfaceWhite,
      surfaceTintColor: Colors.transparent,
      insetPadding: const EdgeInsets.all(AppSizes.screenPadding),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadius.cardSmall),
      ),
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(24, 28, 24, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Semantics(
              header: true,
              child: const Text(
                '몇 시에 알려드릴까요?',
                textAlign: TextAlign.center,
                style: AppText.headingM,
              ),
            ),
            const SizedBox(height: 8),
            // 고른 시간을 글로도 보여준다
            Text(
              _selected.label,
              textAlign: TextAlign.center,
              style: AppText.labelL,
            ),
            const SizedBox(height: 16),
            Row(
              children: [
                _Wheel(
                  label: '오전 오후',
                  items: _noons,
                  initial: _noon,
                  onChanged: (i) => setState(() => _noon = i),
                ),
                _Wheel(
                  label: '시',
                  items: _hours,
                  initial: _hour,
                  onChanged: (i) => setState(() => _hour = i),
                ),
                _Wheel(
                  label: '분',
                  items: _minutes,
                  initial: _minute,
                  onChanged: (i) => setState(() => _minute = i),
                ),
              ],
            ),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(_selected),
              child: const Text('저장'),
            ),
            const SizedBox(height: 16),
            OutlinedButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('취소'),
            ),
          ],
        ),
      ),
    );
  }
}

/// 위아래로 굴려 하나를 고르는 칸. 글씨를 키우면 칸도 함께 커진다.
class _Wheel extends StatefulWidget {
  const _Wheel({
    required this.label,
    required this.items,
    required this.initial,
    required this.onChanged,
  });

  final String label;
  final List<String> items;
  final int initial;
  final ValueChanged<int> onChanged;

  @override
  State<_Wheel> createState() => _WheelState();
}

class _WheelState extends State<_Wheel> {
  late final _controller = FixedExtentScrollController(
    initialItem: widget.initial,
  );

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final extent = MediaQuery.textScalerOf(context).scale(44);
    return Expanded(
      child: Semantics(
        label: widget.label,
        child: SizedBox(
          height: extent * 3,
          child: CupertinoPicker(
            key: ValueKey('reminder-${widget.label}'),
            scrollController: _controller,
            itemExtent: extent,
            onSelectedItemChanged: widget.onChanged,
            children: [
              for (final item in widget.items)
                Center(
                  child: Text(
                    item,
                    maxLines: 1,
                    style: AppText.bodyL.copyWith(color: AppColors.textStrong),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
