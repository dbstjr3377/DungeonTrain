# 아트 현황

이 파일은 아트 세션만 고친다. 푸시할 때마다 최신으로 덮어쓴다(기록을 쌓지 않는다).

## 지금 쓸 수 있는 것

- main에 있는 것: 직접 만든 모델 46개(아래 두 표).
- 브랜치 `claude/art-models`(main에 합치기 전): 임시 큐브 모델 129개를 전부 새로 만든 모델로 바꿨다. 아래 "새로 바꾼 것".

- 브랜치 `claude/dragonscale`(main에 합치기 전, `claude/logic-foundation`의 90c385e 위에 얹음): 토룡의 비늘검 새 모델.
  - 가드를 없애고 꼬리 손잡이가 칼날로 바로 이어진다. 쥐는 자리가 바뀌어 `grips.csv`와 `gen_motion.py`의 `GRIP_R`, `GRIP_L`도 고쳤다.
  - 용암 길로틴과 후려치기의 1인칭, 3인칭 내리꽂기를 게임에서 확인했다.
  - 버그 수정(`Engine.java`): 1인칭 모션 중에 가까운 블록을 보고 우클릭하면 스킬이 씹히던 것. 타도의 자세에서도 같은 경로를 쓴다.
- 브랜치 `claude/iai-motion`(main에 합치기 전, `claude/logic-foundation`의 dabc47f까지 포함): 타도 거합.
  - 새 타도 모델, 거합 모션(납도, 횡베기, 종베기)의 3인칭과 1인칭, 무기 칸에 타도가 있으면 허리에 차는 검집.
  - 타격이 끝난 뒤의 후딜레이는 다른 무기 스킬로 캔슬된다. 그 전에는 끊을 수 없다.
  - 팔은 바닐라 크기 그대로다. 늘이거나 줄이지 않는다.
  - 왼손잡이 설정에서는 1인칭 모션이 나오지 않는다. 기본이 아닌 스킨, 웅크린 자세의 검집은 게임에서 확인하지 못했다.

`/dtitem <id>`로 확인할 수 있다. 파일 형식(좌표, 회전 각도, 텍스처 연결)만 검사했다. 실제 마인크래프트 클라이언트에서는 확인하지 못했다.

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
| `dragonscale_blade` | 토룡의 비늘검 |
| `electric_eel` | 전기뱀장어 |
| `brass_gauntlet` | 황동 건틀릿 |
| `heavy_blade` | 아이언클래드의 대검 |
| `hell_poker` | 지옥 불쏘시개 |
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
| `thorn_sword` | 이빨검 (옛 이름 가시검. 옛 모델 `tooth_sword`는 사용자 말대로 지움) |
| `flame_torch` | 횃불 |
| `thunder_shield` | 천둥 방패 |
| `uchigatana` | 타도 |
| `vine_sword` | 덩굴검 |

### 새로 바꾼 것 (129개, 사용자 평가 전)

아이템 이름만 보고 새로 만들었다. id와 `items/` 파일은 그대로다. `gen_models.py`를 다시 돌려도 덮어쓰지 않는다.
무기와 장신구 HUD 아이콘도 `gen_hud_icons.py`, `gen_hud.py`로 새 모델에 맞춰 다시 만들었다.

2027-01-01에 129개를 모두 다시 점검했다. 모양이 안 읽히거나 점수가 낮은 것은 새로 만들고, 나머지는 잡티와 픽셀 크기를 고쳤다. id는 바뀌지 않았다.
일부 모델은 22.5도 단위가 아닌 회전각을 쓴다. 26.3 클라이언트 코드에서 허용되는 것을 확인했고, 게임 화면에서는 아직 확인하지 못했다.

