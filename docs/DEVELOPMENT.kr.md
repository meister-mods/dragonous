# Dragonous 개발 가이드

[Dragonous](../README.kr.md) · [English](DEVELOPMENT.md) | 한국어

## 빌드와 실행

Minecraft 1.20.1, Forge 47.4.10, JDK 17을 사용합니다. 저장소 루트에서 Gradle Wrapper로 다음 명령을 실행하세요. Windows에서는 `.\gradlew.bat`을 사용합니다.

| 명령 | 용도 |
| --- | --- |
| `./gradlew build` | `build/libs/`에 배포용 JAR 생성 |
| `./gradlew runClient` | Dragonous를 로드한 개발용 클라이언트 실행 |
| `./gradlew runServer` | 개발용 전용 서버 실행 |
| `./gradlew runGameTestServer` | Forge 전용 서버에서 AI·전투·번식·사건·마법·월드 생성·멀티플레이 상태 검증 |

개발 환경에는 기본으로 Just Enough Items(JEI) 15.20.0.129가 포함됩니다. JEI 없이 클라이언트를 실행하려면 `./gradlew runClient -PenableJei=false`를 사용하세요. 전용 서버도 `runGameTestServer`에 같은 옵션을 붙여 검증할 수 있습니다.

`master` 브랜치에 푸시하면 GitHub Actions에서 모드를 빌드하고 JEI 설치 환경과 미설치 환경에서 각각 Forge GameTest를 실행합니다. 성공한 실행의 `dragonous-mod` 아티팩트에서 설치용 JAR을 받을 수 있습니다.

Java 소스를 수정한 뒤에는 JDK 21의 `java`로 저장소의 포매터를 실행합니다. 빌드와 게임 실행에는 JDK 17을 사용합니다.

```sh
rg --files src -g '*.java' -0 | xargs -0 java -jar .agent/google-java-format-1.37.0-all-deps.jar --replace
```

## 아이템 텍스처

아이템을 추가할 때는 용도에 맞는 텍스처를 바닐라와 같은 프레임당 16×16픽셀로 제작합니다. PNG를 `assets/dragonous/textures/item/`에 넣고 `assets/dragonous/models/item/`의 해당 아이템 모델에 연결합니다.

JEI 설명 페이지를 추가하려면 두 언어 파일에 `item.dragonous.<아이템_ID>.jei` 키로 설명을 작성하세요. 바닐라 조합법은 JEI가 레시피 데이터에서 읽습니다.

## 드래곤 호감도 보상

미션을 완료하거나 우호 행동이 성공했을 때 논리 서버의 메인 스레드에서 해당 플레이어의 점수를 한 번 조정합니다. 보상은 양수로 전달합니다. 반환값은 −100부터 +100까지의 범위로 제한된 최종 점수입니다.

```java
DragonReputation.get(server).adjust(player.getUUID(), reward);
```

`io.github.meistermods.dragonous.reputation.DragonReputation`을 import합니다. 서버는 오버월드의 저장 데이터에 UUID별로 점수를 기록합니다. 어느 차원에서 호출해도 같은 플레이어의 점수를 갱신합니다.

드래곤 AI는 추격 중에 플레이어별 현재 점수를 확인하고, 피격 직후에는 감점 후 점수로 반격 여부를 결정합니다. 점수대별 반응은 [플레이 가이드](GAMEPLAY.kr.md)에 정리되어 있습니다.

## 개체 신뢰와 성격

우호 행동은 서버의 드래곤 상호작용 경로에서 처리합니다. 드래곤 엔티티의 `Bonds` NBT는 플레이어 UUID별 신뢰와 다음 교감 가능 월드 틱을 저장합니다. 야생에서 생성된 개체의 기본 성격은 UUID에서 결정됩니다. 도감의 신뢰 슬롯은 열람자 UUID로 채웁니다. 먹이 목록은 아이템 태그 `dragonous:dragon_offerings`로 확장할 수 있습니다.

