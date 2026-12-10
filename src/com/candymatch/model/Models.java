package com.candymatch.model;

import java.util.*;

/**
 * Core domain records and DTOs for the Candy Match Saga Java engine.
 */
public final class Models {

    private Models() {}

    public record Pos(int r, int c) {
        public int key(int cols) { return r * cols + c; }
        public List<Integer> toList() { return List.of(r, c); }
    }

    public record Run(String type, String dir, List<Pos> cells) {}

    public record ClearEvent(String kind, int size, Formula formula, String type, int combo) {
        public ClearEvent withCombo(int c) {
            return new ClearEvent(kind, size, formula, type, c);
        }
    }

    public record Spawn(int r, int c, Tile tile) {}

    public record ClearPlan(
            Set<Integer> clear,
            List<Spawn> spawns,
            List<ClearEvent> events,
            Set<String> types,
            int base,
            Set<Integer> frostingHits,
            List<Map<String, Object>> beams
    ) {
        public ClearPlan(Set<Integer> clear, List<Spawn> spawns, List<ClearEvent> events, Set<String> types, int base) {
            this(clear, spawns, events, types, base, Collections.emptySet(), Collections.emptyList());
        }
    }

    public record ApplyResult(int[][] fall, Set<Integer> born) {}

    public record MoveSimulation(
            Pos a,
            Pos b,
            int score,
            int combo,
            int specials,
            int synth,
            Set<String> types
    ) {}

    public record WorthResult(boolean ok, List<String> reasons, double ratio, int fair) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("ok", ok);
            m.put("reasons", reasons);
            m.put("ratio", Math.round(ratio * 100.0) / 100.0);
            m.put("fair", fair);
            return m;
        }
    }

    /**
     * A single mission task inside a level (Score, Jelly, Frosting, Candy Order, Craft, Special, or Ingredient Drop).
     */
    public static final class LevelTask {
        public final String kind;   // SCORE, JELLY, FROSTING, COLLECT_CANDY, CRAFT_SYNTH, MAKE_STRIPED, MAKE_BOMB, DROP_INGREDIENT
        public final String item;   // candy id or ingredient id (optional)
        public final String label;
        public final String icon;
        public final int target;
        public int progress;

        public LevelTask(String kind, String item, String label, String icon, int target) {
            this.kind = kind;
            this.item = item;
            this.label = label;
            this.icon = icon;
            this.target = target;
            this.progress = 0;
        }

        public LevelTask copy() {
            LevelTask t = new LevelTask(kind, item, label, icon, target);
            t.progress = this.progress;
            return t;
        }

        public boolean done() {
            return progress >= target;
        }

        public int remaining() {
            return Math.max(0, target - progress);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", kind);
            m.put("item", item);
            m.put("label", label);
            m.put("icon", icon);
            m.put("target", target);
            m.put("progress", Math.min(progress, target));
            m.put("remaining", remaining());
            m.put("done", done());
            return m;
        }
    }

    public record LevelBlueprint(
            int level,
            String title,
            String modeTag,          // Score, Jelly, Order, Drop, Frosting, Mixed
            String summary,
            int targetScore,
            int moves,
            List<LevelTask> tasks,
            int[][] jellyLayout,     // 8x8 layers (0, 1, 2)
            int[][] frostingLayout,  // 8x8 hp (0, 1, 2)
            List<String> ingredientQueue
    ) {
        public boolean hasDropChutes() {
            return ingredientQueue != null && !ingredientQueue.isEmpty();
        }
    }

    public record LevelConfig(int level, int target, int moves) {
        public static LevelConfig forLevel(int n) {
            int lvl = Math.max(1, Math.min(20, n));
            return new LevelConfig(lvl, 1300 + 300 * (lvl - 1), 24 - (lvl - 1) / 4);
        }

        public Map<String, Object> toMap(int stars) {
            LevelBlueprint bp = com.candymatch.engine.LevelCatalog.get(level);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("level", level);
            m.put("target", target);
            m.put("moves", moves);
            m.put("stars", stars);
            m.put("title", bp.title());
            m.put("modeTag", bp.modeTag());
            m.put("summary", bp.summary());
            return m;
        }
    }

    public record ResolutionStep(
            List<List<Map<String, Object>>> popGrid,
            List<Integer> pop,
            List<Integer> frostingHits,
            List<Map<String, Object>> beams,
            int[][] jellyBefore,
            String floatText,
            int floatRow,
            int floatCol,
            String callout,
            String sfx,
            int combo,
            List<String> logs,
            Map<String, Object> hud,
            List<List<Map<String, Object>>> afterGrid,
            int[][] jellyAfter,
            int[][] fall,
            List<Integer> born
    ) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("popGrid", popGrid);
            m.put("pop", pop);
            m.put("frostingHits", frostingHits);
            m.put("beams", beams);
            m.put("jellyBefore", jellyBefore);
            m.put("floatText", floatText);
            m.put("floatRow", floatRow);
            m.put("floatCol", floatCol);
            m.put("callout", callout);
            m.put("sfx", sfx);
            m.put("combo", combo);
            m.put("logs", logs);
            m.put("hud", hud);
            m.put("afterGrid", afterGrid);
            m.put("jellyAfter", jellyAfter);
            m.put("fall", fall);
            m.put("born", born);
            return m;
        }
    }

    public record ResolveOutcome(
            List<ClearEvent> events,
            int gained,
            int combo,
            List<ResolutionStep> steps
    ) {}
}