견습생의 마법책(`apprentice_book`), 대마법사의 보주(`archmage_orb`), 박쥐 송곳니(`bat_fang`), 곰 가죽 외투(`bear_hide`), 짐승 송곳니(`beast_fang`), 용광로 핵(`blast_furnace_core`), 핏빛 달 부적(`blood_moon_amulet`), 붉은 달 귀걸이(`bloodmoon_earring`), 끓는 피의 심장(`boiling_blood_heart`), 뼈 갑옷(`bone_armor`), 현상금 대검(`bounty_greatsword`), 산들바람 장화(`breeze_boots`), 시체 독수리 해골(`carrion_skull`), 사슬 조끼(`chain_vest`), 충전 장갑(`charged_glove`), 시간의 고리(`chrono_ring`), 거신의 판금(`colossus_plate`), 구리 코일 팔찌(`copper_coil_bracelet`), 구리 동전(`copper_coin`), 용비늘 갑옷(`dragonscale_armor`), 결투가의 반지(`duelist_ring`), 결투가의 조끼(`duelist_vest`), 메아리 등불(`echo_lantern`), 월식(`eclipse_katana`), 불씨 반지(`ember_ring`), 부싯돌 장갑(`flint_gloves`), 요새의 부적(`fortress_amulet`), 서리 귀걸이(`frost_earring`), 서리 카타나(`frost_katana`), 서리불꽃 귀걸이(`frostfire_earring`), 털안감 갑옷(`furlined_armor`), 질풍의 심장(`gale_heart`), 도박꾼의 주사위(`gambler_dice`), 자이언트 포크(`giant_fork`), 거인의 심장(`giant_heart`), 금박 레이피어(`gilded_rapier`), 빙하 망치(`glacier_hammer`), 빙하 심장(`glacier_heart`), 근위병의 투구(`guard_helmet`), 수호자의 등불(`guardian_lantern`), 수호자의 휘장(`guardian_tabard`), 단두대 목걸이(`guillotine_necklace`), 매의 눈(`hawk_eye`), 망나니 장갑(`headsman_gloves`), 심장 조약돌(`heart_pebble`), 약초 물약병(`herb_potion`), 히드라의 머리뼈(`hydra_skull`), 불멸의 갑주(`immortal_armor`), 무쇠 팔찌(`iron_bracelet`), 무쇠 각반(`iron_greaves`), 쇠 창(`iron_pike`), 쇠구슬 묵주(`iron_rosary`), 강철 방패(`iron_shield`), 심판자의 가면(`judgement_mask`), 참수인의 가면(`kaishaku_mask`), 예리한 귀걸이(`keen_earring`), 기사의 흉갑(`knight_cuirass`), 납덩이 반지(`lead_ring`), 가죽 갑옷(`leather_armor`), 군단의 방패(`legion_shield`), 생명의 목걸이(`life_necklace`), 위생병의 조끼(`medic_vest`), 역병 향로(`miasma_censer`), 미다스의 장갑(`midas_glove`), 신기루 망토(`mirage_cape`), 거울 판금(`mirror_plate`), 반월 코등이(`moonblade_tsuba`), 못 박힌 상자(`nail_cube`), 바늘 팔찌(`needle_bracelet`), 흑요석 갑옷(`obsidian_armor`), 낡은 검(`old_sword`), 넘치는 성배(`overflow_chalice`), 누비 조끼(`padded_vest`), 누더기 갑옷(`patched_armor`), 꿰뚫는 눈(`piercing_eye`), 돼지 저금통(`piggy_bank`), 역병 의사 가면(`plague_doctor_mask`), 판금 갑옷(`plate_armor`), 화약 폭탄(`powder_bomb`), 수련용 카타나(`practice_katana`), 화염술사의 서(`pyromancer_book`), 발도 칼집(`quickdraw_sheath`), 사신의 두건(`reaper_hood`), 환생의 깃털(`rebirth_feather`), 왕실 허리띠(`royal_belt`), 룬 갑옷(`runic_armor`), 파열 송곳니(`rupture_fang`), 녹슨 단검(`rusty_dagger`), 현자의 목걸이(`sage_necklace`), 성자의 예복(`saint_robe`), 불도마뱀 심장(`salamander_heart`), 비늘 갑옷(`scale_mail`), 파수꾼의 갑옷(`sentinel_armor`), 톱니 반지(`serrated_ring`), 파편 수정(`shatter_crystal`), 양치기의 망토(`shepherd_cloak`), 손방패(`small_buckler`), 병사의 인식표(`soldier_dog_tag`), 방전 큐브(`spark_cube`), 가시 갑옷(`spiked_armor`), 정전기 장화(`static_boots`), 폭풍 깃털(`storm_feather`), 폭풍 망치(`storm_maul`), 징 박힌 건틀릿(`studded_gauntlets`), 태양 대검(`sun_greatsword`), 초전도 구슬(`superconductor_orb`), 검성의 하오리(`swordsaint_cape`), 가시 팔찌(`thorned_bracelet`), 투척 단검(`throwing_knife`), 뇌절도(`thunder_katana`), 뇌신의 방울(`thundergod_bell`), 먹구름 왕관(`thunderhead_crown`), 독액 병(`toxic_vial`), 여행자의 외투(`traveler_coat`), 트롤 가죽(`troll_hide`), 코등이 부적(`tsuba_charm`), 거북 등껍질(`turtle_shell`), 쌍칼집 허리띠(`twin_sheath_belt`), 꺼지지 않는 등불(`undying_lantern`), 흡혈귀의 심장(`vampire_heart`), 흡혈귀의 반지(`vampire_ring`), 맹독 주머니(`venom_gland`), 독니 단검(`viper_dagger`), 감시자의 사슬갑옷(`warden_mail`), 바람의 방울(`wind_bell`), 겨울 여왕의 왕관(`winter_queen_crown`), 나무 망치(`wooden_maul`), 나무 견갑(`wooden_pauldrons`), 낡은 여행 장화(`worn_travel_boots`)

## 작업 중

없음

## 다른 세션에 필요한 것

- 로직: 실제 클라이언트에서 모델이 제대로 보이는지 확인.
- `marksman_bow`, `beginner_bow`는 화살을 건 모습 하나뿐이라 활을 당기는 동작은 없다.
- 방어구(`brass_helmet`, `gold_crown`, `breastplate`, `iron_pauldron`, `brass_gauntlet`)는 아이템 모델이다. 투구, 왕관, 흉갑만 입은 자세를 잡았고 게임에서는 확인하지 못했다.
