package net.minecraft.world.inventory;

/**
 * 26.x-era stand-in for the removed vanilla {@code ClickType} (renamed to
 * {@link ContainerInput}). The shared Phantom code uses the historical enum names, so this
 * enum is compiled into 26.x builds only; {@code McCompat.clickSlot} maps it onto the real
 * {@link ContainerInput} values when the click is sent.
 */
public enum ClickType {
    PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, QUICK_CRAFT, PICKUP_ALL;

    /** The matching vanilla input, in the shared historical order (same ids as pre-26.x). */
    public ContainerInput toContainerInput() {
        return switch (this) {
            case PICKUP -> ContainerInput.PICKUP;
            case QUICK_MOVE -> ContainerInput.QUICK_MOVE;
            case SWAP -> ContainerInput.SWAP;
            case CLONE -> ContainerInput.CLONE;
            case THROW -> ContainerInput.THROW;
            case QUICK_CRAFT -> ContainerInput.QUICK_CRAFT;
            case PICKUP_ALL -> ContainerInput.PICKUP_ALL;
        };
    }
}
