# Dragonous 개발 가이드

[Dragonous](../README.kr.md) · [English](DEVELOPMENT.md) | 한국어

## 빌드와 실행

Minecraft 1.20.1, Forge 47.4.10, JDK 17을 사용합니다. 저장소 루트에서 Gradle Wrapper로 다음 명령을 실행하세요. Windows에서는 `.\gradlew.bat`을 사용합니다.

| 명령 | 용도 |
| --- | --- |
| `./gradlew build` | `build/libs/`에 배포용 JAR 생성 |
| `./gradlew runClient` | Dragonous를 로드한 개발용 클라이언트 실행 |
| `./gradlew runServer` | 개발용 전용 서버 실행 |
| `./gradlew runGameTestServer` | Forge 전용 서버에서 멀티플레이 호감도 회귀 테스트 실행 |

## 드래곤 호감도 보상

미션을 완료하거나 우호 행동이 성공했을 때 논리 서버의 메인 스레드에서 해당 플레이어의 점수를 한 번 조정합니다. 보상은 양수로 전달합니다. 반환값은 −100부터 +100까지의 범위로 제한된 최종 점수입니다.

```java
DragonReputation.get(server).adjust(player.getUUID(), reward);
```

`io.github.meistermods.dragonous.reputation.DragonReputation`을 import합니다. 서버는 오버월드의 저장 데이터에 UUID별로 점수를 기록합니다. 어느 차원에서 호출해도 같은 플레이어의 점수를 갱신합니다.

## 호감도에 따른 행동 검증

드래곤의 공격 대상 선택이나 점수 처리 방식을 바꾸면 `./gradlew runGameTestServer`를 실행합니다. 한 드래곤 곁에 두 플레이어를 두고 −50, −30, +30, +50 각각의 경계값을 확인합니다. 추격 도중 점수도 바꿔서 둥지 반경 40블록의 적용 여부와 +50에서의 공격 중단을 확인합니다.

드래곤이 공격을 받고 살아남으면 서버가 공격자의 점수를 먼저 깎고 반격 여부를 결정합니다. 이 순서를 검증할 때는 +52 → +50과 +50 → +48을 각각 확인합니다. 점수대별 예상 반응은 [플레이 가이드](GAMEPLAY.kr.md)에 정리되어 있습니다.
