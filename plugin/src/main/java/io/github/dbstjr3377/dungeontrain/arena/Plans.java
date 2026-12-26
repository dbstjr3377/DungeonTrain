package io.github.dbstjr3377.dungeontrain.arena;

/** 방, 통로, 결투장, 로비의 모양. y 0이 바닥 블록, 1이 발 높이. */
final class Plans {
    private Plans() {}

    static final int ROOMS = 12;
    /** 이웃한 방 가운데 사이의 거리. 방 21(벽 포함) + 통로 3. */
    static final int PITCH = 24;
    /** 방 가운데에서 벽까지. 안쪽은 -9~9. */
    static final int WALL = 10;
    static final int CEILING = 9;
    static final int DOOR_HALF = 2;
    static final int DOOR_HEIGHT = 4;
    /** 통로 양끝 벽 사이. 문은 양끝 두 겹이라 통로에 숨을 자리가 없다. */
    static final int DOOR_GAP = PITCH - 2 * WALL;
    static final String DOOR = "iron_bars[north=true,south=true]";

    static final int DUEL_HALF = 12;
    static final int LOBBY_HALF = 10;

    static Blueprint lane(Theme theme) {
        Blueprint b = new Blueprint(-WALL, 0, -WALL, (ROOMS - 1) * PITCH + WALL, CEILING, WALL);
        for (int room = 1; room <= ROOMS; room++) room(b, theme, room, (room - 1) * PITCH);
        for (int room = 1; room < ROOMS; room++) corridor(b, theme, (room - 1) * PITCH + WALL);
        return b;
    }

    private static void room(Blueprint b, Theme theme, int room, int cx) {
        Theme t = switch (room) {
            case 9 -> theme.with("polished_blackstone_bricks", "red_nether_bricks", "red_stained_glass", "redstone_lamp[lit=true]");
            case 11 -> theme.with(theme.wall(), "gold_block", "yellow_stained_glass", "ochre_froglight");
            default -> theme;
        };
        for (int x = -WALL; x <= WALL; x++)
            for (int z = -WALL; z <= WALL; z++) {
                b.set(cx + x, 0, z, floor(t, room, x, z));
                boolean rib = Math.abs(x) == 3 || Math.abs(x) >= 9;
                b.set(cx + x, CEILING, z, rib ? t.beam() : t.ceiling());
                boolean sideWall = Math.abs(z) == WALL;
                if (!sideWall && Math.abs(x) != WALL) continue;
                int along = Math.abs(sideWall ? x : z);
                for (int y = 1; y < CEILING; y++) b.set(cx + x, y, z, wall(t, along, y, sideWall));
            }

        // 천장 등
        b.fill(cx - 1, CEILING, -1, cx + 1, CEILING, 1, t.lamp());
        b.set(cx, 8, 0, "iron_chain");
        b.set(cx, 7, 0, t.lamp());
        for (int x = -6; x <= 6; x += 12)
            for (int z = -5; z <= 5; z += 10) b.set(cx + x, 8, z, t.lantern() + "[hanging=true]");

        decorate(b, t, room, cx);

        for (int x = -9; x <= 9; x += 3)
            for (int z = -9; z <= 9; z += 3) b.light(cx + x, 3, z, room == 9 ? 13 : 15);
    }

    private static String wall(Theme t, int along, int y, boolean sideWall) {
        if (along == 3 || along >= 9) return t.beam();
        if (y == 1 || y == 8) return t.trim();
        boolean window = along <= 1 || (along >= 5 && along <= 7);
        if (sideWall && window && y >= 3 && y <= 5) return t.glass();
        if (sideWall && window && y == 7 && (along == 0 || along == 6)) return t.lamp();
        return t.wall();
    }

    private static String floor(Theme t, int room, int x, int z) {
        int ring = Math.max(Math.abs(x), Math.abs(z));
        boolean checker = ((x + z) & 1) == 0;
        if (ring >= 9) return t.trim();
        switch (room) {
            case 4: // 식당
                return checker ? "smooth_quartz" : "polished_deepslate";
            case 7: // 랜덤 요소
                int diamond = Math.abs(x) + Math.abs(z);
                if (diamond <= 4) return "amethyst_block";
                if (diamond == 5) return t.trim();
                break;
            case 8: // 상점
                return ring <= 3 ? "gold_block" : ring == 4 ? t.trim() : checker ? "light_blue_terracotta" : "smooth_quartz";
            case 9: // 보스
                long d = Math.round(Math.sqrt(x * x + z * z));
                if (d == 8 || d == 4) return "red_nether_bricks";
                return d < 4 ? "chiseled_polished_blackstone" : checker ? "blackstone" : "polished_blackstone";
            case 10: // 쉬는 방
                return ring <= 4 ? "lime_wool" : ring == 5 ? "white_wool" : checker ? "oak_planks" : "birch_planks";
            case 11: // 보상
                return ring <= 2 || ring == 7 ? "gold_block" : checker ? "smooth_quartz" : "yellow_terracotta";
            case 12: // 추가 몬스터 방
                if (ring >= 7) return ((x + z) & 3) < 2 ? "yellow_concrete" : "black_concrete";
                return checker ? "deepslate_tiles" : "polished_deepslate";
            default:
        }
        // 일반 객차: 가운데 복도 카펫
        if (Math.abs(z) <= 2) return t.aisle();
        if (Math.abs(z) == 3) return t.trim();
        return checker ? t.floorA() : t.floorB();
    }

