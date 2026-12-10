package com.candymatch.engine;

import com.candymatch.model.*;
import com.candymatch.model.Models.*;
import com.candymatch.util.JsonUtil;

import java.text.NumberFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-level Game Service orchestrating sessions, swaps, cascades, level tasks
 * (Score, Jelly, Candy Orders, Ingredient Drops, Sugar Frosting), AI turns,
 * synthesis creation, custom rules, levels, and analytics.
 */
public final class GameService {

    private final CandyRegistry registry;
    private final BoardEngine board;
    private final RuleEngine ruleEngine;
    private final WorthEvaluator worthEvaluator;
    private final AiEngine aiEngine;
    private final AnalyticsService analytics;
    private final CommunityService community;
    private final Map<String, GameSession> sessions = new ConcurrentHashMap<>();

    public GameService(CandyRegistry registry) {
        this.registry = registry;
        this.board = new BoardEngine(registry);
        this.ruleEngine = new RuleEngine(registry);
        this.worthEvaluator = new WorthEvaluator(registry);
        this.aiEngine = new AiEngine(registry, board);
        this.analytics = new AnalyticsService(registry);
        this.community = new CommunityService(registry);
    }

    public CandyRegistry getRegistry() { return registry; }
    public BoardEngine getBoard() { return board; }
    public WorthEvaluator getWorthEvaluator() { return worthEvaluator; }
    public AiEngine getAiEngine() { return aiEngine; }
    public AnalyticsService getAnalytics() { return analytics; }
    public CommunityService getCommunity() { return community; }

    public synchronized Map<String, Object> getCommunityData() {
        return community.getCommunityData();
    }

    public synchronized Map<String, Object> submitRating(String name, int stars, String comment) {
        return community.submitRating(name, stars, comment);
    }

