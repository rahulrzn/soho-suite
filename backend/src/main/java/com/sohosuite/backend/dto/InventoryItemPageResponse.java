package com.sohosuite.backend.dto;
import java.util.List;
public record InventoryItemPageResponse(List<InventoryItemResponse> items, long total, int page, int size) { }
