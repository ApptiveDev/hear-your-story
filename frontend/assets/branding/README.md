# Android 앱 아이콘

- `logo-original.png`: 사용자가 디자이너에게 받아 제공한 원본. 비율·색상을 보존한다.
- `launcher-icon.png`: 원본의 바깥 흰색/투명 여백만 정리한 512×512 정사각형 이미지.
- `android/app/src/main/res/mipmap-*/ic_launcher.png`: 구형 Android 런처용 5개 밀도.
- `drawable-*/ic_launcher_foreground.png`와 `mipmap-anydpi-v26/ic_launcher.xml`:
  Android 8 이상 원형·둥근 사각형 마스크 대응. 캐릭터 전체를 안전 영역 안에 배치한다.

원본을 교체한 뒤 `frontend/`에서 다음 명령으로 PNG를 다시 생성한다.

```bash
flutter pub get
dart run scripts/generate_app_icons.dart
```

`image`는 생성용 개발 의존성이며 앱 실행에는 추가하지 않는다.
이번 적용 대상은 홈 화면·앱 목록·설정 등에 사용하는 Android 런처 아이콘이다.
로그인 화면의 임시 하트 로고와 iOS/Web 아이콘은 이 작업에서 변경하지 않는다.
스토어 등록 이미지는 해당 콘솔의 규격에 맞춰 별도로 확인한다.
아이콘 변경은 hot reload로 적용되지 않으므로 APK를 다시 빌드·설치한다.
런처가 이전 이미지를 캐시하면 앱을 다시 실행하거나 런처를 새로고침한다.