알의 `Parents`에는 두 부모의 UUID·외형·여섯 성향·아홉 전투 유전 점수가 저장됩니다. 새끼는 상속한 성향을 `Temperament`에, 전투 점수를 `CombatTraits`에, 친가 둥지와 부모 UUID를 `BirthFamily`에 기록합니다. 양쪽 점수는 `DragonInheritance`의 같은 범위 계산을 사용합니다. 이전 부모 기록에 전투 점수가 없으면 해당 부모의 UUID에서 기본값을 복원합니다. 부모 기록이 없는 이전 알과 크리에이티브 기본 알은 껍데기와 무늬 색을 사용합니다.

설치된 알은 서버의 블록 엔티티가 알별 `IncubationSeconds`를 갱신하고 1,200초에 부화 처리를 호출합니다. 아이템과 블록은 동일한 알 데이터를 저장합니다. 드래곤은 현재 단계의 성장 진행도를 `StageTicks`에 기록하며 24,000·72,000·120,000·168,000에 차례로 성장합니다. 포만도 7 이상은 매 틱, 1~6은 두 틱마다 1씩 증가합니다. 교감 번식은 자연 산란과 같은 둥지·혈통·개체 수 처리를 거치며, 성공하면 양쪽 부모의 바닐라 번식 대기시간을 48,000틱으로 설정합니다.

`DragonLineage`는 오버월드의 `dragonous_lineage`에 부모·자손과 육종 심사 기록을 저장합니다. 외형 상속과 자연 부화 변이의 난수 시드는 알의 UUID에서 구합니다. `NestRecovery`는 `dragonous_nest_eggs`의 도난 사건마다 회수자 한 명과 기한을 저장합니다. 가족의 회수 AI가 직접 확인해야 반환이 완료됩니다. 위탁 알에는 보호자를 따로 기록합니다.

`DragonMolt`는 미수거 탈피물을 개체별로 저장합니다. 성체와 고룡은 `DragonLegacy`의 `ElderTicks`에 포만도 7 이상으로 활동한 시간을 누적합니다. 단계별 기준은 720,000틱과 1,440,000틱입니다. 6·7단계는 성체 모델을 확대합니다. 번식 기준은 `ADULT_STAGE`, 단계 상한은 `LEGENDARY_STAGE`를 사용하세요.

네 종 모두 지시자 UUID를 `CompanionPlayer`, 명령을 `CompanionOrder`에 저장합니다. 대기 위치는 `CompanionPost`, 대기·귀환의 차원은 `CompanionDimension`에 기록합니다. 이전 호위 데이터는 방어 명령으로 읽습니다. 나팔의 선택은 그 아이템 스택의 `Order`에 저장합니다. 둥지 이전 시 서버는 현재 도난 원한을 개체 기억에 보존한 다음 `Nest`를 갱신합니다.

생존 장비는 바닐라 제작대·조합책 레시피를 사용하며 JEI가 자동으로 표시합니다. 세 가죽을 묶는 아이템 태그는 `dragonous:dragon_hides`입니다. 용골 도구 등급은 Forge 등급 순서에서 철 다음, 다이아몬드 이전에 등록합니다.

## 드래곤 전투

종별 기준값과 성장 단계 배율은 `DragonCombatStats`에서 관리합니다. 서버에서 `DragonAnimal.setGrowthStage`에 1~7을 전달하면 남은 체력의 비율을 보존하면서 단계를 변경합니다. 등록된 능력치는 이 개체를 보고 있는 클라이언트에도 동기화됩니다. 모든 브레스의 직접 피해는 `dragonous:magic_damage`를 읽으며, 받는 마법 피해의 분류는 `dragonous:is_magic` 피해 유형 태그를 사용합니다. [전투 기준표](DRAGON_COMBAT.kr.md)

## 산촌 주민

`HamletResident`는 기본 `Villager`를 상속합니다. 주민별 평판을 보상할 때는 서버에서 `level.onReputationEvent(ReputationEventType.TRADE, player, resident)`처럼 바닐라 평판 이벤트를 사용합니다. 가중치와 시간 경과에 따른 감소, 저장은 주민의 소문 데이터가 처리합니다. 수첩은 바닐라 메뉴 데이터 슬롯을 통해 열람자의 총점과 다섯 항목의 기여도를 전송합니다.

