package com.homebound.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuidancePolicyTest {
    @Test
    void globalSwitchAndDenyListDecideWhetherGuidanceIsAllowed() {
        assertTrue(GuidancePolicy.isAllowed(true, List.of(), "New World"));
        assertFalse(GuidancePolicy.isAllowed(false, List.of(), "New World"), "global switch off");

        List<String> denied = List.of(" new world ", "Play.Example.com");
        assertFalse(GuidancePolicy.isAllowed(true, denied, "New World"), "case and spaces ignored");
        assertFalse(GuidancePolicy.isAllowed(true, denied, "play.example.com"));
        assertTrue(GuidancePolicy.isAllowed(true, denied, "New World 2"), "whole name must match");
        assertTrue(GuidancePolicy.isAllowed(true, denied, ""));
    }
}
