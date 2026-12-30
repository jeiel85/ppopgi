<img src="docs/icon.webp" width="112" align="right" alt="인형 뽑기 아이콘">

# 인형 뽑기 — 오락실 뽑기 게임

밤이 된 오락실의 뽑기 기계에서 못생긴 펠트 인형을 한 움큼씩 뽑아 올리는 게임입니다. 판마다 목표가 오르고, 판 사이에 기계를 뜯어고치며, 세 판마다 심술궂은 주인이 기계에 손을 댑니다.

**[소개 페이지](https://jeiel85.github.io/ppopgi/)** · [Play 비공개 테스트 참여](https://play.google.com/apps/testing/com.jeiel85.ppopgi)([테스터 그룹](https://groups.google.com/g/sitdory-tester) 가입 후) · [개인정보처리방침](https://jeiel85.github.io/ppopgi/privacy.html)

| 영어 이름 | 장르 | 기기 | 기술 | 상태 |
|---|---|---|---|---|
| Claw Machine | 오락실 뽑기 게임 | Android 8.0 이상 | Kotlin · libGDX | Google Play 비공개 테스트 |

- 패키지: `com.jeiel85.ppopgi` (디버그는 `.debug`). Google Play 비공개 테스트에 올립니다([docs/PLAY_RELEASE.md](docs/PLAY_RELEASE.md)). GitHub에는 소스만 있고 APK는 내지 않습니다.
- 0.2.1까지는 오른쪽으로만 가는 집게를 때맞춰 떼는 게임이었습니다. 0.3.0에서 규칙·그림·소리·엔진을 모두 새로 만들었습니다([docs/DECISIONS.md](docs/DECISIONS.md)).

![화면](docs/screens.jpg)

## 놀이

- **누른 채 움직이고, 떼면 그 자리로 가서 내려갑니다.** 톡 눌러도 됩니다. 집게는 줄에 매달려 흔들립니다. 인형은 서로 밀고 구르고 쌓입니다.
- **여럿을 한꺼번에**: 뽑은 인형의 값을 더하고, 마릿수만큼 곱합니다. 같은 인형이 섞이면 곱하기가 더 붙습니다.
- **무거우면 놓칩니다.** 집게는 들고 가는 동안 지칩니다. 왼쪽을 눌러 서두르면 덜 지치지만, 흔들려서 놓칠 수 있습니다.
- **한 판은 다섯 번**입니다. 목표를 넘기면 표를 받고, 남긴 뽑기도 표가 됩니다. 못 넘기면 끝나며, 광고를 보고(광고를 없앤 사람은 바로) 한 번 세 번 더 뽑을 수 있습니다.
- **부품 20가지**: 표로 사서 여섯 칸에 답니다. 집게를 바꾸는 것(크기, 힘, 자석…)과 셈을 바꾸는 것(같은 인형, 작은 인형, 마지막 뽑기…)이 있습니다.
- 단 부품은 가게에서 떼어 표를 조금 돌려받고, 그 칸에 다른 것을 달 수 있습니다.
- **심술 판**: 세 판마다 인형이 무거워지거나, 집게가 작아지거나, 바람이 붑니다.
- **정비**에서 동전으로 영구 강화 5종을 사고, **인형 도감**에 16가지(와 금 인형)를 모읍니다.
- **과제** 30개가 셋씩 걸립니다. 놀던 중에 끝내면 바로 보상을 받고, 새 과제는 그 판이 끝난 뒤에 옵니다.

## 구조

규칙과 화면을 나눈 두 층입니다. 화면은 규칙(`Run`)이 내놓는 사건(`Event`)만 듣고 그림·소리·진동으로 바꿉니다. 규칙은 화면 없이 시험하고, 봇이 화면 없이 수백 판을 할 수 있습니다. 안드로이드에 관한 것은 `Host`·`Trade` 인터페이스 너머에 있어, 같은 게임이 PC 창에서도 그대로 돌고 그 창에서 화면을 찍습니다.

| 모듈 / 꾸러미 | 책임 |
| --- | --- |
| `game` `core/Rules.kt` | 균형을 정하는 숫자, 인형·부품·심술의 목록 |
| `game` `core/Pile.kt` | 유리 상자 안의 물리: 인형끼리 밀고, 벽과 집게 손가락에 눌리기 |
| `game` `core/Run.kt` | 한 판: 집게와 줄, 힘과 지침, 뽑은 것 세기, 부품 사기, 다음 판 |
| `game` `core/Save.kt`, `Breaks.kt` | 판 사이에 남는 것(기록·강화·도감) / 전면 광고 간격 |
| `game` `core/Goals.kt` | 과제 목록과 세는 법, 놀이를 지켜보며 세기(`Watch`) |
| `game` `core/Bots.kt` | 솜씨가 다른 손 셋으로 균형 재기 |
| `game` `view/Game.kt` | 어느 화면이 떠 있는지와 그 단추들, 저장 |
| `game` `view/Booth.kt`, `Bits.kt` | 기계의 모습과 손맛(멈춤·느림·흔들림, 셈하는 쟁반, 주인), 털실 부스러기와 종잇조각과 글자 |
| `game` `view/Tasks.kt` | 과제 줄과, 끝냈을 때 내려오는 알림 |
| `game` `view/Ui.kt`, `Kit.kt`, `Ears.kt`, `Words.kt` | 단추와 판 / 그림·글자·도형 / 소리와 음악 / 이름과 설명 |
| `app` | 안드로이드 껍데기, 광고(`shop/Ads.kt`)와 결제(`shop/Shop.kt`) |
| `desktop` | PC 창, 스스로 노는 모습과 모든 화면을 찍는 도구 |

저장(`arcade` SharedPreferences)은 `save`(`2;최고 점수;가장 멀리 간 판;끝낸 수;동전;강화…;뽑은 인형…;금 인형…`), `run`(하던 판), `goals`(`1;끝냈는지…;걸린 셋;얼마나 했는지`), `sound`, `music`, `feel`입니다. 광고를 없앴는지는 전부터 쓰던 `play`의 `noads`에 그대로 있습니다. 0.2.1까지 모은 인형은 종류가 달라 이어 쓰지 않습니다.

## 만들고 확인하기

```powershell
.\gradlew.bat :game:test                       # 규칙과 저장, 솜씨 순서(아무 데나 < 조금 봄 < 잘 봄)
.\gradlew.bat :desktop:play                    # PC 창에서 해 보기
.\gradlew.bat :app:assembleDebug
```

- `tools/film.sh <seed> <부터> <까지> <간격> [판]`, `tools/film.sh pages`: 창 없이 찍어 `build/film/sheet.jpg`로 모읍니다. 먼저 `:desktop:path`를 빌드합니다.
- `.\gradlew.bat :desktop:play --args="monkey <seed> <분>"`: 창 없이 아무 단추나 누르고 아무 데나 끌며 그만큼 논 뒤, 멈추거나 없는 소리를 찾거나 누를 것이 없어지면 마지막에 한 일과 함께 오류로 끝납니다.
- `tools/play.py`: 에뮬레이터에서 처음부터 끝까지 눌러 봅니다. GitHub Actions `check`가 디버그판과 배포판을 나눠 돌립니다.
- 그림: `art/STYLE.md`가 기준이고 `art/new/`가 원본입니다(이미지 생성 도구로 그림). `tools/art.py`가 오려 `assets/gfx`에 넣고, `tools/felt.py`가 단추·판의 펠트와 제목 글자를 만듭니다.
- 소리: `tools/sound.py`가 전부 합성합니다(녹음이나 외부 음원 없음).
- 글꼴: Black Han Sans, Pretendard의 일부(SIL OFL 1.1, `assets/fonts/OFL-*.txt`).

광고는 Google의 시험용 ID라 수익이 없고, `remove_ads` 상품은 아직 등록하지 않았습니다. 진짜로 켜기 전에 할 일은 [BACKLOG.md](BACKLOG.md)에 있습니다.
