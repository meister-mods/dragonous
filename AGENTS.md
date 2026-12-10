# Java 소스 포맷

매 작업을 마칠 때 저장소 루트에서 제공된 Google Java Format으로 전체 Java 소스를 정리하고 결과를 검사한다. 포매터 명령은 JDK 21의 `java`로 실행한다.

```sh
find src -type f -name '*.java' -exec java -jar .agent/google-java-format-1.37.0-all-deps.jar --replace {} +
find src -type f -name '*.java' -exec java -jar .agent/google-java-format-1.37.0-all-deps.jar --dry-run --set-exit-if-changed {} +
```
