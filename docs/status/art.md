# 아트 현황

이 파일은 아트 세션만 고친다. 푸시할 때마다 최신으로 덮어쓴다(기록을 쌓지 않는다).

## 지금 쓸 수 있는 것

브랜치 `claude/art-models` (main에 합치기 전). 모델 46개. `/dtitem <id>`로 확인할 수 있다.

파일 형식(좌표, 회전 각도, 텍스처 연결)만 검사했다. 실제 마인크래프트 클라이언트에서는 확인하지 못했다.

### 사용자가 좋다고 한 것

| id | 이름 |
|---|---|
| `ashen_spear` | 잿빛 창 |
| `crimson_scythe` | 진홍 낫 |
| `whip` | 채찍 |
| `nothung` | 노퉁 |
| `devil_blood_sword` | 악마의 피 검 |
| `eye_whip` | 눈 채찍 |

### 미확정

아직 평가를 받지 않았거나 고칠 점이 남은 모델과 실패작이 섞여 있다. 게임에 쓰기 전에 사용자에게 확인한다.

| id | 이름 |
|---|---|
| `ashen_spear_b` | 잿빛 창 (다른 안) |
| `fairy_guitar` | 요정 기타 |
| `plasma_katana` | 플라즈마 카타나 |
| `venom_shiv_a` | 독 단검 (넓은 칼날) |
| `rusty_greatsword` | 녹슨 대검 |
| `ninja_blade` | 닌자 칼 |
| `grass_blade` | 풀 검 |
| `scarlet` | 스칼렛 |
| `claymore` | 클레이모어 |
| `beginner_bow` | 초보자의 활 |
| `marksman_bow` | 명사수의 활 |
| `breastplate` | 흉갑 |
| `beginner_sword` | 초보자의 검 |
| `gold_crown` | 왕관 |
| `demon_hand` | 악마의 손 |
| `dragonscale_blade` | 비늘검 |
| `electric_eel` | 전기뱀장어 |
| `brass_gauntlet` | 황동 건틀릿 |
| `heavy_blade` | 대검 |
| `hell_poker` | 불쏘시개 |
| `brass_helmet` | 황동 투구 |
| `howoo_katana` | 괵도 호우 |
| `howoo_blade` | 괵도 호우 (첫 시안) |
| `icicle_blade` | 아이시클 블레이드 |
| `ice_shield` | 얼음 방패 |
| `katana` | 카타나 |
| `mjolnir` | 묠니르 |
| `muk` | 묵 |
| `muramasa` | 무라마사 |
| `spiked_club` | 가시 방망이 |
| `iron_pauldron` | 철 어깨갑옷 |
| `eye_pendant` | 눈 펜던트 |
| `rapier` | 레이피어 |
| `swift_sword` | 쾌검 |
| `thorn_sword` | 가시검 |
| `tooth_sword` | 이빨검 |
| `flame_torch` | 횃불 |
| `thunder_shield` | 천둥 방패 |
| `uchigatana` | 타도 |
| `vine_sword` | 덩굴검 |

## 작업 중

없음

## 다른 세션에 필요한 것

- 로직: 실제 클라이언트에서 모델이 제대로 보이는지 확인.
- `marksman_bow`, `beginner_bow`는 화살을 건 모습 하나뿐이라 활을 당기는 동작은 없다.
- 방어구(`brass_helmet`, `gold_crown`, `breastplate`, `iron_pauldron`, `brass_gauntlet`)는 아이템 모델이다. 투구, 왕관, 흉갑만 입은 자세를 잡았고 게임에서는 확인하지 못했다.
