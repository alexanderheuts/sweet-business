package com.holysweet.sweetbusiness.contract;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record ContractReward(ResourceLocation itemId, int quantity, double unitValue) {

    public ContractReward {
        Objects.requireNonNull(itemId);
        if (quantity <= 0 || !Double.isFinite(unitValue) || unitValue <= 0 || !Double.isFinite(unitValue * quantity)) {
            throw new IllegalArgumentException("Reward quantity and unit value must be positive and finite");
        }
    }

    public double value() {
        return quantity * unitValue;
    }
}
