import 'package:flutter_test/flutter_test.dart';
import 'package:life_record/features/notification/data/notification_settings_dto.dart';
import 'package:life_record/features/notification/domain/notification_settings.dart';

void main() {
  test('서버 값과 화면 문구로 바꾼다', () {
    expect(ReminderTime.parse('20:00').label, '오후 8시');
    expect(ReminderTime.parse('08:30').label, '오전 8시 30분');
    expect(ReminderTime.parse('00:00').label, '오전 12시');
    expect(ReminderTime.parse('12:10').label, '오후 12시 10분');
    expect(const ReminderTime(8, 0).apiValue, '08:00');
  });

  test('형식이 다른 시간은 받지 않는다', () {
    for (final value in ['24:00', '8:00', '20:60', '20:00:00', '']) {
      expect(() => ReminderTime.parse(value), throwsFormatException);
    }
  });

  test('오전·오후로 고른 시간을 24시간으로 바꾼다', () {
    ReminderTime pick(bool afternoon, int hour12) => ReminderTime.from12Hour(
      afternoon: afternoon,
      hour12: hour12,
      minute: 0,
    );
    expect(pick(false, 12), const ReminderTime(0, 0));
    expect(pick(true, 12), const ReminderTime(12, 0));
    expect(pick(true, 8), const ReminderTime(20, 0));
  });

  test('받은 JSON을 그대로 다시 보낸다', () {
    final json = {
      'questionReminderEnabled': false,
      'questionReminderTime': '07:10',
      'partnerAnswerEnabled': true,
    };
    final settings = NotificationSettingsDto.fromJson(json);
    expect(NotificationSettingsDto.toJson(settings), json);
  });
}
