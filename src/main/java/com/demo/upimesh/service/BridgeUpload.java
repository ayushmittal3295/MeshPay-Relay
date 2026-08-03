package com.demo.upimesh.service;

import com.demo.upimesh.model.MeshPacket;

public record BridgeUpload(String bridgeNodeId, MeshPacket packet) {}
