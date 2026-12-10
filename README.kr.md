# Dragonous

[English](README.md) | 한국어

드래곤과 마법을 주제로 한 Minecraft 1.20.1용 Forge 모드입니다.

## 동물 소환

네 종 모두 온순하며 자연 스폰되지 않습니다. 치트를 허용한 월드에서 다음 명령으로 소환할 수 있습니다.

| 동물 | 소환 명령 | 이동 방식 |
| --- | --- | --- |
| 드래곤 | `/summon dragonous:dragon` | 네 발로 걷기 |
| 드레이크 | `/summon dragonous:drake` | 네 발로 걷기 |
| 하늘드래곤 | `/summon dragonous:sky_dragon` | 공중에 떠서 날아다니기 |
| 와이번 | `/summon dragonous:wyvern` | 뒷다리로 걷기 |

기본 모델은 5단계 성체입니다. 어린 모델의 움직임을 보려면 `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:1}`처럼 단계를 지정하세요. 각 개체는 소환할 때 지정한 1~5단계를 유지합니다.

## 동물 색칠하기

주로 쓰는 손을 비운 채 웅크리고 동물을 우클릭하세요. **팔레트** 탭의 왼쪽에서 부위 하나를 고르고 오른쪽에서 그 부위의 색 조합을 고릅니다. 한 개체에 부위별 팔레트 다섯 개와 무늬 하나를 지정할 수 있습니다.

![몸통, 날개막, 등 바탕, 등 무늬, 뿔에 팔레트를 따로 적용한 드래곤 꾸미기 화면](docs/images/paint-ko.png)

| 팔레트 칸 | 적용 부위 |
| --- | --- |
| 몸통 | 몸의 바탕색, 배와 다리 |
| 날개막 | 날개막. 날개가 없는 드레이크는 옆구리 등갑 |
| 등 1 · 바탕 | 등의 주된 비늘과 등갑 |
| 등 2 · 무늬 | 등 위에 들어가는 무늬와 강조 비늘 |
| 뿔 | 뿔, 발톱, 볏 끝 |

각 칸에는 바다·호박·잿불·비취·자수정 중 원하는 색 조합을 넣습니다. **무늬** 탭에서는 고등어 줄무늬, 재규어 반점, 갈라진 금, 고사리 잎맥, 마름모, 모자이크 중 하나를 고릅니다. 무늬를 바꿔도 다섯 색 조합은 유지됩니다. 미리보기를 드래그해 날개와 등을 살펴본 뒤 **적용**을 누르면 저장됩니다. 네 종의 모든 성장 단계에서 재료 없이 꾸밀 수 있습니다.

예를 들어 `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2,Palettes:{body:"tide",wing:"amethyst",back_primary:"amber",back_secondary:"ember",horn:"jade"},Pattern:"jaguar"}`로 보랏빛 날개, 호박색 등 바탕, 잿불색 재규어 무늬, 비취색 뿔을 가진 어린 와이번을 소환할 수 있습니다.

## 개발 환경

JDK 17과 Forge 47.4.10을 사용합니다. 프로젝트 루트에서 Gradle Wrapper로 빌드하거나 개발 환경을 실행할 수 있습니다.

| 명령 | 용도 |
| --- | --- |
| `./gradlew build` | 배포용 모드 JAR을 `build/libs/`에 생성 |
| `./gradlew runClient` | Dragonous를 로드한 개발용 클라이언트 실행 |
| `./gradlew runServer` | 개발용 전용 서버 실행 |

Windows에서는 `./gradlew` 대신 `.\gradlew.bat`을 사용합니다.
