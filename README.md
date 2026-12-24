# 오픈가계부 (OpenBudgetBook)

**광고 없이, 서버 없이, 내 기기 안에서만 동작하는 오픈소스 안드로이드 가계부**

[![GitHub Release](https://img.shields.io/github/v/release/bodyMist/OpenBudgetBook?logo=github)](https://github.com/bodyMist/OpenBudgetBook/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.09.00-4285F4?logo=jetpackcompose&logoColor=white)
![Material 3](https://img.shields.io/badge/Material%203-1.4.0-6750A4?logo=materialdesign&logoColor=white)
![Min SDK](https://img.shields.io/badge/minSdk-26-3DDC84?logo=android&logoColor=white)
![Target SDK](https://img.shields.io/badge/targetSdk-36-3DDC84?logo=android&logoColor=white)
![Offline](https://img.shields.io/badge/100%25-Offline-success)
![No Ads](https://img.shields.io/badge/No%20Ads-no%20tracking-blue)

## 프로젝트 소개

오픈가계부는 광고와 계정 가입, 네트워크 통신 없이 기기 내부에서만 동작하는 오픈소스 개인 가계부 앱입니다. 모든 데이터는 기기 내부 저장소(Room 데이터베이스와 DataStore)에만 보관됩니다.

최신 안드로이드 환경에 맞춰 Edge-to-Edge 화면, 예측형 뒤로 가기, AMOLED에 어울리는 다크 테마를 지원합니다.

## 주요 기능

### 가계부
- 일일, 달력, 월별, 합계 보기를 탭으로 전환하며, 월 시작일(예: 급여일)을 직접 지정할 수 있습니다.
- 거래 입력 화면에 계산기 키패드가 내장되어 있어 금액을 수식으로 입력할 수 있습니다.
- 수입, 지출, 이체 세 가지 유형을 지원하며, 신용카드 지출은 할부로 등록할 수 있습니다.
- 메모, 분류, 자산을 기준으로 거래를 검색합니다.

### 통계
- 분류별 인터랙티브 도넛 차트에서 항목을 눌러 세부 거래까지 내려가 볼 수 있습니다(드릴다운).
- 최근 6개월 또는 12개월 추이를 바 차트로 비교합니다.

### 자산
- 복식부기 방식으로 총 자산, 총 부채, 순자산을 계산합니다.
- 자산을 그룹별로 관리하며, 신용카드에는 결산일과 결제일을 설정할 수 있습니다.
- 실제 잔액과 앱의 잔액이 다르면 잔액 보정 기능으로 차액을 맞춥니다.

### 결제 알림 자동 입력
- `NotificationListenerService`로 카드사, 은행, 간편결제 앱의 푸시 알림을 읽어 거래로 변환합니다.
- 삼성카드, 신한카드, KB국민카드, 카카오뱅크, 토스, 카카오페이, 삼성월렛 등 주요 앱의 알림 형식을 파싱합니다.
- 파싱된 결과는 **등록 대기함**에 모이며, 확인 후 등록하거나 **자동 등록** 옵션으로 바로 저장할 수 있습니다.
- 설정 화면의 테스트 파싱으로 알림 문구가 올바르게 인식되는지 미리 확인할 수 있습니다.

### 엑셀·CSV 데이터 가져오기
- `.xlsx`, `.csv`, `.tsv`, `.txt` 파일을 지원하며, UTF-8, CP949(MS949, EUC-KR) 등 인코딩을 자동으로 감지합니다.
- 이체 거래가 두 줄로 기록되어 있어도 중복 없이 한 건으로 합칩니다.
- 파일에 있는 자산과 분류가 앱에 없으면 자동으로 생성합니다.
- 실제 반영 전에 미리보기로 내용을 확인하고, 이미 존재하는 거래는 건너뜁니다.

### 백업과 내보내기
- 전체 데이터를 로컬 JSON 파일로 백업하고 복원합니다.
- 엑셀에서 한글이 깨지지 않도록 UTF-8 BOM이 포함된 CSV로 내보냅니다.
- 파일 입출력은 모두 SAF(Storage Access Framework)를 사용하므로 저장 위치를 직접 선택합니다.

### 보안과 개인화
- 4자리 PIN과 지문·얼굴 생체인증으로 앱을 잠급니다.
- `FLAG_SECURE`로 최근 앱 화면과 스크린샷에서 내용을 숨기며, 백그라운드로 나갔다가 돌아오면 자동으로 다시 잠깁니다.
- 5가지 색상 테마(모던 인디고 기본, 포레스트 에메랄드, 웜 차콜, 오션 틸, 플럼 바이올렛) 중 하나를 고를 수 있으며, 선택하는 즉시 앱 전체에 적용됩니다.
- 화면 모드는 시스템, 라이트, 다크(AMOLED 블랙) 중에서 선택할 수 있습니다.
- 월별 예산과 수입·지출 분류를 직접 관리합니다.

## 설치 방법

일반 사용자는 빌드 환경 없이 배포된 APK를 내려받아 바로 설치할 수 있습니다.

1. **다운로드**: [GitHub Releases](https://github.com/bodyMist/OpenBudgetBook/releases) 페이지에서 최신 버전의 `OpenBudgetBook-vX.Y.Z.apk` 파일을 내려받습니다.
2. **설치 허용**: 파일을 열면 나타나는 안내에 따라 해당 브라우저 또는 파일 관리자 앱에 **출처를 알 수 없는 앱 설치**를 허용합니다.
3. **설치 및 실행**: 설치를 마치면 앱을 실행합니다. 처음 실행할 때 별도의 가입 절차는 없습니다.

> **무결성 확인(선택)**: 릴리즈에는 `SHA256SUMS.txt`가 함께 첨부됩니다. 내려받은 APK의 해시를 계산해 이 파일의 값과 비교하면(`sha256sum OpenBudgetBook-vX.Y.Z.apk`, macOS는 `shasum -a 256`) 파일이 변조되지 않았는지 확인할 수 있습니다.

## 사용 가이드

### 결제 알림 자동 입력 켜기
1. 앱의 **설정** 탭에서 알림 자동 입력 항목을 선택합니다.
2. 안내에 따라 시스템의 **알림 접근 권한** 화면으로 이동해 오픈가계부를 허용합니다.
3. 결제 알림이 오면 등록 대기함에 쌓이며, 설정에서 자동 등록을 켜면 확인 없이 바로 저장됩니다.

### 기존 가계부 데이터 가져오기
1. 기존 가계부 내역을 엑셀(`.xlsx`), CSV(`.csv`), TSV(`.tsv`) 또는 구분자로 열을 나눈 텍스트 파일(`.txt`)로 저장합니다. 첫 행에 `날짜`, `자산`, `금액`, `수입/지출` 열 이름을 넣습니다. `분류`, `소분류`, `내용`, `메모` 열도 함께 가져올 수 있습니다.
2. 파일을 기기로 옮긴 뒤 오픈가계부에서 **설정 → 엑셀·CSV 데이터 가져오기**를 눌러 파일을 선택합니다.
3. 미리보기에서 건수와 내용을 확인하고 가져오기를 실행합니다. 같은 파일을 다시 가져와도 중복 거래는 건너뜁니다.

## 지원 버전 및 호환 기기

### 지원 Android 버전 범위

- **최소 지원**: Android 8.0 Oreo (API 26)
- **타깃 / 최신 대응**: Android 16 (API 36), `compileSdk 37`로 Android 17 SDK 빌드까지 지원합니다.
- 따라서 **Android 8.0 (API 26) ~ Android 16/17 (API 36~37)** 전 구간을 공식 지원합니다.

### 버전별 대표 호환 기기

아래 기기는 어디까지나 대표 예시이며, 각 구간의 OS 버전을 탑재한 기기라면 제조사와 모델에 관계없이 사용할 수 있습니다.

| 구분 | Android / API | 대표 호환 기기 |
| --- | --- | --- |
| 최신 환경 | Android 15 ~ 16 / API 35~36 | Samsung Galaxy S24 / S23 시리즈, Galaxy Z Fold6 / Z Flip6, Galaxy A55 / A35, Google Pixel 8 / 9 시리즈 |
| 안정 지원 (최근 기기) | Android 12 ~ 14 / API 31~34 | Samsung Galaxy S22 / S21 / S20 시리즈, Galaxy Note 20, Galaxy Z Fold3~5 / Z Flip3~5, Galaxy A53 / A54 / A34, Google Pixel 6 / 7 시리즈 |
| 최소 지원 (구형 기기) | Android 8.0 ~ 11 / API 26~30 | Samsung Galaxy S10 / S9 / S8 시리즈, Galaxy Note 10 / 9 / 8, 기타 Android 8.0(Oreo) 이상을 탑재한 안드로이드 스마트폰 |

### 최신 안드로이드 대응 사항

- **Edge-to-Edge**: 시스템 바 영역까지 화면을 확장하고 인셋을 처리합니다. Android 15 이상에서 기본으로 적용되는 동작에 맞춰 설계했습니다.
- **예측형 뒤로 가기**: 매니페스트에 `enableOnBackInvokedCallback="true"`를 지정했습니다.
- **16KB 페이지 정렬**: 앱이 직접 포함하는 네이티브 라이브러리가 없어 별도 정렬 작업 없이 16KB 페이지 크기 기기와 호환됩니다.
- **생체인증**: 지문·얼굴 인증(`BiometricPrompt`)은 생체 센서를 지원하는 기기에서 동작하며, 지원하지 않는 기기에서도 4자리 PIN 잠금을 사용할 수 있습니다.
- **검증 기준**: 최종 검증은 에뮬레이터(API 37)와 Android 15 Robolectric 테스트로 수행했습니다. 표준 AndroidX API만 사용하므로 제조사와 관계없이 동일하게 동작하도록 설계했습니다.

## 직접 빌드하기 (개발자용)

소스에서 직접 빌드하려는 개발자를 위한 안내입니다.

### 사전 준비
- JDK 17
- Android SDK (compileSdk 37 플랫폼, build-tools 36.0.0)
- 프로젝트 루트의 `local.properties`에 SDK 경로를 지정합니다.

```properties
sdk.dir=/Users/<사용자>/Library/Android/sdk
```

### 내려받기, 빌드, 테스트

```sh
git clone https://github.com/bodyMist/OpenBudgetBook.git
cd OpenBudgetBook
./gradlew assembleDebug testDebugUnitTest lintDebug
```

JDK 17이 기본 JDK가 아니라면 `JAVA_HOME`을 지정해 실행합니다.

```sh
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-17.jdk/Contents/Home ./gradlew assembleDebug testDebugUnitTest lintDebug
```

디버그 APK는 `app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다.

### 기기에 설치하기
1. 기기에서 개발자 옵션과 USB 디버깅을 켭니다.
2. USB로 연결한 뒤 `adb devices`로 기기가 인식되는지 확인합니다.
3. 다음 명령어로 설치합니다.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 릴리즈 배포 (GitHub Actions)

`main` 브랜치에서 버전 태그를 만들어 푸시하면 `.github/workflows/release.yml` 워크플로우가 실행됩니다. 이 워크플로우는 단위 테스트를 수행하고 R8로 최적화한 릴리즈 APK와 AAB를 빌드하고 각각 서명을 검증한 뒤, `OpenBudgetBook-<태그>.apk`, `OpenBudgetBook-<태그>.aab` 및 두 파일의 SHA-256 해시가 기록된 `SHA256SUMS.txt`를 GitHub Releases에 첨부합니다.

서명된 릴리즈 APK·AAB를 배포하려면 저장소의 **Settings > Secrets and variables > Actions**에 다음 4개의 Secret을 먼저 등록해야 합니다. 하나라도 비어 있으면 태그 빌드는 오류 메시지와 함께 중단됩니다.

| Secret | 설명 |
| --- | --- |
| `KEYSTORE_BASE64` | 릴리즈 키스토어(`.jks`) 파일을 Base64로 인코딩한 값 (macOS: `base64 -i openbudgetbook-release.jks`) |
| `KEYSTORE_PASSWORD` | 키스토어 비밀번호 |
| `KEY_ALIAS` | 서명 키의 별칭 (예: `openbudgetbook`) |
| `KEY_PASSWORD` | 서명 키의 비밀번호 |

로컬에서 서명된 릴리즈 APK·AAB를 빌드할 때는 프로젝트 루트에 `keystore.properties`(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)를 만들거나 `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` 환경 변수를 지정한 뒤 `./gradlew assembleRelease bundleRelease`를 실행합니다. 키스토어와 `keystore.properties`는 `.gitignore`에 등록되어 있으므로 절대 커밋하지 마세요.

```sh
git tag v0.1.0
git push origin v0.1.0
```

Actions 탭에서 `workflow_dispatch`로 수동 실행하면 릴리즈를 만들지 않고 APK, AAB, `SHA256SUMS.txt`를 워크플로우 아티팩트로 내려받을 수 있습니다. APK는 직접 설치용이며 AAB는 스토어 제출용입니다.

## 기술 스택 및 프로젝트 구조

### 기술 스택

| 구분 | 버전 |
| --- | --- |
| Gradle (wrapper) | 9.6.0 |
| Android Gradle Plugin (내장 Kotlin 사용) | 9.5.3 |
| Kotlin / Compose 컴파일러 / Serialization 플러그인 | 2.4.21 |
| KSP | 2.3.16 |
| Compose BOM | 2026.09.00 (Material 3 1.4.0) |
| Navigation Compose | 2.10.2 |
| Room | 2.8.5 |
| DataStore Preferences | 1.3.0 |
| Biometric | 1.4.0 |
| Lifecycle | 2.11.1 |
| Coroutines / kotlinx.serialization | 1.11.0 / 1.13.0 |
| 테스트 | JUnit 4.13.2, Robolectric 4.18, coroutines-test |
| compileSdk / targetSdk / minSdk | 37 / 36 / 26 (build-tools 36.0.0) |
| JDK | 17 |

> Compose BOM 2026.11 이상(Compose 1.13)은 compileSdk 37.1이 필요하므로, 해당 플랫폼을 설치하기 전까지는 2026.09.00을 유지합니다.

### 프로젝트 구조

```
app/src/main/java/com/bodymist/openbudgetbook/
├── MainActivity.kt, OpenBudgetBookApp.kt, AppContainer.kt
├── data/
│   ├── db/            Room 엔티티, DAO, BudgetDatabase
│   ├── preferences/   DataStore 기반 SettingsRepository
│   ├── seed/          기본 그룹, 자산, 분류 시드
│   ├── repository/    BudgetRepository, AccountBalanceCalculator
│   └── backup/        JSON 백업, CSV 내보내기, 스프레드시트 가져오기
├── notification/      알림 수신 서비스, 한국 결제 알림 파서
├── feature/
│   ├── ledger/        가계부 (일일, 달력, 월별, 합계, 검색, 거래 편집)
│   ├── stats/         도넛 차트, 추이 차트, 분류 상세
│   ├── assets/        자산 목록, 상세, 편집, 잔액 보정
│   └── settings/      설정, 예산, 분류, 등록 대기함, 백업, 앱 잠금(security)
└── ui/
    ├── theme/         OpenBudgetBookTheme, 수입·지출·이체 색상
    ├── common/        포맷터, 아이콘 매퍼, LocalAppContainer
    └── navigation/    하단 탭 4개와 NavHost
```

### 아키텍처 요약
- **수동 의존성 주입**: `OpenBudgetBookApp.container`(`AppContainer`)가 `budgetRepository`, `settingsRepository`, `database`, `databaseSeeder`, `applicationScope`를 제공합니다. Compose 화면은 `LocalAppContainer`를 통해, 서비스는 `context.appContainer`를 통해 접근합니다.
- **복식부기 규칙**: 금액은 `Long` 타입의 원화(KRW)이며, 거래 유형은 `INCOME`, `EXPENSE`, `TRANSFER`입니다. 수입은 자산이 늘고, 지출은 자산이 줄며(신용카드의 음수 잔액은 카드 빚을 뜻합니다), 이체는 출금 자산이 줄고 입금 자산이 늘어납니다. 잔액이 양수이면 자산, 음수이면 부채로 보며 `netWorth = totalAssets - totalLiabilities`로 계산합니다.
- **화면 구성**: 하단 탭은 각 탭의 홈 화면에서만 표시되고, 하위 화면은 전체 화면으로 열립니다.

## 테스트 현황

JUnit 4와 Robolectric 기반으로 데이터 처리, 화면 동작 및 오프라인 권한 정책을 검증합니다.

| 영역 | 검증 내용 |
| --- | --- |
| 데이터 | 저장소 CRUD, 잔액 계산, 설정 저장, JSON 백업·복원 |
| 가져오기 | 스프레드시트 파일 파싱, 이체 중복 방지, 인코딩 감지 |
| 알림 | 카드사·은행·간편결제 알림 파싱 |
| 가계부 | 계산기 수식 평가, 달력 격자 |
| 통계, 자산 | 차트 수치 계산, 잔액 보정 |
| 보안, 공통 | PIN 해시, 금액·날짜 포맷, 탭 내비게이션 |
| 앱 정보, 배포 | 외부 문서 열기와 브라우저 부재 처리, 불필요한 권한·자동 백업 방지 |

```sh
./gradlew testDebugUnitTest
```

## 참고 및 기여

- 버그 제보와 기능 제안, 풀 리퀘스트는 [GitHub Issues](https://github.com/bodyMist/OpenBudgetBook/issues)에서 환영합니다.
- 광고, 분석 도구, 네트워크 추적을 사용하지 않습니다. 앱은 인터넷 권한 없이 동작합니다.
- 이 프로젝트는 [MIT License](LICENSE)로 배포됩니다. 라이선스 전문은 [LICENSE](LICENSE) 파일에서 확인할 수 있습니다.
- 개인정보 및 권한 사용 안내는 [개인정보처리방침](PRIVACY.md)을 확인해 주세요. 앱 정보에서도 오프라인 요약을 읽을 수 있습니다.
