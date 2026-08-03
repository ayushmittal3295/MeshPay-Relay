package com.demo.upimesh.service;

import java.util.Map;

public record GossipResult(int transfers, Map<String, Integer> deviceCounts) {}
