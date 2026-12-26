package it.cronosmc.auctionhouse;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

public record AuctionListing(
        UUID id,
        UUID sellerUuid,
        String sellerName,
        ItemStack item,
        double price,
        long expiresAt
) {
}
