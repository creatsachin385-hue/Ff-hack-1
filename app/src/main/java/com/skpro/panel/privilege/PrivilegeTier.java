package com.skpro.panel.privilege;

public enum PrivilegeTier {
    NONE(0, "NONE"),
    SHIZUKU(1, "SHIZUKU"),
    ROOT(2, "ROOT");

    private final int rank;
    private final String label;

    PrivilegeTier(int rank, String label) {
        this.rank = rank;
        this.label = label;
    }

    public int rank() {
        return rank;
    }

    public String label() {
        return label;
    }

    public boolean atLeast(PrivilegeTier other) {
        return this.rank >= other.rank;
    }

    public static PrivilegeTier fromLabel(String s) {
        if (s == null) {
            return NONE;
        }
        for (PrivilegeTier t : values()) {
            if (t.label.equalsIgnoreCase(s)) {
                return t;
            }
        }
        return NONE;
    }
}
