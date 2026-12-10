package com.candymatch.engine;

import com.candymatch.model.Models.*;

import java.util.*;

/**
 * Handcrafted 20-level Candy Crush Saga mission catalog featuring varied classic objectives:
 * Target Score, Jelly Clearing (single & double layer), Candy Orders, Ingredient Drops,
 * Sugar Frosting Blockers, Crafting Missions, and Mixed Challenge Levels.
 */
public final class LevelCatalog {

    private static final int R = 8, C = 8;
    private static final List<LevelBlueprint> LEVELS = buildAll();

    private LevelCatalog() {}

    public static LevelBlueprint get(int level) {
        int idx = Math.max(1, Math.min(20, level)) - 1;
        return LEVELS.get(idx);
    }

    private static List<LevelBlueprint> buildAll() {
        List<LevelBlueprint> list = new ArrayList<>(20);

        // Level 1: Target Score (classic introduction)
        list.add(bp(1, "Sweet Start", "Score", "Reach 1,300 points",
                List.of(new LevelTask("SCORE", null, "Reach Score", "", 1300)),
                empty(), empty(), List.of()));

        // Level 2: Clear the Jelly (center 4x4 single jelly)
        int[][] j2 = rect(2, 5, 2, 5, 1);
        list.add(bp(2, "Jelly Square", "Jelly", "Clear 16 Jelly tiles",
                List.of(new LevelTask("JELLY", null, "Clear Jelly", "", sum(j2))),
                j2, empty(), List.of()));

        // Level 3: Candy Order (collect two colors)
        list.add(bp(3, "Berry Harvest", "Order", "Collect 16 🍓 & 16 🫐",
                List.of(
                        new LevelTask("COLLECT_CANDY", "red", "Red Berry", "🍓", 16),
                        new LevelTask("COLLECT_CANDY", "blue", "Blueberry", "🫐", 16)
                ),
                empty(), empty(), List.of()));

        // Level 4: Drop Ingredients (classic Cherry Drop)
        list.add(bp(4, "Cherry Drop", "Drop", "Drop 2 🍒 to bottom",
                List.of(new LevelTask("DROP_INGREDIENT", "ing_cherry", "Drop Cherries", "🍒", 2)),
                empty(), empty(), List.of("ing_cherry", "ing_cherry")));

        // Level 5: Sugar Frosting Wall
        int[][] f5 = empty();
        for (int c = 0; c < C; c++) f5[4][c] = 1;
        list.add(bp(5, "Sugar Wall", "Frosting", "Break 8 Frosting blocks",
                List.of(new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f5))),
                empty(), f5, List.of()));

        // Level 6: Craft & Collect
        list.add(bp(6, "Ruby Kitchen", "Order", "Craft 2 🔻 & 18 🍋",
                List.of(
                        new LevelTask("CRAFT_SYNTH", "syn_ruby", "Craft Ruby", "🔻", 2),
                        new LevelTask("COLLECT_CANDY", "yellow", "Lemon Yellow", "🍋", 18)
                ),
                empty(), empty(), List.of()));

        // Level 7: Diamond Jelly (with double-layer core!)
        int[][] j7 = empty();
        for (int r = 1; r <= 6; r++) {
            for (int c = 1; c <= 6; c++) {
                int dist = Math.abs(r * 2 - 7) + Math.abs(c * 2 - 7);
                if (dist <= 4) j7[r][c] = dist <= 2 ? 2 : 1;
            }
        }
        list.add(bp(7, "Crystal Diamond", "Jelly", "Clear " + sum(j7) + " Jelly layers",
                List.of(new LevelTask("JELLY", null, "Clear Jelly", "", sum(j7))),
                j7, empty(), List.of()));

        // Level 8: Double Ingredient Delivery
        list.add(bp(8, "Orchard Delivery", "Drop", "Drop 2 🍒 & 1 🌰",
                List.of(
                        new LevelTask("DROP_INGREDIENT", "ing_cherry", "Drop Cherries", "🍒", 2),
                        new LevelTask("DROP_INGREDIENT", "ing_nut", "Drop Hazelnut", "🌰", 1)
                ),
                empty(), empty(), List.of("ing_cherry", "ing_nut", "ing_cherry")));

        // Level 9: Striped Candy Challenge
        list.add(bp(9, "Striped Rush", "Order", "Make 2 Striped & 20 🍏",
                List.of(
                        new LevelTask("MAKE_STRIPED", null, "Striped Candies", "", 2),
                        new LevelTask("COLLECT_CANDY", "green", "Apple Green", "🍏", 20)
                ),
                empty(), empty(), List.of()));

        // Level 10: Frosted Jelly Vault (Mixed!)
        int[][] j10 = rect(2, 5, 2, 5, 1);
        int[][] f10 = empty();
        f10[1][2] = 1; f10[1][5] = 1; f10[6][2] = 1; f10[6][5] = 1;
        f10[2][1] = 1; f10[5][1] = 1; f10[2][6] = 1; f10[5][6] = 1;
        list.add(bp(10, "Frosted Vault", "Mixed", "Break 8 Frosting & 16 Jelly",
                List.of(
                        new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f10)),
                        new LevelTask("JELLY", null, "Clear Jelly", "", sum(j10))
                ),
                j10, f10, List.of()));

        // Level 11: Citrus Trio Order
        list.add(bp(11, "Citrus Trio", "Order", "Collect 16 🍊, 16 🍋, 16 🍇",
                List.of(
                        new LevelTask("COLLECT_CANDY", "orange", "Orange Citrus", "🍊", 16),
                        new LevelTask("COLLECT_CANDY", "yellow", "Lemon Yellow", "🍋", 16),
                        new LevelTask("COLLECT_CANDY", "purple", "Grape Purple", "🍇", 16)
                ),
                empty(), empty(), List.of()));

        // Level 12: Four Corners Double Jelly
        int[][] j12 = empty();
        int[][] corners = {{0, 0}, {0, 1}, {1, 0}, {0, 6}, {0, 7}, {1, 7}, {6, 0}, {7, 0}, {7, 1}, {6, 7}, {7, 6}, {7, 7}};
        for (int[] p : corners) j12[p[0]][p[1]] = 2;
        list.add(bp(12, "Four Corners", "Jelly", "Clear " + sum(j12) + " double Jelly",
                List.of(new LevelTask("JELLY", null, "Clear Jelly", "", sum(j12))),
                j12, empty(), List.of()));

        // Level 13: Frosting Chutes (Break blockers + Drop Cherries)
        int[][] f13 = empty();
        f13[4][1] = 1; f13[4][2] = 1; f13[4][3] = 1; f13[4][4] = 1; f13[4][5] = 1; f13[4][6] = 1;
        list.add(bp(13, "Icy Chutes", "Mixed", "Break 6 Frosting & drop 2 🍒",
                List.of(
                        new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f13)),
                        new LevelTask("DROP_INGREDIENT", "ing_cherry", "Drop Cherries", "🍒", 2)
                ),
                empty(), f13, List.of("ing_cherry", "ing_cherry")));

        // Level 14: Amethyst Forge
        list.add(bp(14, "Amethyst Forge", "Order", "Craft 2 🔮 & 2 Striped",
                List.of(
                        new LevelTask("CRAFT_SYNTH", "syn_amethyst", "Craft Amethyst", "🔮", 2),
                        new LevelTask("MAKE_STRIPED", null, "Striped Candies", "", 2)
                ),
                empty(), empty(), List.of()));

        // Level 15: Checkerboard Jelly
        int[][] j15 = empty();
        for (int r = 1; r <= 6; r++) {
            for (int c = 1; c <= 6; c++) {
                if ((r + c) % 2 == 0) j15[r][c] = 1;
            }
        }
        list.add(bp(15, "Checkerboard", "Jelly", "Clear " + sum(j15) + " Jelly tiles",
                List.of(new LevelTask("JELLY", null, "Clear Jelly", "", sum(j15))),
                j15, empty(), List.of()));

        // Level 16: Color Bomb Hunt
        list.add(bp(16, "Prism Burst", "Order", "Make 1 🌈 & collect 22 🍓",
                List.of(
                        new LevelTask("MAKE_BOMB", null, "Color Bomb", "🌈", 1),
                        new LevelTask("COLLECT_CANDY", "red", "Red Berry", "🍓", 22)
                ),
                empty(), empty(), List.of()));

        // Level 17: Thick Icing Fortress (2-layer frosting!)
        int[][] f17 = empty();
        f17[2][3] = 2; f17[2][4] = 2; f17[3][2] = 1; f17[3][5] = 1;
        f17[4][2] = 1; f17[4][5] = 1; f17[5][3] = 2; f17[5][4] = 2;
        list.add(bp(17, "Icing Fortress", "Frosting", "Break 8 thick Frosting",
                List.of(new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f17))),
                empty(), f17, List.of()));

        // Level 18: Grand Harvest (Drop both ingredients past Frosting)
        int[][] f18 = empty();
        f18[3][2] = 1; f18[3][5] = 1; f18[5][1] = 1; f18[5][3] = 1; f18[5][4] = 1; f18[5][6] = 1;
        list.add(bp(18, "Grand Harvest", "Mixed", "Drop 2 🍒 & 1 🌰 past Frosting",
                List.of(
                        new LevelTask("DROP_INGREDIENT", "ing_cherry", "Drop Cherries", "🍒", 2),
                        new LevelTask("DROP_INGREDIENT", "ing_nut", "Drop Hazelnut", "🌰", 1),
                        new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f18))
                ),
                empty(), f18, List.of("ing_cherry", "ing_nut", "ing_cherry")));

        // Level 19: Crystal Chamber
        int[][] j19 = rect(2, 5, 2, 5, 1);
        list.add(bp(19, "Crystal Chamber", "Mixed", "Clear 16 Jelly & craft 2 🔻",
                List.of(
                        new LevelTask("JELLY", null, "Clear Jelly", "", sum(j19)),
                        new LevelTask("CRAFT_SYNTH", "syn_ruby", "Craft Ruby", "🔻", 2)
                ),
                j19, empty(), List.of()));

        // Level 20: Grand Finale (Score/Jelly/Frosting/Drop balanced for 20 moves)
        int[][] j20 = empty();
        for (int r = 2; r <= 4; r++) for (int c = 2; c <= 5; c++) j20[r][c] = 1; // 12 jelly
        int[][] f20 = empty();
        f20[5][1] = 1; f20[5][2] = 1; f20[5][5] = 1; f20[5][6] = 1; // 4 frosting
        list.add(bp(20, "Grand Finale", "Mixed", "12 Jelly, 4 Frosting & 2 🍒",
                List.of(
                        new LevelTask("JELLY", null, "Clear Jelly", "", sum(j20)),
                        new LevelTask("FROSTING", null, "Break Frosting", "", countPos(f20)),
                        new LevelTask("DROP_INGREDIENT", "ing_cherry", "Drop Cherries", "🍒", 2)
                ),
                j20, f20, List.of("ing_cherry", "ing_cherry")));

        return list;
    }

    private static LevelBlueprint bp(
            int level, String title, String modeTag, String summary,
            List<LevelTask> tasks, int[][] jelly, int[][] frosting, List<String> ingredients
    ) {
        LevelConfig cfg = LevelConfig.forLevel(level);
        return new LevelBlueprint(level, title, modeTag, summary, cfg.target(), cfg.moves(), tasks, jelly, frosting, ingredients);
    }

    private static int[][] empty() {
        return new int[R][C];
    }

    private static int[][] rect(int r1, int r2, int c1, int c2, int val) {
        int[][] g = new int[R][C];
        for (int r = r1; r <= r2; r++) {
            for (int c = c1; c <= c2; c++) {
                g[r][c] = val;
            }
        }
        return g;
    }

    private static int sum(int[][] g) {
        int s = 0;
        for (int[] row : g) for (int v : row) s += v;
        return s;
    }

    private static int countPos(int[][] g) {
        int s = 0;
        for (int[] row : g) for (int v : row) if (v > 0) s++;
        return s;
    }

    public static int[][] copyMatrix(int[][] src) {
        int[][] out = new int[R][C];
        for (int r = 0; r < R; r++) {
            System.arraycopy(src[r], 0, out[r], 0, C);
        }
        return out;
    }
}
