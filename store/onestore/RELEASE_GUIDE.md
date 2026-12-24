# 원스토어 무료 첫 출시 가이드

기준 버전: v0.1.1 · 패키지: `com.bodymist.openbudgetbook` · 버전 코드: `2`

오픈가계부는 **100% 오프라인, 광고 없음, 인터넷 권한 없음, 기기 내부 저장**을 유지합니다. 제출을 위해 광고·분석·네트워크 SDK를 추가하지 않습니다. 이 문서는 준비 절차이며 실제 등록·출시 완료를 뜻하지 않습니다.

## 1. 무료 개인 개발자 가입과 상품 생성

- [ ] [ONEconsole](https://dev.onestore.net/)에서 대한민국 개인 개발자로 무료 가입하고 본인·이메일 인증을 완료합니다. [공식 개요](https://onestore-dev.gitbook.io/dev)와 [회원가입 안내](https://onestore-dev.gitbook.io/dev/docs/member/sign-up)를 확인합니다.
- [ ] 상품을 생성하고 Android 앱을 추가합니다. 판매 가격은 무료로 설정하고 가계부에 맞는 카테고리·이용등급·지원 기기·국가를 입력합니다.
- [ ] 개발자명과 실제 수신 가능한 고객지원 이메일을 등록합니다. 이메일은 개인정보 문의 담당자가 확인할 주소여야 합니다. 공개 문서에 임의의 주소를 만들지 않습니다.
- [ ] [LISTING.md](LISTING.md)의 각 코드 블록 내부를 해당 입력란에 복사합니다. 상품명 50자, 한줄 설명 100자, 상세 설명 1,300자 이내로 작성되어 있습니다. 저장 후 콘솔의 글자 수와 미리보기를 다시 확인합니다.

## 2. 릴리즈 서명과 빌드

**키스토어와 비밀번호를 잃으면 동일 서명의 업데이트를 배포할 수 없습니다.** 암호 관리 도구와 안전한 별도 저장소에 백업하고 복구 가능 여부를 확인하세요. `.jks`, `keystore.properties`, 비밀번호와 인코딩된 키는 Git에 올리지 않습니다. 저장소의 `.gitignore`에 이미 제외되어 있습니다.

JDK의 `keytool`로 키스토어를 만듭니다. 아래 명령은 저장소 루트 기준이며 비밀번호는 대화형 입력을 사용합니다.

```powershell
keytool -genkeypair -v -storetype JKS -keystore .\onestore-release.jks -alias onestore-release -keyalg RSA -keysize 2048 -validity 10000
```

### GitHub Actions 사용

저장소의 설정 → 비밀 값 및 변수 → Actions에 다음 네 가지 비밀 값을 등록합니다. 기존 `.github/workflows/release.yml`과 이름이 일치해야 합니다.

| 비밀 값 이름 | 입력할 값 |
| --- | --- |
| `KEYSTORE_BASE64` | 키스토어 전체를 Base64로 인코딩한 한 줄 |
| `KEYSTORE_PASSWORD` | 키스토어 비밀번호 |
| `KEY_ALIAS` | `onestore-release` |
| `KEY_PASSWORD` | 키 비밀번호 |

PowerShell에서 인코딩된 키를 화면에 출력하지 않고 클립보드로 복사할 수 있습니다. 등록 후 클립보드를 비웁니다.

```powershell
Set-Clipboard -Value ([Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\onestore-release.jks))))
Set-Clipboard -Value ''
```

두 명령은 연속 실행하지 말고 첫 명령 실행 → 비밀 값 등록 → 두 번째 명령 실행 순서로 진행합니다. Base64는 암호화가 아니므로 비밀번호처럼 보호합니다.

- [ ] 팀장의 검수와 통합 후 Actions의 `Release` 워크플로를 수동 실행하고 버전 태그 입력값에 `v0.1.1`을 지정합니다. 단위 테스트·릴리즈 빌드·서명 검증이 성공한 산출물을 내려받습니다. 수동 실행은 워크플로 산출물을 만들고, 버전 태그 푸시는 공개 GitHub 릴리즈를 만듭니다. 이 준비 작업에서는 커밋·푸시·워크플로 실행을 하지 않습니다.

### 로컬 빌드 사용

루트에 아래 형식의 `keystore.properties`를 직접 만듭니다. 경로는 저장소 루트 기준이며 실제 비밀번호로 바꿉니다. 환경 변수 `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`가 있으면 해당 값이 우선합니다.

```properties
storeFile=onestore-release.jks
storePassword=실제_키스토어_비밀번호
keyAlias=onestore-release
keyPassword=실제_키_비밀번호
```

Android SDK 위치가 자동으로 인식되지 않으면 추적되지 않는 `local.properties`에 SDK 경로를 지정합니다. Windows에서는 역슬래시 대신 슬래시를 사용합니다.

```properties
sdk.dir=C:/Users/사용자명/AppData/Local/Android/Sdk
```

```powershell
.\gradlew.bat testDebugUnitTest assembleRelease bundleRelease
```

- [ ] 서명 값 네 개가 모두 설정되어 있는지 확인합니다. 설정이 없으면 서명되지 않은 릴리즈가 생성될 수 있으므로 빌드 성공만으로 판단하지 않습니다.
- [ ] APK: `app/build/outputs/apk/release/app-release.apk`
- [ ] AAB: `app/build/outputs/bundle/release/app-release.aab`
- [ ] SDK의 `build-tools/36.0.0/apksigner.bat verify --verbose`로 APK 서명을 확인하고 JDK의 `jarsigner -verify -verbose -certs`로 AAB 서명을 확인합니다. `apksigner`는 APK 경로, `jarsigner`는 AAB 경로를 마지막 인수로 전달합니다.
- [ ] 최초 제출한 서명 키를 다음 업데이트에도 사용하고, 다음 버전은 버전 코드를 증가시킵니다.

## 3. 공개 개인정보처리방침 확인

- [ ] [개인정보처리방침 공개 URL](https://github.com/bodyMist/OpenBudgetBook/blob/main/PRIVACY.md)을 로그아웃한 브라우저에서 열어 읽을 수 있는지 확인합니다.
- [ ] 현재 브랜치의 보강 내용이 통합되어 공개 URL에 반영된 후 등록합니다. 브랜치에서 파일을 수정하는 것만으로 `main`의 문서가 바뀌지는 않습니다.
- [ ] 개인정보 보유·파기, 이용자·법정대리인의 권리, 알림 접근·생체 인증 목적, JSON 백업 범위와 문의 채널을 확인합니다. 고객지원 이메일은 ONEconsole에 실제 등록하여 상품 상세 페이지에 표시되도록 합니다.

## 4. 그래픽 업로드

다음은 이번 제출 패키지의 제작 기준입니다. 최종 업로드 때 ONEconsole 입력란의 최신 규격과 대조합니다.

| 항목 | 파일·수량 | 픽셀 규격 | 형식·용량 |
| --- | --- | --- | --- |
| 대표 아이콘 | `assets/icon-512x512.png` | 정확히 512 × 512 | PNG, 1,000,000바이트 이하 |
| 메인 배너 | `assets/banner-1024x578.png` | 정확히 1024 × 578 | PNG, 1,000,000바이트 이하 |
| 스크린샷 | `assets/screenshots/`에 실제 촬영본 6장 준비됨 | 모두 585 × 1300, 원본 종횡비 9:20 유지 | PNG, 장당 1,000,000바이트 이하 |

대표 아이콘은 실제 런처 벡터의 108 × 108 좌표와 비율을 유지하고 인디고 배경을 전체에 채웠습니다. 배너는 인디고 그라데이션·맑은 고딕·실제 앱 심볼을 사용합니다. `generate_assets.ps1`로 다시 생성할 수 있습니다.

- [ ] 각 이미지의 크기·용량·투명도·한국어 글꼴·텍스트 잘림을 원본 크기에서 검수하고 콘솔 미리보기의 자동 마스킹도 확인합니다.
- [ ] 실물 앱 화면을 촬영하고 실제 금융 정보·이름·계좌번호·상태 표시줄 알림을 노출하지 않습니다.

## 5. 데모 복원과 스크린샷 6장 촬영

2026-12-25에 임시 Pixel 7 AVD의 Android 34에서 최신 디버그 APK를 실행하고, 시스템 파일 선택기의 JSON 백업 복원 흐름을 거쳐 아래 실제 앱 스크린샷 6장을 준비했습니다. `assets/screenshots/`의 파일을 업로드하고 팀장이 최종 시각 검수합니다. 서울 시간대·라이트 모드·기본 글자 크기와 화면 배율을 사용했으며, 데모 모드로 시계 10:00·배터리 100%·알림 아이콘 숨김을 적용했습니다.

| 준비된 파일 | 내용 | 해상도 | 파일 크기 |
| --- | --- | --- | ---: |
| [01-ledger.png](assets/screenshots/01-ledger.png) | 2026년 12월 일일 가계부와 수입·지출·합계 | 585 × 1300 | 137,372바이트 |
| [02-stats-donut.png](assets/screenshots/02-stats-donut.png) | 12월 지출 도넛과 분류별 범례 | 585 × 1300 | 130,650바이트 |
| [03-stats-trend.png](assets/screenshots/03-stats-trend.png) | 2026년 7~12월 수입·지출 추이 | 585 × 1300 | 111,852바이트 |
| [04-assets.png](assets/screenshots/04-assets.png) | 자산·부채·순자산 요약과 은행·카드·현금 | 585 × 1300 | 112,072바이트 |
| [05-notification-parser.png](assets/screenshots/05-notification-parser.png) | 가상 알림의 동네서점·-12,500원·신한카드 분석 결과 | 585 × 1300 | 132,641바이트 |
| [06-color-theme.png](assets/screenshots/06-color-theme.png) | 5종 색상 테마와 스와치 선택 화면 | 585 × 1300 | 129,527바이트 |

원본 1080 × 2400 화면을 고품질 바이큐빅 방식으로 축소했습니다. 여섯 장 모두 원본 종횡비를 유지하며 PNG 헤더·해상도·용량 검사와 직접 시각 확인을 통과했습니다. 8픽셀 간격 표본에서 이미지별 고유 색상은 498~609개, 최빈색 비율은 34.0~79.0%, 검정 픽셀 비율은 0.3% 이하로 확인해 검은 화면·단색 빈 화면을 배제했습니다. 오류 토스트와 키보드 가림도 없습니다. 도넛은 ‘주거/통신’ 조각을 선택해 중앙에 전체 분류명·46.2%·725,000원을 표시했습니다. 긴 범례와 자산 메모의 일부는 현재 앱의 기본 줄임표로 표시됩니다.

촬영용 `OpenBudgetBook_Phone_Capture`는 `adb -s emulator-5580 emu kill`로 종료하고 `avdmanager delete avd --name OpenBudgetBook_Phone_Capture`로 삭제했습니다. 기존 `Lenovo_Xiaoxin_Pad_Pro_12.7_2025` AVD는 수정하지 않았습니다. 정리 후 확인 결과는 다음과 같습니다.

```text
emulator -list-avds
Lenovo_Xiaoxin_Pad_Pro_12.7_2025

adb devices
List of devices attached
```

임시 AVD의 `.avd` 디렉터리와 `.ini` 파일도 모두 존재하지 않는 것을 확인했습니다. 아래는 같은 화면을 다시 촬영할 때의 절차입니다.

- [ ] 개인 기록이 없는 전용 테스트 기기·에뮬레이터를 사용합니다. 기존 기록이 있으면 먼저 JSON 백업을 안전한 위치에 저장합니다. 복원은 거래·자산·분류·예산을 교체하고 알림함을 비웁니다.
- [ ] `store/onestore/sample-demo-backup.json`을 USB 등으로 기기에 복사한 뒤 **더보기 → JSON 백업 복원**에서 선택합니다. 앱에 인터넷 권한을 추가할 필요가 없습니다.
- [ ] 시간대는 서울로 설정하고 가계부·통계의 표시 월을 **2026년 12월**로 맞춥니다. 데모는 2026년 7~12월의 가상 데이터이며 12월 24일까지 거래가 있습니다. 실제 기기 날짜를 바꿀 필요는 없습니다.
- [ ] 은행·카드·현금 3개 그룹, 자산 5개, 거래 50건(12월 25건), 전체 월 예산과 분류별 예산 4개가 표시되는지 확인합니다. 체크카드는 별도 생활비 잔액을 관리하는 예시이며 연결 계좌 잔액과 자동 합산되지 않습니다. 할부는 원금 300,000원을 한 건에 기록한 것이며 매달 자동 분할되는 예시가 아닙니다.

| 순서 | 화면 | 촬영 방법 |
| --- | --- | --- |
| 1 | 가계부 일일 또는 달력 | 2026년 12월, 거래가 있는 날짜와 수입·지출 요약 표시 |
| 2 | 통계의 분류별 도넛 | 2026년 12월 지출, 다양한 분류의 범례와 차트 표시 |
| 3 | 통계의 월별 추이 | 표시 월을 2026년 12월로 두고 최근 6개월 선택 |
| 4 | 자산 | 은행·카드·현금과 자산·부채·순자산 요약 표시 |
| 5 | 더보기 → 알림함 → 테스트 알림 파싱 | `신한카드 승인 12,500원 일시불 동네서점`을 입력해 가상 분석 결과 표시 |
| 6 | 더보기 → 색상 테마 | 5종 테마 선택 화면 또는 원하는 테마가 반영된 가계부 표시 |

JSON 복원으로 알림함의 등록 대기 목록을 채울 수 없습니다. ‘테스트 알림 파싱’은 실제 파서를 실행하지만 결과를 저장하지 않습니다. 알림 접근 허용 없이 위 대화상자를 촬영할 수 있으며 이를 실제 수신 내역처럼 소개하지 않습니다. 실제 자동 입력을 검증하려면 별도로 알림 접근을 허용하고 알림 수신을 활성화합니다.

촬영 전 글자 크기와 화면 배율을 기본값으로 맞추고 촬영 시 키보드를 닫습니다. 원본 종횡비를 유지하며 최대 변을 1300픽셀 이하로 축소한 뒤 글자 가독성과 장당 용량을 확인합니다. 스크린샷은 실제 앱 화면을 촬영해 준비하며 다시 촬영할 때에도 합성 화면을 사용하지 않습니다.

## 6. 바이너리 업로드·검증·출시

- [ ] [공식 상품등록과 관리 안내](https://onestore-dev.gitbook.io/dev/docs/apps)를 확인하고 서명이 검증된 APK 또는 AAB를 Android 바이너리로 업로드합니다.
- [ ] 앱 이름·패키지·버전·가격·이용등급·지원 기기·권한 고지·개인정보처리방침·고객지원 이메일·이미지·설명이 일치하는지 확인합니다.
- [ ] [LISTING.md](LISTING.md)의 검증 참고 메모를 입력하고 데모 JSON을 콘솔에서 허용하는 첨부 방식으로 전달합니다. 첨부란이 없다면 검증 담당자에게 접근 가능한 파일 전달 방법을 확인합니다. 로그인 계정은 필요하지 않습니다.
- [ ] 검증을 요청하고 보완 요청을 처리합니다. 검증 완료 후 판매·출시 상태를 확인합니다.
- [ ] 원스토어에서 실제 설치해 비행기 모드의 수동 기록·통계·자산·백업·앱 잠금을 확인하고 상품 상세 페이지의 이미지·설명·문의 링크도 점검합니다.

## 로컬 제출 패키지 검증

```powershell
python .\store\onestore\prepare_demo.py
powershell -NoProfile -ExecutionPolicy Bypass -File .\store\onestore\generate_assets.ps1
.\gradlew.bat testDebugUnitTest
```

문구 생성기는 공백과 줄바꿈을 포함한 글자 수를 출력합니다. `StoreAssetsValidationTest`는 실제 백업 파서와 검증 규칙, 데모 구성, 아이콘·배너 및 실제 스크린샷 6장의 PNG 헤더·해상도·용량, 필수 문서와 등록 문구 제한을 확인합니다. 2026-12-25에 `testDebugUnitTest`가 **BUILD SUCCESSFUL in 29s**로 완료되었고, 전체 19개 클래스·146개 테스트에서 실패·오류·건너뜀은 모두 0건입니다. 테스트 결과는 `app/build/reports/tests/testDebugUnitTest/index.html`에서 확인합니다.
