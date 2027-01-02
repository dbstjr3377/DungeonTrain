package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.entity.Player;

/**
 * 리소스팩으로 그리는 화면: 가운데 아래 체력바와 그 위의 버프/디버프, 오른쪽 아래 무기와 스킬.
 * 액션바 글자 하나로 전부 그린다. 글자 그림은 plugin/tools/gen_hud.py가 만들고,
 * 원형 쿨타임과 막대는 리소스팩의 core/text 셰이더가 글자 색에 담긴 값을 읽어 칠한다.
 */
final class HudOverlay {
    /** 셰이더에 알려주는 종류. 리소스팩 core/text.fsh의 kind와 같다. */
    static final int IMAGE = 0, SWEEP = 1, FLASH = 2, SPENT = 3, HP = 4, SHIELD = 6, TICKS = 7;
    private static final int PER_ROW = 5, MAX_ROWS = 3, PITCH = 19, FLASH_TICKS = 9;
    /** 쿨타임이 한 번에 이만큼(틱) 줄면 반짝인다. */
    private static final int FLASH_CUT = 10;
    private static final double DANGER_AT = 0.3;
    private static final int BAR = 200, SKILL_PITCH = 34;
    /** 들지 않은 주무기의 카드와 스킬은 반 칸씩 오른쪽 위로 밀어 뒤에 둔다. 카드 (22, 20), 스킬 (14, 14). */
    private static final int LIFT_CARD = 3, LIFT_SKILL = 4;

    /**
     * 주무기를 바꿔 들 때 카드와 스킬이 자리를 바꾸는 움직임. 셰이더(core/text.vsh)가 월드 시간을 보고 매 프레임 그린다.
     * 글자는 모두 앞자리에 놓고, 거기서 얼마나 떨어져 있는지는 셰이더가 정한다.
     */
    private static final int CARD_OUT = 0, CARD_IN = 1, SKILL_OUT = 2, SKILL_IN = 3;
    /** 바꾸는 데 걸리는 틱. 셰이더의 SWAP_TICKS와 같다. */
    private static final int SWAP_TICKS = 6;
    /** 셰이더가 매 프레임 계산하는 값을 담은 색의 빨강과 초록 시작점. 18비트를 6, 4, 8비트로 나눠 담는다. */
    private static final int LIVE_RED = 186, LIVE_GREEN = 80, LIVE_GREEN_BLOCK = 96;
    /** 셰이더가 월드 시간을 이 주기로 나눠 본다. 이보다 긴 쿨타임은 틱마다 그린다. */
    private static final int LIVE_CYCLE = 960;
    private static final int SOLID = 0, FADE_IN = 1, FADE_OUT = 2;

    private record Glyph(String text, int width) {}

    private static final Map<String, Glyph> GLYPHS = load();
    private static final Key BAR_FONT = font("hud_bar"), WEAPON_FONT = font("hud_weapon"), SKILL_FONT = font("hud_skill");
    private static final Key SPACE_FONT = font("hud_space");

    /** 플레이어별로 움직임을 이어 가는 값. */
    private static final class State {
        final Trail lost = new Trail();
        /** 체력이 낮을 때 화면 가장자리가 붉은 정도(0~1). 서서히 바뀐다. */
        double danger;
        /** 스킬마다 마지막으로 본 남은 쿨타임과 반짝이기 시작한 때. */
        final Map<String, long[]> skills = new HashMap<>();
        /** 직전에 들고 있던 주무기와 들지 않던 주무기. 서로 바뀌면 swapAt부터 움직인다. */
        ItemInstance held, other;
        long swapAt = -100;
        int swapSlot;
        Component sent;
        long sentAt;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private HudOverlay() {}

    private static Key font(String name) { return Key.key("dungeontrain", name); }

