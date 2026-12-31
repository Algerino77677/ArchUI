package dev.hudinfo.inventory.creative;

/** A display index can never masquerade as a server/menu slot. */
public sealed interface CreativeIdentity {
    record Catalog(String tab,long generation,int sourceIndex) implements CreativeIdentity {}
    record RealSlot(int menuId,int menuSlotId,int inventorySlotId) implements CreativeIdentity {}
}
