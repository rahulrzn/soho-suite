package com.sohosuite.backend.dto;
import com.sohosuite.backend.enums.InventoryMovementType;
import java.math.BigDecimal;
import java.time.Instant;
public record InventoryMovementResponse(long id, long itemId, InventoryMovementType type, BigDecimal quantityDelta,
        BigDecimal resultingQuantity, String reason, Long actorUserId, Instant occurredAt) { }