    private static Map<String, Glyph> load() {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(HudOverlay.class.getResourceAsStream("/hud_glyphs.properties"), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Map<String, Glyph> m = new HashMap<>();
        p.forEach((k, v) -> {
            String[] a = v.toString().split(",");
            m.put(k.toString(), new Glyph(Character.toString(Integer.parseInt(a[0], 16)), Integer.parseInt(a[1])));
        });
        return m;
    }

    static String glyph(String name) { return GLYPHS.get(name).text; }

    static void forget(UUID uuid) { STATES.remove(uuid); }

    /** 글자를 원하는 가로 위치에 놓는다. 0은 화면 가운데(right면 오른쪽 끝). 전체 폭은 항상 0이다. */
    static final class Painter {
        final TextComponent.Builder out = Component.text().shadowColor(ShadowColor.none());
        int cursor;
        /** 위로 올려 그리는 정도. 버프는 줄 번호(0이 맨 아래), 들지 않은 주무기는 LIFT_*. 셰이더가 처리한다. */
        int row;
        /** 바꿔 드는 움직임 종류. -1이면 멈춰 있다. */
        int motion = -1;
        int slot;

        void move(int to) {
            int d = to - cursor;
            if (d == 0) return;
            StringBuilder s = new StringBuilder();
            int base = d > 0 ? 0xF800 : 0xF810;
            for (int i = 0, n = Math.abs(d); n > 0; i++, n >>= 1) if ((n & 1) != 0) s.append((char) (base + i));
            out.append(Component.text(s.toString(), Style.style().font(SPACE_FONT).build()));
            cursor = to;
        }

        int draw(Key font, String name, int x, boolean right, int kind, int value) {
            Glyph g = GLYPHS.get(name);
            if (g == null) return 0;
            move(x);
            TextColor c = motion < 0
                    ? TextColor.color(254 - row, 64 + kind + (right ? 8 : 0), Math.clamp(value, 0, 255))
                    : TextColor.color(218 + motion * 8 + slot, 64 + kind, Math.clamp(value, 0, 255));
            out.append(Component.text(g.text, Style.style().font(font).color(c).build()));
            cursor += g.width + 1; // 비트맵 글자는 폭 뒤에 한 칸이 붙는다
            return g.width;
        }

        /** 셰이더가 매 프레임 움직이는 그림. 값이 그대로면 다시 보내지 않아도 계속 움직인다. */
        void live(Key font, String name, int x, int code) { live(font, name, x, code, LIVE_GREEN); }

        void live(Key font, String name, int x, int code, int green) {
            Glyph g = GLYPHS.get(name);
            move(x);
            out.append(Component.text(g.text, Style.style().font(font)
                    .color(TextColor.color(LIVE_RED + (code >> 12), green + (code >> 8 & 15), code & 255)).build()));
            cursor += g.width + 1;
        }

        /** 화면 전체를 덮는 큰 그림. 가운데에 놓는다. */
        void cover(Key font, String name, int value) {
            Glyph g = GLYPHS.get(name);
            move(-g.width / 2);
            out.append(Component.text(g.text, Style.style().font(font).color(TextColor.color(254, 81, value)).build()));
            cursor += g.width + 1;
        }

        /** 컷씬 조각. 셰이더가 green으로 무엇인지 알고 start(월드 시간 240틱 안에서)부터 움직인다. */
        void scene(Component piece, int width, int x, int green, int start) {
            move(x);
            out.append(piece.color(TextColor.color(254, green, start)));
            cursor += width;
        }

        void scene(Key font, String name, int green, int start) {
            Glyph g = GLYPHS.get(name);
            scene(Component.text(g.text, Style.style().font(font).build()), g.width + 1, -g.width / 2, green, start);
        }

        /** 플레이어 얼굴. 셰이더가 두 배로 키워 (x, 화면 위에서 16 + down)부터 16x16으로 그린다. */
        void head(Player p, int x, int down) {
            move(x);
            out.append(Component.object(ObjectContents.playerHead(p)).color(TextColor.color(254, 80, down)));
            cursor += 8;
        }

        void image(Key font, String name, int x, boolean right) { draw(font, name, x, right, IMAGE, SOLID); }

        /** 바꿔 드는 동안 서서히 나타나거나 사라지는 그림. */
        void fading(Key font, String name, int x, int fade) { draw(font, name, x, true, IMAGE, fade); }

        /** 외곽선이 겹치도록 한 칸씩 당겨 쓴다. anchor: 0 왼쪽, 1 가운데, 2 오른쪽 맞춤. */
        void number(Key font, String prefix, String s, int x, int anchor, boolean right) {
            number(font, prefix, s, x, anchor, right, SOLID);
        }

        void number(Key font, String prefix, String s, int x, int anchor, boolean right, int fade) {
            int w = 1;
            for (char c : s.toCharArray()) w += width(prefix, c) - 1;
            int at = x - (anchor == 1 ? w / 2 : anchor == 2 ? w : 0);
            for (char c : s.toCharArray()) {
                draw(font, name(prefix, c), at, right, IMAGE, fade);
                at += width(prefix, c) - 1;
            }
        }

        private static String name(String prefix, char c) {
            return prefix + (c == '/' ? "slash" : c == '+' ? "plus" : c == '.' ? "dot" : c == ' ' ? "space" : c);
        }

        private static int width(String prefix, char c) {
            Glyph g = GLYPHS.get(name(prefix, c));
            return g == null ? 4 : g.width;
        }
    }

    /** 매 틱 부른다. 바뀐 것이 있을 때만 보낸다. */
    static void tick(Fighter f, Player p) {
        long now = Combat.now();
        State st = STATES.computeIfAbsent(f.uuid, k -> new State());
        Painter t = new Painter();
        long time = p.getWorld().getGameTime();
        drawDanger(t, f, st);
        drawBar(t, f, st, time);
        drawEffects(t, f, time);
        drawWeapon(t, f, st, now, time);
        t.move(0);
        Component c = t.out.build();
        if (c.equals(st.sent) && now - st.sentAt < 20) return;
        st.sent = c;
        st.sentAt = now;
        p.sendActionBar(c);
    }

    /** 체력이 30% 이하면 화면 가장자리를 붉게 밝힌다. 낮을수록 진하다. 깜박임과 모양은 셰이더가 그린다. */
    private static void drawDanger(Painter t, Fighter f, State st) {
        double ratio = f.dead ? 1 : f.hpRatio();
        double want = ratio > DANGER_AT ? 0 : 0.35 + 0.65 * (1 - ratio / DANGER_AT);
        st.danger = Math.abs(want - st.danger) < 0.02 ? want : st.danger + (want - st.danger) * 0.25;
        if (st.danger > 0) t.cover(font("hud_danger"), "danger", (int) Math.round(255 * st.danger));
    }

    private static void drawBar(Painter t, Fighter f, State st, long time) {
        double max = f.maxHp(), hp = Math.max(0, f.hp()), shield = f.shield();
        // 보호막이 있으면 롤처럼 막대 전체가 체력 + 보호막에 맞춰 줄어든다.
        double full = Math.max(max, hp + shield);
        st.lost.update(hp, full, time);
        int left = -BAR / 2, in = left + 3;
        t.image(BAR_FONT, "bar_frame", left, false);
        if (st.lost.active(time)) t.live(BAR_FONT, "bar", in, st.lost.code());
        if (shield >= 1) t.draw(BAR_FONT, "bar", in, false, SHIELD, share(hp + shield, full));
        t.draw(BAR_FONT, "bar", in, false, HP, share(hp, full));
        t.draw(BAR_FONT, "bar", in, false, TICKS, (int) Math.round(full / 25));
        t.number(BAR_FONT, "num_", (long) Math.ceil(hp) + " / " + Math.round(max), 0, 1, false);
        long regen = Math.round(f.stat(Stat.HP_REGEN));
        if (regen > 0) t.number(BAR_FONT, "num_", "+" + regen, BAR / 2 - 6, 2, false);
    }

    static int share(double v, double full) {
        int n = (int) Math.round(255 * v / full);
        return v > 0 ? Math.max(1, n) : 0;
    }

    /** 이보다 길면 전투에 한 번만 되는 것이다. 숫자 없이 어둡게만 둔다. */
    private static final int ONCE = 20 * 600;

    /** 아이콘 하나. left와 total은 틱. cooldown이면 자체 쿨타임이라 남은 만큼 어둡고 남은 초를 쓴다. */
    private record Block(String icon, int stacks, boolean stacking, long left, long total, boolean cooldown) {}

    private static void drawEffects(Painter t, Fighter f, long time) {
        List<Block> good = new ArrayList<>(), bad = new ArrayList<>();
        for (Fighter.BuffView b : f.buffs()) {
            boolean harm = b.stat() != null && b.value() < 0;
            (harm ? bad : good).add(new Block("stat_" + icon(b), b.stacks(), b.maxStacks() > 1, b.left(), b.total(), false));
        }
        for (Status s : Status.values()) {
            int n = f.stacks(s);
            if (n == 0) continue;
            Combatant.StatusState e = f.statuses.get(s);
            bad.add(new Block("status_" + s.name().toLowerCase(), s.isMark() ? f.percent(s) : n, s.maxStacks > 1 || s.isMark(), e.until - Combat.now(), Math.max(1, e.total), false));
        }
        for (Fighter.CooldownView c : f.cooldowns())
            bad.add(new Block("item_" + c.key().replaceFirst("^aug_", ""), (int) ((c.left() + 19) / 20), c.total() < ONCE, c.left(), c.total(), true));
        blocks(t, good, false, time);
        blocks(t, bad, true, time);
    }

    /** 버프는 왼쪽부터, 디버프는 오른쪽부터 5개씩. 넘치면 윗줄로 올라간다. */
    private static void blocks(Painter t, List<Block> list, boolean fromRight, long time) {
        for (int i = 0; i < Math.min(list.size(), PER_ROW * MAX_ROWS); i++) {
            Block b = list.get(i);
            t.row = i / PER_ROW;
            int col = i % PER_ROW;
            int x = fromRight ? BAR / 2 - 18 - col * PITCH : -BAR / 2 + col * PITCH;
            if (b.cooldown) t.image(BAR_FONT, "block_back", x + 1, false);
            t.image(BAR_FONT, GLYPHS.containsKey(b.icon) ? b.icon : "stat_generic", x + 1, false);
            sweep(t, BAR_FONT, t.row == 0 ? "sweep16" : t.row == 1 ? "sweep16_up" : null, "sweep16", x + 1, false, b.cooldown ? SWEEP : SPENT, b.left, b.total, time);
            t.image(BAR_FONT, fromRight ? "block_status" : "block_stat", x, false);
            if (b.stacking) t.number(BAR_FONT, "stack_", String.valueOf(b.stacks), x + 19, 2, false);
        }
        t.row = 0;
    }

    /**
     * 원형 쿨타임. 멈춰 있는 그림이면 셰이더가 끝나는 시각과 전체 시간을 받아 매 프레임 그린다.
     * live가 null이거나 바꿔 드는 중이면 지금 값을 틱마다 보낸다(그때는 색에 위치도 담아야 해서 자리가 없다).
     */
    private static void sweep(Painter t, Key font, String live, String still, int x, boolean right, int kind, long left, long total, long time) {
        if (live == null || t.motion >= 0 || Math.max(left, total) > LIVE_CYCLE * 0.8) {
            t.draw(font, still, x, right, kind, (int) Math.max(1, Math.round(255.0 * Math.min(left, total) / total)));
            return;
        }
        long end = (time + left) % LIVE_CYCLE / 2;
        int length = Math.clamp(Math.round(127 * Math.log(total / 10.0) / Math.log(96)), 0, 127); // 10틱부터 960틱까지
        t.live(font, live, x, (kind == SPENT ? 1 << 16 : 0) | (int) end << 7 | length, kind == SWEEP && !right ? LIVE_GREEN_BLOCK : LIVE_GREEN);
    }

    private static String icon(Fighter.BuffView b) {
        if (b.stat() == null) return "empower";
        return switch (b.stat()) {
            case POWER -> "power";
            case CRIT_CHANCE, CRIT_DAMAGE, MEGA_CRIT_CHANCE, MEGA_CRIT_DAMAGE -> "crit";
            case ATTACK_SPEED -> "attack_speed";
            case HASTE -> "haste";
            case DEFENSE, TENACITY -> "defense";
            case MAX_HP, MAX_HP_PCT -> "max_hp";
            case HP_REGEN, HEAL_POWER -> "regen";
            case LIFESTEAL -> "lifesteal";
            case MOVE_SPEED -> "move_speed";
            case REACH -> "reach";
            case DODGE -> "dodge";
            case FIXED_DAMAGE -> "fixed_damage";
            case SKILL_POWER -> "skill_power";
            case STATUS_POWER, BURN_STACKS -> "status_power";
            case DAMAGE_REDUCTION -> "damage_reduction";
            case GOLD_GAIN -> "gold";
            case LUCK -> "luck";
        };
    }

    /**
     * 오른쪽 아래. 든 무기 카드와 그 왼쪽에 스킬들. 들지 않은 주무기와 그 스킬은 뒤에 어둡게 겹친다(바꿔 들어야 쓸 수 있다).
     * 맨 왼쪽은 보조무기 스킬(F).
     */
    private static void drawWeapon(Painter t, Fighter f, State st, long now, long time) {
        ItemInstance w = f.weapon(), off = f.offWeapon();
        if (w != null && off != null && w == st.other && off == st.held) {
            long wait = time & 1; // 셰이더에는 시작 시각을 두 틱 단위로 알려준다
            st.swapAt = now + wait;
            st.swapSlot = (int) ((time + wait) / 2 % 8);
        }
        st.held = w;
        st.other = off;
        long age = now - st.swapAt;
        boolean swapping = w != null && off != null && age <= SWAP_TICKS;
        t.slot = st.swapSlot;

        int card = -72, x = -118;
        if (swapping) {
            // 가운데서 엇갈릴 때 앞뒤를 바꾼다. easeOutSine은 1/3 지점에서 절반을 지난다
            boolean crossed = age >= SWAP_TICKS / 3;
            for (int i = 0; i < 2; i++) {
                if ((i == 0) == crossed) leaving(t, f, st, now, time, off, card, x);
                else arriving(t, f, st, now, time, w, card, x);
            }
        } else {
            if (off != null) {
                t.row = LIFT_CARD;
                t.image(WEAPON_FONT, "card", card + 22, true);
                t.image(WEAPON_FONT, "weapon_" + off.def.id, card + 28, true);
                t.image(WEAPON_FONT, "card_shade", card + 22, true);
                t.row = LIFT_SKILL;
                int at = x + 14;
                for (Skill s : ((WeaponDef) off.def).skills) {
                    drawSkill(t, f, st, now, time, off, s, at, false, true);
                    at -= SKILL_PITCH;
                }
                t.row = 0;
            }
            t.image(WEAPON_FONT, "card", card, true);
            if (w == null) return;
            t.image(WEAPON_FONT, "weapon_" + w.def.id, card + 6, true);
            int at = x;
            for (Skill s : ((WeaponDef) w.def).skills) {
                drawSkill(t, f, st, now, time, w, s, at, true, false);
                at -= SKILL_PITCH;
            }
        }
        if (f.offhand[0] != null) {
            // 두 무기 중 스킬이 많은 쪽에 맞춘다. 그래야 바꿔 들어도 제자리에 있고, 뒤에 있는 스킬과 겹치지 않는다
            int skills = Math.max(((WeaponDef) w.def).skills.size(), off == null ? 0 : ((WeaponDef) off.def).skills.size());
            drawSkill(t, f, st, now, time, f.offhand[0], ((OffhandDef) f.offhand[0].def).skill, x - skills * SKILL_PITCH, true, false);
        }
    }

    /** 방금 내려놓은 무기가 뒤로 물러난다. */
    private static void leaving(Painter t, Fighter f, State st, long now, long time, ItemInstance w, int card, int x) {
        t.motion = CARD_OUT;
        t.image(WEAPON_FONT, "card", card, true);
        t.image(WEAPON_FONT, "weapon_" + w.def.id, card + 6, true);
        t.fading(WEAPON_FONT, "card_shade", card, FADE_IN);
        swapSkills(t, f, st, now, time, w, x, SKILL_OUT);
    }

    /** 새로 든 무기가 앞으로 나온다. */
    private static void arriving(Painter t, Fighter f, State st, long now, long time, ItemInstance w, int card, int x) {
        t.motion = CARD_IN;
        t.image(WEAPON_FONT, "card", card, true);
        t.image(WEAPON_FONT, "weapon_" + w.def.id, card + 6, true);
        t.fading(WEAPON_FONT, "card_shade", card, FADE_OUT);
        swapSkills(t, f, st, now, time, w, x, SKILL_IN);
    }

    /** 스킬은 몇 개든 모두 카드와 함께 움직인다. */
    private static void swapSkills(Painter t, Fighter f, State st, long now, long time, ItemInstance w, int x, int motion) {
        t.motion = motion;
        for (Skill s : ((WeaponDef) w.def).skills) {
            drawSkill(t, f, st, now, time, w, s, x, true, false);
            x -= SKILL_PITCH;
        }
        t.motion = -1;
    }

    private static void drawSkill(Painter t, Fighter f, State st, long now, long time, ItemInstance w, Skill s, int x, boolean showKey, boolean behind) {
        long left = s.key() == Skill.Key.RMB && w == f.weapon() && f.canRecast() ? 0 : f.skillCooldownLeft(w, s); // 한 번 더 누를 수 있으면 켜진다
        long[] seen = st.skills.computeIfAbsent(w.uid + "/" + s.key(), k -> new long[] {left, -100});
        if (left == 0 && seen[0] > 0 || seen[0] - left > FLASH_CUT) seen[1] = now; // 준비됐거나 크게 줄었다
        seen[0] = left;

        // 앞뒤로 옮기는 중이면 앞에서만 보이는 것과 뒤에서만 보이는 것을 겹쳐 두고 서서히 바꾼다
        boolean out = t.motion == SKILL_OUT, in = t.motion == SKILL_IN;
        int front = out ? FADE_OUT : in ? FADE_IN : SOLID, back = out ? FADE_IN : in ? FADE_OUT : SOLID;

        String icon = "skill_" + w.def.id + (s.key() == Skill.Key.RMB || s.key() == Skill.Key.F ? "" : "_2");
        t.image(SKILL_FONT, GLYPHS.containsKey(icon) ? icon : "skill_" + w.def.id, x + 2, true);
        if (behind || out || in) t.fading(SKILL_FONT, "skill_shade", x + 2, back);
        if (left > 0) {
            sweep(t, SKILL_FONT, behind ? "sweep24_up" : "sweep24", "sweep24", x + 2, true, SWEEP, left, Math.max(left, f.skillCooldownTotal(s)), time);
            // 들지 않은 무기는 숫자 없이 어둡게만 둔다
            if (!behind) t.number(SKILL_FONT, "sec_", left >= 20 ? String.valueOf((left + 19) / 20) : String.format("%.1f", left / 20.0), x + 14, 1, true, front);
        }
        t.image(SKILL_FONT, "skill_frame", x, true);
        long age = now - seen[1];
        if (age >= 0 && age <= FLASH_TICKS) t.draw(SKILL_FONT, "flash", x - 6, true, FLASH, (int) ((time - age) % 240)); // 셰이더는 시작 시각을 받는다
        if (showKey) {
            String key = "key_" + s.key().name().toLowerCase();
            t.fading(SKILL_FONT, key, x + 28 - GLYPHS.getOrDefault(key, new Glyph("", 13)).width + 4, front);
        }
    }
}