    private static void decorate(Blueprint b, Theme t, int room, int cx) {
        if (room == 4) {
            for (int x = -5; x <= 5; x += 10)
                for (int z = -5; z <= 5; z += 10) {
                    b.fill(cx + x - 1, 1, z, cx + x + 1, 1, z, "spruce_slab[type=top]");
                    b.set(cx + x, 2, z, "candle[candles=3,lit=true]");
                    for (int s = -1; s <= 1; s += 2) {
                        b.set(cx + x + s, 1, z - 1, "spruce_stairs[facing=north]");
                        b.set(cx + x + s, 1, z + 1, "spruce_stairs[facing=south]");
                    }
                }
            return;
        }
        if (room == 9 || room == 11) return;
        // 창가 좌석. 벽에 붙여서 싸우는 자리를 막지 않는다.
        for (int x = 5; x <= 7; x++)
            for (int side = -1; side <= 1; side += 2) {
                b.set(cx + side * x, 1, -9, t.seat() + "[facing=north]");
                b.set(cx + side * x, 1, 9, t.seat() + "[facing=south]");
            }
        if (room == 10)
            for (int x = -9; x <= 9; x += 18)
                for (int z = -9; z <= 9; z += 18) b.fill(cx + x, 1, z, cx + x, 2, z, "oak_leaves[persistent=true]");
    }

    /** x는 앞 방의 +X 벽. x + DOOR_GAP이 다음 방의 -X 벽. */
    private static void corridor(Blueprint b, Theme t, int x) {
        int side = DOOR_HALF + 1, top = DOOR_HEIGHT + 1, end = x + DOOR_GAP;
        b.fill(x, 0, -side, end, 0, side, t.trim());
        b.fill(x, 1, -side, end, top, side, t.beam());
        b.fill(x, 1, -DOOR_HALF, end, DOOR_HEIGHT, DOOR_HALF, "air");
        b.fill(x + 2, 2, -side, x + 2, 3, -side, t.glass());
        b.fill(x + 2, 2, side, x + 2, 3, side, t.glass());
        b.set(x + 2, top, 0, t.lamp());
        b.light(x + 2, 3, -1, 15);
        b.light(x + 2, 3, 1, 15);
        b.fill(x, 1, -DOOR_HALF, x, DOOR_HEIGHT, DOOR_HALF, DOOR);
        b.fill(end, 1, -DOOR_HALF, end, DOOR_HEIGHT, DOOR_HALF, DOOR);
    }

    /** 25×25 결투장. 벽 위와 천장은 투명한 방벽. */
    static Blueprint duel() {
        int w = DUEL_HALF + 1, roof = 13;
        Blueprint b = new Blueprint(-w, 0, -w, w, roof, w);
        for (int x = -w; x <= w; x++)
            for (int z = -w; z <= w; z++) {
                int ring = Math.max(Math.abs(x), Math.abs(z));
                long d = Math.round(Math.sqrt(x * x + z * z));
                boolean pad = Math.abs(x) >= 8 && Math.abs(x) <= 10 && Math.abs(z) <= 3;
                String floor = ring >= 12 ? "polished_deepslate"
                        : pad ? (x < 0 ? "red_concrete" : "blue_concrete")
                        : d == 6 || x == 0 ? "smooth_quartz"
                        : ((x + z) & 1) == 0 ? "stone_bricks" : "polished_andesite";
                b.set(x, 0, z, floor);
                b.set(x, roof, z, "barrier");
                if (ring != w) continue;
                boolean pillar = (Math.abs(x) % 5 == 3) && (Math.abs(z) % 5 == 3) || Math.min(Math.abs(x), Math.abs(z)) % 5 == 3;
                for (int y = 1; y <= 4; y++)
                    b.set(x, y, z, pillar ? "polished_deepslate" : y == 3 ? (x < 0 ? "red_terracotta" : "blue_terracotta") : "deepslate_bricks");
                b.set(x, 5, z, pillar ? "shroomlight" : "deepslate_tiles");
                b.fill(x, 6, z, x, roof, z, "barrier");
            }
        for (int x = -12; x <= 12; x += 3)
            for (int z = -12; z <= 12; z += 3) b.light(x, 3, z, 15);
        return b;
    }

    /** 20×20 승강장. 칸 -10~9라서 기준점의 모서리가 한가운데. */
    static Blueprint lobby() {
        int lo = -LOBBY_HALF - 1, hi = LOBBY_HALF, roof = 11;
        Blueprint b = new Blueprint(lo, 0, lo, hi, roof, hi);
        for (int x = lo; x <= hi; x++)
            for (int z = lo; z <= hi; z++) {
                int edge = Math.min(Math.min(x - lo, hi - x), Math.min(z - lo, hi - z));
                b.set(x, 0, z, edge == 0 ? "dark_oak_planks"
                        : edge == 2 ? "yellow_concrete"
                        : edge == 1 ? "polished_andesite"
                        : edge >= 7 ? "red_wool"
                        : ((x + z) & 1) == 0 ? "spruce_planks" : "stripped_spruce_wood");
                b.set(x, roof, z, "barrier");
                if (edge != 0) continue;
                boolean post = (x == lo || x == hi) && (z == lo || z == hi) || Math.floorMod(x == lo || x == hi ? z : x, 7) == 3;
                b.set(x, 1, z, "dark_oak_planks");
                b.fill(x, 2, z, x, 3, z, post ? "dark_oak_log" : "glass");
                b.set(x, 4, z, post ? "shroomlight" : "barrier");
                b.fill(x, 5, z, x, roof, z, "barrier");
            }
        for (int x = -9; x <= 9; x += 3)
            for (int z = -9; z <= 9; z += 3) b.light(x, 3, z, 15);
        return b;
    }
}
