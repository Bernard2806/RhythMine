package com.rhythmine.difficulty;

public enum Difficulty {
    EASY("easy"),
    NORMAL("normal"),
    HARD("hard"),
    EXPERT("expert");

    private final String id;

    Difficulty(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Difficulty fromId(String id) {
        if (id == null) return NORMAL;
        for (Difficulty d : values()) {
            if (d.id.equalsIgnoreCase(id)) return d;
        }
        return NORMAL;
    }
}
