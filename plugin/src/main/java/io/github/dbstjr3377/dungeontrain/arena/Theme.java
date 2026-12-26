package io.github.dbstjr3377.dungeontrain.arena;

/** 객차 한 줄의 재료. 스테이지마다 순서대로 돌아간다. 미끄럽거나 느려지거나 아픈 블록(얼음, 영혼 모래, 마그마)은 쓰지 않는다. */
record Theme(String floorA, String floorB, String aisle, String trim, String wall, String beam,
             String ceiling, String glass, String seat, String lamp, String lantern) {

    static final Theme[] ALL = {
        // 1등석: 나무와 붉은 카펫
        new Theme("spruce_planks", "stripped_spruce_wood", "red_wool", "dark_oak_planks", "stripped_oak_wood", "dark_oak_log",
                "dark_oak_planks", "glass", "mangrove_stairs", "shroomlight", "lantern"),
        // 화물칸: 돌과 철
        new Theme("smooth_stone", "polished_andesite", "light_gray_concrete", "gray_concrete", "stone_bricks", "iron_block",
                "gray_concrete", "gray_stained_glass", "polished_andesite_stairs", "sea_lantern", "lantern"),
        // 기관실: 구리와 벽돌
        new Theme("waxed_cut_copper", "waxed_exposed_cut_copper", "bricks", "waxed_copper_block", "terracotta", "waxed_oxidized_cut_copper",
                "brown_terracotta", "orange_stained_glass", "waxed_cut_copper_stairs", "ochre_froglight", "waxed_copper_lantern"),
        // 설원 열차
        new Theme("snow_block", "white_concrete", "light_blue_wool", "smooth_quartz", "calcite", "quartz_pillar",
                "light_blue_terracotta", "light_blue_stained_glass", "smooth_quartz_stairs", "sea_lantern", "soul_lantern"),
        // 숲에 묻힌 열차
        new Theme("mossy_stone_bricks", "stone_bricks", "moss_block", "mossy_cobblestone", "stripped_birch_wood", "oak_log",
                "oak_planks", "green_stained_glass", "mossy_cobblestone_stairs", "verdant_froglight", "lantern"),
        // 불타는 열차
        new Theme("polished_blackstone_bricks", "blackstone", "orange_terracotta", "nether_bricks", "crimson_planks", "polished_basalt",
                "nether_bricks", "orange_stained_glass", "nether_brick_stairs", "shroomlight", "lantern"),
        // 별빛 열차
        new Theme("end_stone_bricks", "end_stone", "purple_wool", "purpur_block", "purpur_block", "obsidian",
                "black_concrete", "purple_stained_glass", "purpur_stairs", "pearlescent_froglight", "soul_lantern"),
    };

    static int index(int stage) {
        return Math.floorMod(stage - 1, ALL.length);
    }

    Theme with(String wall, String beam, String glass, String lamp) {
        return new Theme(floorA, floorB, aisle, trim, wall, beam, ceiling, glass, seat, lamp, lantern);
    }
}
