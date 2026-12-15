# 사진 API 제안 — 미구현

기존 명세에 섞여 있던 제안이다. 현재 구현·확정 계약이 아니며, 도입 시
[변경 절차](../../AGENTS.md#api-계약-변경)에 따라 Issue와 담당자 확인,
명세·구현·프론트 모델·Mock·테스트 동기화를 진행한다.
현재 API의 단일 기준은 [API 계약](../api-contract.md)이다.
아래 절 번호는 이동 전 참조 번호이며 2.9는 아래 사진 파일 조건을 가리킨다.

### 1.1 출시 준비 기능 — 개발 초안

다음 기능은 요구사항만 합의한 **미구현 초안**이다. 현재 서버와 앱이 지원하는
계약으로 간주하지 않는다.

| 기능 | 현재 동작 | 구현 PR에서 함께 변경할 항목 |
|---|---|---|
| `PUT /assignments/{assignmentId}/my-photo` | 미구현 | 백엔드 저장·권한·DTO·테스트, 프론트 모델·업로드·Mock·테스트 |
| `DELETE /assignments/{assignmentId}/my-photo` | 미구현 | 백엔드 삭제·권한·테스트, 프론트 삭제 흐름·Mock·테스트 |


### 2.9 사진 파일 — 초안, 미구현

- 부모와 자녀는 각 assignment에 본인이 올린 사진을 최대 1장 보관한다.
- 허용 MIME: `image/jpeg`, `image/png`, `image/webp`
- 최대 크기: 10 MiB, 한 변 최대 4096px
- 업로드 필드명: `photoFile`
- 원본과 썸네일은 비공개 R2 bucket에 저장하고 DB에는 object key만 저장한다.
- 조회 응답의 `url`, `thumbnailUrl`은 만료 시간이 짧은 signed URL이다. 만료되면
  원래 조회 API를 다시 호출한다.
- 공개 전에는 상대방 사진 필드를 생략하고, `REVEALED` 이후 또는 지난 이야기에서만
  서로의 사진을 반환한다.
- 커버 플로우는 `thumbnailUrl`을 사용하는 프론트 UI이며 별도 API가 아니다.


### 5.10 본인 사진 첨부·교체 — `PUT /assignments/{assignmentId}/my-photo` — 초안, 미구현

부모·자녀 공통 API다. 인증 사용자 역할로 사진 소유자를 결정하며 role이나 userId를
body로 받지 않는다. 같은 assignment에 다시 호출하면 기존 사진을 교체한다.

```text
Content-Type: multipart/form-data
photoFile: family-photo.jpg
```

응답 `200 OK`:

```json
{
  "photoId": "photo_parent_01J8MB1AC0F5K7J4B1S2ZQ8W3R",
  "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
  "ownerRole": "PARENT",
  "url": "https://signed.example.com/photos/parent-original.jpg?expires=...",
  "thumbnailUrl": "https://signed.example.com/photos/parent-thumb.webp?expires=...",
  "expiresAt": "2026-11-04T15:15:00+09:00",
  "updatedAt": "2026-11-04T15:00:00+09:00"
}
```

- 본인의 assignment가 아니면 `403 RESOURCE_ACCESS_DENIED`다.
- 형식·크기·해상도 제한은 2.9를 따른다.
- 새 파일과 썸네일 저장이 모두 성공한 뒤 기존 파일을 삭제한다.
- 사진 업로드 실패는 기존 음성·텍스트 답변 제출 상태를 변경하지 않는다.


### 5.11 본인 사진 삭제 — `DELETE /assignments/{assignmentId}/my-photo` — 초안, 미구현

인증 사용자가 해당 assignment에 올린 사진과 썸네일을 삭제하고 `204 No Content`를
반환한다. 사진이 없으면 `404 PHOTO_NOT_FOUND`, 다른 사람 리소스면
`403 RESOURCE_ACCESS_DENIED`다. 음성·텍스트 답변과 이야기 자체는 유지한다.