`HamletOccupation`은 집의 생성 마커를 거래·복식·의뢰에 연결합니다. 서버는 플레이어별 진행 직업, 와이번 처치 기록, 직업별 재수락 시각을 Forge의 사망 후 유지되는 플레이어 NBT 안에 `dragonous:commissions`로 저장합니다. 수첩은 바닐라 메뉴 버튼으로 요청을 보내고 열람자의 진척도만 동기화합니다.

`ResidentRelations`는 다른 문화권 주민이 사건을 직접 목격했는지 판정합니다. `VillagerGossipMixin`은 언어가 통하는 주민끼리 소문을 교환하게 하고, 타 문화권의 살해 목격에도 상해와 같은 시야 판정을 적용합니다. Forge나 Minecraft 버전을 바꿀 때는 새 매핑으로 양방향 소문·목격 GameTest를 실행하세요.

## 마을 사건과 마법, 유적

- `HamletLedger`는 차원별 `dragonous_hamlets`에 구조물 중심 좌표를 키로 마을을 저장합니다. `tools/build_hamlet_templates.py`의 생성 마커에는 직업과 가구별 현관 좌표가 들어갑니다. `HamletConflicts`가 서버에서 피해·사망·목격·해결을 처리합니다. 대상 UUID로 진행 중인 사건을 찾고 한 번만 종결한 뒤 보상하세요. 보호는 연속 관찰이 필요해 서버 재시작 시 진행 시간이 초기화됩니다.
- `HamletBoard`와 `DragonBookMenu`는 서버에서 요청을 검증합니다. `MenuNumbers`는 좌표와 표시용 번호를 16비트씩 나누어 동기화합니다. 서버에서는 항상 전체 UUID를 대조하세요. 수색과 관계 판정은 로드된 개체만 조회합니다.
- `DragonFocus`는 스택에 `Charge`, `School`, `Source`, `Awakened`를 저장합니다. 시전할 때 `DragonSpells`가 대상과 권한을 확인합니다. `DragonProgress`가 행동한 플레이어에게 `data/dragonous/advancements/wilds`의 달성 조건을 부여합니다.
- `WildsChunkGenerator`가 산촌과 고대 유적을 드래곤 야생에 한정합니다. 구조물 생성을 켜고 새 청크에서 확인하세요. 조작·보상·유적 위치 찾기는 [공존과 마법](WILDS.kr.md)을 참고하세요.

## 야생 지역과 정착지

- `FrontierSource`가 야생의 생물군계 선택을 담당합니다. `dimension/dragon_wilds.json`의 지역 순서를 `Frontier`와 맞추고 샘플링 전에 `WildsChunkGenerator.createState`에서 시드를 연결합니다. `FrontierTerrain`은 현재 청크에만 기록합니다. 지형을 바꾼 뒤에는 새로 생성한 땅에서 확인하세요.
- 차원마다 `dragonous_surveys`에 UUID별 표식과 탐사 기록, `dragonous_chronicle`에 공용 사건, `dragonous_ecology`에 개체군을 저장합니다. 개인 목적지는 `Survey`에, 구역 단위 사건은 `Chronicle`에 둡니다. 메뉴 입력은 서버가 보낸 목록과 열람자를 기준으로 검증합니다.
- `DragonLife`는 로드된 개체를 담당합니다. 개체군은 드래곤 UUID 하나를 둥지 구역 하나에 배정합니다. 청크 언로드와 사망·제거·차원 이동을 구별하세요. 먹이는 200틱마다 최대 8개 구역씩 청크를 불러오지 않고 갱신합니다.
- `Sanctuary`에 설치자, 마력, 보급품을 저장합니다. `DragonWork`가 도착 시 개체와 설치자, 시설을 다시 확인합니다. `DragonCargo`는 가방 장착자와 화물을 개체에 저장합니다. 블록을 변경하기 전에 생존 모드 권한과 Forge 이벤트를 확인합니다.
- 마을 단계와 교역로, 플레이어별 출발지는 `dragonous_hamlets`에 저장합니다. `TradeRoutes`가 양방향에서 같은 길을 참조합니다. `TownPlan`은 부지를 검사하고 취소 시 기존 블록을 복원합니다. 거래와 정착지 건설은 플레이어 UUID 둘로 서버 재시작까지 확인하세요. 조작법은 [탐험과 정착](FRONTIER.kr.md)에 있습니다.
