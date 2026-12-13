package com.homebound.core.model;

public enum PinType {
    // captured once from the world spawn on first join. Locked.
    WORLD_ORIGIN,
    // follows the player's bed / respawn anchor. Locked.
    HOME_RESPAWN,
    // Player-created pin. Editable and deletable.
    CUSTOM;

    public boolean isLocked() {
        return this != CUSTOM;
    }
}
