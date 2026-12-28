import '../domain/notification_settings.dart';

/// `GET`·`PUT /users/me/notification-settings`의 JSON
class NotificationSettingsDto {
  const NotificationSettingsDto._();

  static NotificationSettings fromJson(Map<String, dynamic> json) =>
      NotificationSettings(
        questionReminderEnabled: json['questionReminderEnabled'] as bool,
        questionReminderTime: ReminderTime.parse(
          json['questionReminderTime'] as String,
        ),
        partnerAnswerEnabled: json['partnerAnswerEnabled'] as bool,
      );

  static Map<String, dynamic> toJson(NotificationSettings settings) => {
    'questionReminderEnabled': settings.questionReminderEnabled,
    'questionReminderTime': settings.questionReminderTime.apiValue,
    'partnerAnswerEnabled': settings.partnerAnswerEnabled,
  };
}
