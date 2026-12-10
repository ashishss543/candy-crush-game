package com.candymatch.model;

import java.util.*;

public final class Tile {
    private final String type;
    private final String stripe; // null, "h", or "v"
    private final int id;
    private int hp;              // >0 for frosting blockers (1 or 2)

    public Tile(String type, String stripe, int id) {
        this(type, stripe, id, 0);
    }

    public Tile(String type, String stripe, int id, int hp) {
        this.type = type;
        this.stripe = stripe;
        this.id = id;
        this.hp = hp;
    }

    public String type() { return type; }
    public String stripe() { return stripe; }
    public int id() { return id; }
    public int hp() { return hp; }
    public void setHp(int hp) { this.hp = hp; }

    public boolean isFrosting() { return "frosting".equals(type); }
    public boolean isIngredient() { return type != null && type.startsWith("ing_"); }
    public boolean isBomb() { return "bomb".equals(type); }
    public boolean isMatchable() { return !isFrosting() && !isIngredient() && !isBomb(); }

    public Tile copy() {
        return new Tile(type, stripe, id, hp);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", type);
        m.put("s", stripe);
        m.put("id", id);
        if (hp > 0) m.put("hp", hp);
        return m;
    }
}
