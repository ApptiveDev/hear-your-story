/// 질문 알림을 받을 시각. 서버와는 `HH:mm`(한국 시간)으로 주고받는다.
class ReminderTime {
  const ReminderTime(this.hour, this.minute);

  factory ReminderTime.parse(String value) {
    final match = _pattern.firstMatch(value);
    if (match == null) throw FormatException('HH:mm 형식이 아니다', value);
    return ReminderTime(int.parse(match[1]!), int.parse(match[2]!));
  }

  /// 오전·오후와 1~12시로 고른 값을 24시간으로 바꾼다. 오전 12시는 0시다.
  factory ReminderTime.from12Hour({
    required bool afternoon,
    required int hour12,
    required int minute,
  }) => ReminderTime(hour12 % 12 + (afternoon ? 12 : 0), minute);

  static final _pattern = RegExp(r'^([01]\d|2[0-3]):([0-5]\d)$');

  /// 고를 수 있는 분 간격
  static const minuteStep = 10;

  final int hour;
  final int minute;

  bool get isAfternoon => hour >= 12;
  int get hour12 => hour % 12 == 0 ? 12 : hour % 12;

  /// 서버에 보내는 값. 예: `20:00`
  String get apiValue =>
      '${hour.toString().padLeft(2, '0')}:${minute.toString().padLeft(2, '0')}';

  /// 화면에 보여주는 값. 예: `오후 8시 30분`
  String get label {
    final noon = isAfternoon ? '오후' : '오전';
    return minute == 0 ? '$noon $hour12시' : '$noon $hour12시 $minute분';
  }

  @override
  bool operator ==(Object other) =>
      other is ReminderTime && other.hour == hour && other.minute == minute;

  @override
  int get hashCode => Object.hash(hour, minute);
}

/// 내 알림 설정
class NotificationSettings {
  const NotificationSettings({
    required this.questionReminderEnabled,
    required this.questionReminderTime,
    required this.partnerAnswerEnabled,
  });

  /// 정한 시간에 오는 오늘의 질문 알림
  final bool questionReminderEnabled;
  final ReminderTime questionReminderTime;

  /// 상대방이 답했을 때 오는 알림
  final bool partnerAnswerEnabled;

  NotificationSettings copyWith({
    bool? questionReminderEnabled,
    ReminderTime? questionReminderTime,
    bool? partnerAnswerEnabled,
  }) => NotificationSettings(
    questionReminderEnabled:
        questionReminderEnabled ?? this.questionReminderEnabled,
    questionReminderTime: questionReminderTime ?? this.questionReminderTime,
    partnerAnswerEnabled: partnerAnswerEnabled ?? this.partnerAnswerEnabled,
  );
}