    public synchronized Map<String, Object> getConfig() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sound", registry.isSoundEnabled());
        out.put("icons", CandyRegistry.ICONS);
        out.put("baseIds", CandyRegistry.BASE_IDS);
        out.put("candies", serializeCandies());
        out.put("formulas", serializeFormulas());
        out.put("rules", serializeRules());
        out.put("levels", getLevelsList());
        return out;
    }

    public synchronized List<Map<String, Object>> getLevelsList() {
        Map<Integer, Integer> cleared = registry.getClearedLevels();
        List<Map<String, Object>> levels = new ArrayList<>(20);
        for (int n = 1; n <= 20; n++) {
            levels.add(LevelConfig.forLevel(n).toMap(cleared.getOrDefault(n, 0)));
        }
        return levels;
    }

    public synchronized Map<String, Object> setSound(boolean enabled) {
        registry.setSoundEnabled(enabled);
        return JsonUtil.mapOf("sound", registry.isSoundEnabled());
    }

    public synchronized Map<String, Object> startGame(String rawName, String mode, int level, String prevSessionId) {
        if (prevSessionId != null && !prevSessionId.isBlank()) {
            abandonSession(prevSessionId);
        }
        String name = (rawName == null ? "" : rawName).trim().replace("<", "").replace(">", "");
        if (name.isEmpty()) name = "Player1";
        if (name.length() > 20) name = name.substring(0, 20);
        if (level < 1 || level > 20) level = 1;

        LevelBlueprint bp = LevelCatalog.get(level);
        GameSession s = new GameSession(name, mode, level);
        s.grid = board.genBoard(bp, s.pendingIngredients);

        String intro = "PLAYER_VS_AI".equals(s.mode)
                ? "Level " + s.level + " (" + s.levelTitle + ") — " + s.levelSummary + " vs Opponent."
                : "Level " + s.level + " (" + s.levelTitle + ") — " + s.levelSummary + " in " + s.movesLeft + " moves.";
        s.addLog(intro);
        sessions.put(s.id, s);
        analytics.persistSession(s);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("session", serializeSession(s));
        resp.put("config", getConfig());
        return resp;
    }

    public synchronized Map<String, Object> abandonSession(String sessionId) {
        GameSession s = sessions.get(sessionId);
        if (s != null && !s.over && s.player.moves > 0 && "IN_PROGRESS".equals(s.status)) {
            s.status = "ABANDONED";
            analytics.persistSession(s);
        }
        return JsonUtil.mapOf("ok", true);
    }

    public synchronized Map<String, Object> playerSwap(String sessionId, int r1, int c1, int r2, int c2) {
        GameSession s = requireSession(sessionId);
        if (s.over || !"player".equals(s.turn)) {
            return JsonUtil.mapOf("ignored", true, "session", serializeSession(s));
        }

        Pos a = new Pos(r1, c1);
        Pos b = new Pos(r2, c2);
        if (!BoardEngine.inBounds(r1, c1) || !BoardEngine.inBounds(r2, c2) || !BoardEngine.isAdjacent(a, b)) {
            throw new IllegalArgumentException("Swap coordinates must be adjacent cells inside the 8x8 board.");
        }

        Tile ta = s.grid[r1][c1];
        Tile tb = s.grid[r2][c2];
        if (ta == null || tb == null || ta.isFrosting() || tb.isFrosting()) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("valid", false);
            out.put("blocked", true);
            out.put("swappedGrid", BoardEngine.serializeGrid(s.grid));
            out.put("shake", List.of(a.key(BoardEngine.COLS), b.key(BoardEngine.COLS)));
            out.put("subbar", "Frosting blocks cannot move. Make a match next to them to break them.");
            out.put("session", serializeSession(s));
            return out;
        }

        ClearPlan plan = board.trySwap(s.grid, a, b);

        // Temporarily perform swap to capture swappedGrid
        s.grid[r1][c1] = tb;
        s.grid[r2][c2] = ta;
        List<List<Map<String, Object>>> swappedGrid = BoardEngine.serializeGrid(s.grid);

        if (plan == null) {
            s.player.invalid++;
            // Revert swap
            s.grid[r1][c1] = ta;
            s.grid[r2][c2] = tb;
            analytics.persistSession(s);

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("valid", false);
            out.put("swappedGrid", swappedGrid);
            out.put("shake", List.of(a.key(BoardEngine.COLS), b.key(BoardEngine.COLS)));
            out.put("subbar", "No match found. Match 3 or more identical candies — no move used.");
            out.put("session", serializeSession(s));
            return out;
        }

        s.player.valid++;
        s.player.moves++;
        s.movesLeft--;

        ResolveOutcome outcome = resolve(s, "player", a, b);
        aiEngine.learnFrom(s, ta, tb, outcome.events(), outcome.combo());

        boolean targetReachedModal = false;
        String targetToast = null;
        if (s.allTasksComplete() && !s.cleared) {
            s.cleared = true;
            if ("PLAYER_ONLY".equals(s.mode)) {
                markCleared(s);
                targetReachedModal = true;
            } else {
                s.addLog("Level goals completed! Keep scoring to beat the opponent.");
                targetToast = "Level goals completed!";
            }
        }

        boolean reshuffled = ensurePlayable(s);
        List<List<Map<String, Object>>> reshuffledGrid = reshuffled ? BoardEngine.serializeGrid(s.grid) : null;

        boolean needsAiTurn = false;
        Map<String, Object> endResult = null;

        if ("PLAYER_VS_AI".equals(s.mode)) {
            s.turn = "ai";
            needsAiTurn = true;
        } else if (!targetReachedModal && s.movesLeft <= 0) {
            endResult = endLevel(s);
        }

        analytics.persistSession(s);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("valid", true);
        out.put("swappedGrid", swappedGrid);
        out.put("steps", outcome.steps().stream().map(ResolutionStep::toMap).toList());
        out.put("reshuffled", reshuffled);
        if (reshuffled) out.put("reshuffledGrid", reshuffledGrid);
        out.put("targetReachedModal", targetReachedModal);
        out.put("targetToast", targetToast);
        out.put("needsAiTurn", needsAiTurn);
        out.put("endResult", endResult);
        out.put("session", serializeSession(s));
        out.put("levels", getLevelsList());
        return out;
    }

    public synchronized Map<String, Object> keepPlaying(String sessionId) {
        GameSession s = requireSession(sessionId);
        Map<String, Object> endResult = null;
        if (!s.over && s.movesLeft <= 0) {
            endResult = endLevel(s);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("endResult", endResult);
        out.put("session", serializeSession(s));
        return out;
    }

    public synchronized Map<String, Object> aiTurn(String sessionId) {
        GameSession s = requireSession(sessionId);
        if (s.over || !"PLAYER_VS_AI".equals(s.mode)) {
            return JsonUtil.mapOf("ignored", true, "session", serializeSession(s));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        MoveSimulation move = aiEngine.pickAIMove(s);
        if (move == null) {
            boolean reshuffled = ensurePlayable(s);
            s.turn = "player";
            Map<String, Object> endResult = s.movesLeft <= 0 ? endLevel(s) : null;
            out.put("noMove", true);
            out.put("reshuffled", reshuffled);
            out.put("endResult", endResult);
            out.put("session", serializeSession(s));
            return out;
        }

        Pos a = move.a();
        Pos b = move.b();
        Tile ta = s.grid[a.r()][a.c()];
        Tile tb = s.grid[b.r()][b.c()];
        String icA = tileIcon(ta);
        String icB = tileIcon(tb);

        String swapLog = "Opponent (Lv " + aiEngine.aiLevel(s) + ") swapped " + icA + " and " + icB;
        s.addLog(swapLog);

        int beforeScore = s.ai.score;
        // Perform swap
        s.grid[a.r()][a.c()] = tb;
        s.grid[b.r()][b.c()] = ta;
        List<List<Map<String, Object>>> swappedGrid = BoardEngine.serializeGrid(s.grid);

        s.ai.valid++;
        s.ai.moves++;

        ResolveOutcome outcome = resolve(s, "ai", a, b);
        String scoreLog = "Opponent scored +" + fmtNum(s.ai.score - beforeScore) + " pts";
        s.addLog(scoreLog);

        boolean reshuffled = ensurePlayable(s);
        List<List<Map<String, Object>>> reshuffledGrid = reshuffled ? BoardEngine.serializeGrid(s.grid) : null;

        s.turn = "player";
        Map<String, Object> endResult = null;
        if (s.movesLeft <= 0) {
            endResult = endLevel(s);
        }

        analytics.persistSession(s);

        out.put("aiMove", List.of(a.toList(), b.toList()));
        out.put("swapLog", swapLog);
        out.put("scoreLog", scoreLog);
        out.put("swappedGrid", swappedGrid);
        out.put("steps", outcome.steps().stream().map(ResolutionStep::toMap).toList());
        out.put("reshuffled", reshuffled);
        if (reshuffled) out.put("reshuffledGrid", reshuffledGrid);
        out.put("endResult", endResult);
        out.put("session", serializeSession(s));
        out.put("levels", getLevelsList());
        return out;
    }

    public synchronized Map<String, Object> requestHint(String sessionId) {
        GameSession s = requireSession(sessionId);
        if (s.over || !"player".equals(s.turn)) {
            return JsonUtil.mapOf("found", false, "message", "Cannot request hint right now.");
        }
        MoveSimulation best = aiEngine.bestHint(s);
        if (best == null) {
            return JsonUtil.mapOf("found", false, "message", "No valid moves.");
        }
        s.hints++;
        Tile ta = s.grid[best.a().r()][best.a().c()];
        Tile tb = s.grid[best.b().r()][best.b().c()];
        String logMsg = "Hint: swap " + tileIcon(ta)
                + " (row " + (best.a().r() + 1) + ", col " + (best.a().c() + 1) + ") with "
                + tileIcon(tb)
                + " (row " + (best.b().r() + 1) + ", col " + (best.b().c() + 1) + ") for ~"
                + best.score() + " pts";
        s.addLog(logMsg);
        analytics.persistSession(s);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("found", true);
        out.put("hint", List.of(best.a().toList(), best.b().toList()));
        out.put("score", best.score());
        out.put("log", logMsg);
        out.put("subbar", "Suggested move highlighted on the board (~+" + best.score() + " pts).");
        out.put("session", serializeSession(s));
        return out;
    }

    public synchronized Map<String, Object> evaluateWorth(String type, String id) {
        return worthEvaluator.evaluateBookItem(type, id);
    }

    public synchronized Map<String, Object> checkFormula(String name, List<String> ing, Integer pts) {
        WorthResult v = worthEvaluator.worthFormula("syn_preview", name, ing, pts, null);
        return JsonUtil.mapOf("verdict", v.toMap());
    }

    public synchronized Map<String, Object> addFormula(String sessionId, String name, String icon, List<String> ing, Integer pts) {
        String id = "syn_" + Long.toString(System.currentTimeMillis(), 36);
        WorthResult v = worthEvaluator.worthFormula(id, name, ing, pts, null);
        if (!v.ok()) {
            return JsonUtil.mapOf("ok", false, "verdict", v.toMap());
        }
        Formula f = new Formula(id, name.trim(), icon == null || icon.isBlank() ? "💎" : icon, new ArrayList<>(ing), pts, false);
        registry.addCustomFormula(f);

        GameSession s = sessionId != null ? sessions.get(sessionId) : null;
        if (s != null) {
            List<String> icons = new ArrayList<>();
            for (String cid : f.ingredients()) {
                CandyType c = registry.getCandy(cid);
                icons.add(c != null ? c.icon() : "?");
            }
            s.addLog("New recipe: " + String.join(" + ", icons) + " → " + f.icon() + " " + f.name() + " (+" + f.pts() + " pts)");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("verdict", v.toMap());
        out.put("formula", f.toMap());
        out.put("config", getConfig());
        if (s != null) out.put("session", serializeSession(s));
        return out;
    }

    public synchronized Map<String, Object> checkRule(String name, String trigKind, int trigN, String rewKind, Integer rewVal) {
        WorthResult v = worthEvaluator.worthRule(name, trigKind, trigN, rewKind, rewVal, null);
        return JsonUtil.mapOf("verdict", v.toMap());
    }

    public synchronized Map<String, Object> addRule(
            String sessionId,
            String name,
            String trigKind,
            String trigCandy,
            int trigN,
            String rewKind,
            Integer rewVal
    ) {
        WorthResult v = worthEvaluator.worthRule(name, trigKind, trigN, rewKind, rewVal, null);
        if (!v.ok()) {
            return JsonUtil.mapOf("ok", false, "verdict", v.toMap());
        }
        String id = "r_" + Long.toString(System.currentTimeMillis(), 36);
        String cleanCandy = (trigCandy == null || trigCandy.isBlank()) ? null : trigCandy;
        GameRule rule = new GameRule(
                id,
                name.trim(),
                new GameRule.Trigger(trigKind, cleanCandy, trigN),
                new GameRule.Reward(rewKind, rewVal),
                false
        );
        registry.addCustomRule(rule);

        GameSession s = sessionId != null ? sessions.get(sessionId) : null;
        if (s != null) {
            s.addLog("New bonus rule active: " + rule.name());
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("verdict", v.toMap());
        out.put("rule", rule.toMap());
        out.put("config", getConfig());
        if (s != null) out.put("session", serializeSession(s));
        return out;
    }

    public synchronized Map<String, Object> getDashboard(String sessionId) {
        GameSession s = requireSession(sessionId);
        return analytics.buildDashboard(s);
    }

    public synchronized Map<String, Object> exportData(String sessionId, String format) {
        GameSession s = sessionId != null ? sessions.get(sessionId) : null;
        List<Map<String, Object>> rows = analytics.allRows(s);
        if (rows.isEmpty()) {
            throw new IllegalStateException("There is no gameplay data to export yet.");
        }
        String fmt = "json".equalsIgnoreCase(format) ? "json" : "csv";
        String content = "csv".equals(fmt) ? analytics.toCsv(rows) : analytics.toExportJson(rows);
        return JsonUtil.mapOf(
                "format", fmt,
                "filename", "player_game_data." + fmt,
                "rowCount", rows.size(),
                "content", content
        );
    }

    private ResolveOutcome resolve(GameSession s, String actor, Pos a, Pos b) {
        PlayerStats stats = s.statsFor(actor);
        ClearPlan plan = board.planClear(s.grid, "swap", a, b);
        int combo = 0;
        int gained = 0;
        List<ClearEvent> allEvents = new ArrayList<>();
        List<ResolutionStep> steps = new ArrayList<>();

        while (true) {
            if (plan != null && !plan.clear().isEmpty()) {
                combo++;
                int mult = Math.min(combo, 5);
                int pts = plan.base() * mult;
                stats.score += pts;
                gained += pts;
                stats.maxCombo = Math.max(stats.maxCombo, mult);

                List<String> stepLogs = new ArrayList<>();
                boolean hasSynth = false;

                for (ClearEvent ev : plan.events()) {
                    allEvents.add(ev.withCombo(combo));
                    stats.incrementMatch(ev.size());
                    if ("synth".equals(ev.kind())) {
                        hasSynth = true;
                        CandyType ct = registry.getCandy(ev.type());
                        String msg = "Crafted "
                                + (ct != null ? ct.icon() + " " + ct.name() : ev.type())
                                + " (+" + ev.formula().pts() + " pts)";
                        s.addLog(msg);
                        stepLogs.add(msg);
                    }
                    ruleEngine.applyRules(s, actor, ev, combo, stepLogs);
                }
                if (combo >= 2) {
                    ruleEngine.applyRules(s, actor, null, combo, stepLogs);
                    String cMsg = "Cascade x" + combo + "!";
                    s.addLog(cMsg);
                    stepLogs.add(cMsg);
                }

                List<List<Map<String, Object>>> popGrid = BoardEngine.serializeGrid(s.grid);
                int[][] jellyBefore = LevelCatalog.copyMatrix(s.jelly);

                // Update task progress BEFORE grid clears tiles
                recordPlanTaskProgress(s, actor, plan);

                List<Integer> popList = new ArrayList<>(plan.clear());
                int mid = popList.get(popList.size() / 2);
                String floatText = "+" + fmtNum(pts) + (mult > 1 ? " x" + mult : "");
                String callout = comboCallout(combo);
                Map<String, Object> hudSnap = serializeHudSnapshot(s);

                ApplyResult applied = board.applyPlan(s.grid, plan, true, s.pendingIngredients, 2);
                List<List<Map<String, Object>>> afterGrid = BoardEngine.serializeGrid(s.grid);
                int[][] jellyAfter = LevelCatalog.copyMatrix(s.jelly);

                steps.add(new ResolutionStep(
                        popGrid,
                        popList,
                        new ArrayList<>(plan.frostingHits()),
                        plan.beams(),
                        jellyBefore,
                        floatText,
                        mid / BoardEngine.COLS,
                        mid % BoardEngine.COLS,
                        callout,
                        hasSynth ? "synth" : "match",
                        combo,
                        stepLogs,
                        hudSnap,
                        afterGrid,
                        jellyAfter,
                        applied.fall(),
                        new ArrayList<>(applied.born())
                ));
            }

            // Check for any ingredients that reached the bottom exit row!
            List<Map<String, Object>> delivered = board.findBottomIngredients(s.grid);
            if (!delivered.isEmpty()) {
                List<List<Map<String, Object>>> popGrid = BoardEngine.serializeGrid(s.grid);
                int[][] jellySnap = LevelCatalog.copyMatrix(s.jelly);
                List<Integer> popKeys = new ArrayList<>();
                List<String> stepLogs = new ArrayList<>();
                int bonusPts = delivered.size() * 500;
                stats.score += bonusPts;
                gained += bonusPts;

                for (Map<String, Object> item : delivered) {
                    int r = JsonUtil.asInt(item.get("r"), 7);
                    int c = JsonUtil.asInt(item.get("c"), 0);
                    String type = JsonUtil.asString(item.get("type"), "ing_cherry");
                    popKeys.add(r * BoardEngine.COLS + c);
                    s.grid[r][c] = null;
                    incrementTask(s, "DROP_INGREDIENT", type, 1);
                    String label = "ing_nut".equals(type) ? "🌰 Hazelnut" : "🍒 Cherry";
                    String msg = "Delivered " + label + " (+500 pts)!";
                    s.addLog(msg);
                    stepLogs.add(msg);
                }
                syncScoreTask(s);

                int midKey = popKeys.get(popKeys.size() / 2);
                Map<String, Object> hudSnap = serializeHudSnapshot(s);
                int[][] fall = board.applyGravityAndRefill(s.grid, true, null, s.pendingIngredients, s.countActiveIngredients(), 2);
                List<List<Map<String, Object>>> afterGrid = BoardEngine.serializeGrid(s.grid);

                steps.add(new ResolutionStep(
                        popGrid,
                        popKeys,
                        Collections.emptyList(),
                        Collections.emptyList(),
                        jellySnap,
                        "+" + fmtNum(bonusPts),
                        midKey / BoardEngine.COLS,
                        midKey % BoardEngine.COLS,
                        "Delivered!",
                        "synth",
                        Math.max(1, combo),
                        stepLogs,
                        hudSnap,
                        afterGrid,
                        jellySnap,
                        fall,
                        Collections.emptyList()
                ));

                plan = board.planClear(s.grid, "cascade", null, null);
                continue;
            }

            plan = board.planClear(s.grid, "cascade", null, null);
            if (plan.clear().isEmpty()) break;
        }

        return new ResolveOutcome(allEvents, gained, combo, steps);
    }

    private void recordPlanTaskProgress(GameSession s, String actor, ClearPlan plan) {
        // Jelly clears (shared board)
        int jellyCleared = 0;
        for (int k : plan.clear()) {
            int r = k / BoardEngine.COLS, c = k % BoardEngine.COLS;
            if (s.jelly[r][c] > 0) {
                s.jelly[r][c]--;
                jellyCleared++;
            }
            Tile t = s.grid[r][c];
            if (t != null && "player".equals(actor)) {
                incrementTask(s, "COLLECT_CANDY", t.type(), 1);
            }
        }
        if (jellyCleared > 0) {
            incrementTask(s, "JELLY", null, jellyCleared);
        }

        // Frosting blocks shattered (hp == 1 before this hit)
        int frostingBroken = 0;
        for (int k : plan.frostingHits()) {
            Tile f = s.grid[k / BoardEngine.COLS][k % BoardEngine.COLS];
            if (f != null && f.isFrosting() && f.hp() <= 1) {
                frostingBroken++;
            }
        }
        if (frostingBroken > 0) {
            incrementTask(s, "FROSTING", null, frostingBroken);
        }

        // Crafted candies & specials
        if ("player".equals(actor)) {
            for (ClearEvent ev : plan.events()) {
                if ("synth".equals(ev.kind())) {
                    incrementTask(s, "CRAFT_SYNTH", ev.type(), 1);
                }
            }
            for (Spawn sp : plan.spawns()) {
                if (sp.tile().stripe() != null) {
                    incrementTask(s, "MAKE_STRIPED", null, 1);
                } else if (sp.tile().isBomb()) {
                    incrementTask(s, "MAKE_BOMB", null, 1);
                }
            }
        }

        syncScoreTask(s);
    }

    private void syncScoreTask(GameSession s) {
        for (LevelTask t : s.tasks) {
            if ("SCORE".equals(t.kind)) {
                t.progress = s.player.score;
            }
        }
    }

    private void incrementTask(GameSession s, String kind, String item, int delta) {
        for (LevelTask t : s.tasks) {
            if (!t.kind.equals(kind)) continue;
            if (t.item != null && !t.item.equals(item)) continue;
            t.progress += delta;
        }
    }

    private static String comboCallout(int combo) {
        if (combo >= 5) return "Divine!";
        if (combo == 4) return "Delicious!";
        if (combo == 3) return "Tasty!";
        if (combo == 2) return "Sweet!";
        return null;
    }

    private String tileIcon(Tile t) {
        if (t == null) return "🍬";
        if ("ing_cherry".equals(t.type())) return "🍒";
        if ("ing_nut".equals(t.type())) return "🌰";
        if (t.isFrosting()) return "🧊";
        CandyType c = registry.getCandy(t.type());
        return c != null ? c.icon() : "🍬";
    }

    private boolean ensurePlayable(GameSession s) {
        if (board.hasMoves(s.grid)) return false;
        s.addLog("No valid moves left. Board reshuffled.");
        board.reshuffleInPlace(s.grid);
        return true;
    }

    private void markCleared(GameSession s) {
        int stars = s.movesLeft >= s.totalMoves * 0.4 ? 3 : (s.movesLeft >= s.totalMoves * 0.15 ? 2 : 1);
        registry.recordClearedLevel(s.level, stars);
        s.status = "LEVEL_CLEARED";
        analytics.persistSession(s);
    }

    private Map<String, Object> endLevel(GameSession s) {
        s.over = true;
        boolean won = s.allTasksComplete();
        String icon, title, msg;
        if ("PLAYER_VS_AI".equals(s.mode)) {
            boolean beat = s.player.score > s.ai.score;
            boolean draw = s.player.score == s.ai.score;
            if (won) markCleared(s);
            s.status = won
                    ? (beat ? "WON_VS_AI" : draw ? "DRAW_TARGET_MET" : "TARGET_MET_AI_HIGHER")
                    : (beat ? "BEAT_AI_TARGET_MISSED" : "LOST");
            icon = beat ? "W" : draw ? "=" : "L";
            title = beat ? "You won the match!" : draw ? "It's a draw!" : "Opponent wins this round";
            msg = s.name + " " + fmtNum(s.player.score) + " vs Opponent " + fmtNum(s.ai.score)
                    + " · Level goal " + (won ? "completed" : "incomplete") + ".";
        } else {
            if (won) {
                markCleared(s);
                s.status = "LEVEL_CLEARED";
                icon = "W";
                title = "Level Cleared!";
            } else {
                s.status = "OUT_OF_MOVES";
                icon = "L";
                title = "Out of Moves";
            }
            msg = won
                    ? "Completed " + s.levelTitle + " with " + fmtNum(s.player.score) + " pts."
                    : "Goal not finished (" + s.levelSummary + "). Score: " + fmtNum(s.player.score) + ".";
        }
        analytics.persistSession(s);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("won", won);
        res.put("icon", icon);
        res.put("title", title);
        res.put("msg", msg);
        res.put("accuracy", s.player.accuracy());
        res.put("maxCombo", s.player.maxCombo);
        res.put("canNext", won && s.level < 20);
        return res;
    }

    private Map<String, Object> serializeCandies() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, CandyType> e : registry.getCandies().entrySet()) {
            out.put(e.getKey(), e.getValue().toMap());
        }
        return out;
    }

    private List<Map<String, Object>> serializeFormulas() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Formula f : registry.getFormulas()) {
            list.add(f.toMap());
        }
        return list;
    }

    private List<Map<String, Object>> serializeRules() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (GameRule r : registry.getRules()) {
            Map<String, Object> m = r.toMap();
            m.put("description", worthEvaluator.describeRulePlain(r));
            list.add(m);
        }
        return list;
    }

    private List<Map<String, Object>> serializeTasks(GameSession s) {
        List<Map<String, Object>> list = new ArrayList<>(s.tasks.size());
        for (LevelTask t : s.tasks) {
            list.add(t.toMap());
        }
        return list;
    }

    private Map<String, Object> serializeHudSnapshot(GameSession s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("movesLeft", s.movesLeft);
        m.put("player", s.player.toMap());
        m.put("ai", s.ai.toMap());
        m.put("aiPanel", aiEngine.aiPanelMap(s));
        m.put("tasks", serializeTasks(s));
        return m;
    }

    public Map<String, Object> serializeSession(GameSession s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id);
        m.put("name", s.name);
        m.put("mode", s.mode);
        m.put("level", s.level);
        m.put("levelTitle", s.levelTitle);
        m.put("levelModeTag", s.levelModeTag);
        m.put("levelSummary", s.levelSummary);
        m.put("target", s.target);
        m.put("movesLeft", s.movesLeft);
        m.put("totalMoves", s.totalMoves);
        m.put("turn", s.turn);
        m.put("over", s.over);
        m.put("cleared", s.cleared);
        m.put("status", s.status);
        m.put("hints", s.hints);
        m.put("hasDropChutes", s.hasDropChutes);
        m.put("tasks", serializeTasks(s));
        m.put("jelly", s.jelly);
        m.put("player", s.player.toMap());
        m.put("ai", s.ai.toMap());
        m.put("aiPanel", aiEngine.aiPanelMap(s));
        m.put("grid", BoardEngine.serializeGrid(s.grid));
        m.put("log", new ArrayList<>(s.log));
        return m;
    }

    private GameSession requireSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Missing sessionId");
        }
        GameSession s = sessions.get(sessionId);
        if (s == null) {
            throw new IllegalArgumentException("Session not found: " + sessionId);
        }
        return s;
    }

    private static String fmtNum(int n) {
        return NumberFormat.getIntegerInstance(Locale.US).format(n);
    }
}
