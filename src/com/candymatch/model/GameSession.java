package com.candymatch.model;

import com.candymatch.engine.LevelCatalog;
import com.candymatch.model.Models.*;

import java.time.Instant;
import java.util.*;

public final class GameSession {
    public final String id;
    public final String name;
    public final String mode; // PLAYER_ONLY or PLAYER_VS_AI
    public final int level;
    public final String levelTitle;
    public final String levelModeTag;
    public final String levelSummary;
    public final int target;
    public int movesLeft;
    public final int totalMoves;
    public Tile[][] grid;
    public int[][] jelly;                // 8x8 remaining jelly layers (0, 1, 2)
    public final boolean hasDropChutes;
    public final Deque<String> pendingIngredients = new ArrayDeque<>();
    public final List<LevelTask> tasks = new ArrayList<>();
    public String turn = "player";       // player, ai, wait
    public boolean over = false;
    public boolean cleared = false;
    public final PlayerStats player = new PlayerStats();
    public final PlayerStats ai = new PlayerStats();
    public int hints = 0;
    public String status = "IN_PROGRESS";
    public final String startedAt;
    public final AiLearnState learn = new AiLearnState();
    public final Deque<String> log = new ArrayDeque<>();

    public GameSession(String name, String mode, int level) {
        LevelBlueprint bp = LevelCatalog.get(level);
        this.id = "SESS_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        this.name = name;
        this.mode = "PLAYER_VS_AI".equals(mode) ? "PLAYER_VS_AI" : "PLAYER_ONLY";
        this.level = bp.level();
        this.levelTitle = bp.title();
        this.levelModeTag = bp.modeTag();
        this.levelSummary = bp.summary();
        this.target = bp.targetScore();
        this.movesLeft = bp.moves();
        this.totalMoves = bp.moves();
        this.jelly = LevelCatalog.copyMatrix(bp.jellyLayout());
        this.hasDropChutes = bp.hasDropChutes();
        this.pendingIngredients.addAll(bp.ingredientQueue());
        for (LevelTask t : bp.tasks()) {
            this.tasks.add(t.copy());
        }
        this.startedAt = Instant.now().toString();
    }

    public boolean allTasksComplete() {
        for (LevelTask t : tasks) {
            if (!t.done()) return false;
        }
        return true;
    }

    public int countActiveIngredients() {
        if (grid == null) return 0;
        int n = 0;
        for (int r = 0; r < grid.length; r++) {
            for (int c = 0; c < grid[r].length; c++) {
                if (grid[r][c] != null && grid[r][c].isIngredient()) n++;
            }
        }
        return n;
    }

    public void addLog(String message) {
        log.addFirst(message);
        while (log.size() > 40) {
            log.removeLast();
        }
    }

    public PlayerStats statsFor(String actor) {
        return "player".equals(actor) ? player : ai;
    }
}
