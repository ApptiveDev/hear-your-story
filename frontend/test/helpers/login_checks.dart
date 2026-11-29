import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// 로그인 화면의 필수 체크 글자. 연령 확인, 이용약관, 개인정보 수집·이용 순서다.
const loginCheckLabels = [
  '만 14세 이상입니다',
  '[필수] 이용약관에 동의합니다',
  '[필수] 개인정보 수집·이용에 동의합니다',
];

/// 로그인 화면의 필수 체크를 모두 누른다.
Future<void> checkLoginRequirements(WidgetTester tester) async {
  for (final label in loginCheckLabels) {
    await tester.ensureVisible(find.text(label));
    await tester.tap(find.text(label));
    await tester.pump();
  }
}

/// 필수 체크 상태 (연령, 이용약관, 개인정보 순서)
List<bool?> loginChecks(WidgetTester tester) => [
  for (final c in tester.widgetList<Checkbox>(find.byType(Checkbox))) c.value,
];
