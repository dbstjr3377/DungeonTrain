# 기획·QA 현황

이 파일은 기획·QA 세션만 고친다. 푸시할 때마다 최신으로 덮어쓴다(기록을 쌓지 않는다).

## 최근에 바뀐 것

- 방어력 공식을 롤 식으로 바꿈(`Combat.defenseReduction`). 갑옷 장신구 30개의 수치를 낮춤(`Armors.java`)
- 몬스터 방 없이 2, 4, 5, 6라운드 결투만 하는 시험 추가(`gradlew sim-rounds`). 결과: `docs/balance/rounds.md`

## 지금 쓸 수 있는 것

- `docs/game-design.md`: 사용자가 정한 내용
- `docs/qa.md`: 발견한 문제와 상태
- `docs/balance/`: 시뮬레이션 결과

## 사용자 결정 대기

- 너무 센 아이템의 너프(마트료시카, 요새의 부적 등)
- 방어력에 증강 시너지를 더 붙일지
- 2인, 3인 몬스터 배율
