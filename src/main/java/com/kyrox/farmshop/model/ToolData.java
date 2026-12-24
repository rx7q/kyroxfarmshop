package com.kyrox.farmshop.model;

import java.util.UUID;

public record ToolData(String farmId, UUID toolId, UUID owner) { }
