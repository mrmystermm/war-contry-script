package com.warcontry.auth;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = WarContryAuth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WarContryAuthCommands {

    private WarContryAuthCommands() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("calendar")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return calendar(player);
                }));

        event.getDispatcher().register(Commands.literal("vote")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return vote(player);
                }));

        event.getDispatcher().register(Commands.literal("help")
                .then(Commands.literal("warcontry")
                        .executes(context -> {
                            sendHelp(context.getSource());
                            return 1;
                        })));
    }

    private static int calendar(ServerPlayer player) {
        if (!WarContryAuthManager.isAuthenticated(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Tu dois d'abord te connecter à ton compte War Contry."));
            return 0;
        }

        player.sendSystemMessage(Component.literal("§6[War Contry] §fRécupération de tes récompenses du calendrier…"));
        CompletableFuture.supplyAsync(() -> {
            try {
                return WarContryAuthAPI.getCalendarClaims(player.getUUID());
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }).thenAccept(response -> player.server.execute(() -> {
            if (player.isRemoved()) return;
            if (!response.has("ok") || !response.get("ok").getAsBoolean()) {
                player.sendSystemMessage(Component.literal("§cImpossible de récupérer le calendrier : " + errorMessage(response)));
                return;
            }
            JsonArray claims = response.has("claims") && response.get("claims").isJsonArray()
                    ? response.getAsJsonArray("claims") : new JsonArray();
            if (claims.isEmpty()) {
                player.sendSystemMessage(Component.literal("§eAucune récompense du calendrier ne t'attend. Réclame d'abord la case du jour sur le site."));
                return;
            }

            int delivered = 0;
            for (var element : claims) {
                if (!element.isJsonObject()) continue;
                JsonObject claim = element.getAsJsonObject();
                String claimId = claim.has("id") ? claim.get("id").getAsString() : "";
                int day = claim.has("day") ? claim.get("day").getAsInt() : 0;
                if (claimId.isBlank()) continue;
                if (wasAlreadyDelivered(player, "calendar:", claimId)) {
                    acknowledgeCalendar(player, claimId);
                    continue;
                }
                if (!deliverCalendarReward(player, day)) {
                    player.sendSystemMessage(Component.literal("§cLa récompense du jour " + day + " n'a pas pu être distribuée. Vérifie que tous les mods requis sont installés."));
                    continue;
                }
                rememberDelivered(player, "calendar:", claimId);
                delivered++;
                acknowledgeCalendar(player, claimId);
            }
            player.sendSystemMessage(Component.literal("§a" + delivered + " récompense(s) du calendrier distribuée(s)."));
        })).exceptionally(error -> {
            player.server.execute(() -> {
                if (!player.isRemoved()) player.sendSystemMessage(Component.literal("§cErreur de connexion au service du calendrier. Réessaie plus tard."));
            });
            return null;
        });
        return 1;
    }

    private static int vote(ServerPlayer player) {
        if (!WarContryAuthManager.isAuthenticated(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Tu dois d'abord te connecter à ton compte War Contry."));
            return 0;
        }

        player.sendSystemMessage(Component.literal("§6[War Contry] §fRécupération de tes récompenses de vote…"));
        CompletableFuture.supplyAsync(() -> {
            try {
                return WarContryAuthAPI.getVoteRewards(player.getUUID());
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }).thenAccept(response -> player.server.execute(() -> {
            if (player.isRemoved()) return;
            if (!response.has("ok") || !response.get("ok").getAsBoolean()) {
                player.sendSystemMessage(Component.literal("§cImpossible de récupérer tes récompenses : " + errorMessage(response)));
                return;
            }
            JsonArray rewards = response.has("rewards") && response.get("rewards").isJsonArray()
                    ? response.getAsJsonArray("rewards") : new JsonArray();
            if (rewards.isEmpty()) {
                player.sendSystemMessage(Component.literal("§eAucune récompense de vote en attente. Consulte la page Votes du site pour suivre tes tirages."));
                return;
            }

            int delivered = 0;
            for (var element : rewards) {
                if (!element.isJsonObject()) continue;
                JsonObject reward = element.getAsJsonObject();
                String rewardId = reward.has("id") ? reward.get("id").getAsString() : "";
                String rewardKey = reward.has("reward_key") && !reward.get("reward_key").isJsonNull()
                        ? reward.get("reward_key").getAsString() : "";
                if (rewardId.isBlank()) continue;
                if (wasAlreadyDelivered(player, "vote:", rewardId)) {
                    acknowledgeVote(player, rewardId);
                    continue;
                }
                if (!deliverVoteReward(player, rewardKey)) {
                    player.sendSystemMessage(Component.literal("§cUne récompense (" + rewardKey + ") n'a pas pu être distribuée. Elle reste en attente."));
                    continue;
                }
                rememberDelivered(player, "vote:", rewardId);
                delivered++;
                acknowledgeVote(player, rewardId);
            }
            player.sendSystemMessage(Component.literal("§a" + delivered + " récompense(s) de vote distribuée(s)."));
        })).exceptionally(error -> {
            player.server.execute(() -> {
                if (!player.isRemoved()) player.sendSystemMessage(Component.literal("§cErreur de connexion au service des votes. Réessaie plus tard."));
            });
            return null;
        });
        return 1;
    }

    private static boolean deliverCalendarReward(ServerPlayer player, int day) {
        switch (day) {
            case 1: return giveItem(player, "christmasdecor:snowman", 1);
            case 2: return giveMoney(player, 500);
            case 3: return giveItem(player, "create:blaze_burner", 1);
            case 4: return giveItem(player, "create_the_air_wars:machinegun", 1);
            case 5: return giveMoney(player, 1000);
            case 6: return giveItem(player, "farmersdelight:roast_chicken_block", 1);
            case 7: return giveItem(player, "ballistix:missiletier2", 1);
            case 8: return giveItem(player, "securitycraft:sentry", 1);
            case 9: return giveItem(player, "christmasdecor:lights_multicolor", 1);
            case 10: return giveItem(player, "cosmos:nickel_sword", 1);
            case 11: return giveItem(player, "minecraft:beacon", 1);
            case 12: return giveMoney(player, 1200);
            case 13: {
                ItemStack book = EnchantedBookItem.createForEnchantment(
                        new EnchantmentInstance(Enchantments.SILK_TOUCH, 1));
                giveStack(player, book);
                return true;
            }
            case 14: return giveItem(player, "decorationx_christmas:gift_snowman_spawn_egg", 1);
            case 15: return giveItem(player, "tfmg:regular_engine", 1);
            case 16: return giveMoney(player, 2000);
            case 17: return giveItem(player, "nuclearscience:gascentrifuge", 1);
            case 18: return giveItem(player, "create_the_air_wars:rim_7", 1);
            case 19: return giveItem(player, "tacz:modern_kinetic_gun", 1);
            case 20: return giveItem(player, "beyond_oxygen:cryo_suit_chestplate", 1);
            case 21: return giveItem(player, "vs_clockwork:creative_gravitron", 1);
            case 22: return giveMoney(player, 3000);
            case 23: return giveMoney(player, 5000);
            case 24: return giveItem(player, "nuclearscience:fuelleuo2", 1);
            default: return false;
        }
    }

    private static boolean deliverVoteReward(ServerPlayer player, String key) {
        switch (key) {
            case "missile-repulsif": return giveItem(player, "ballistix:repulsive", 1);
            case "emeralds-16":
            case "emeralds-16-legendary": return giveItem(player, "minecraft:emerald", 16);
            case "notch-apples-2": return giveItem(player, "minecraft:enchanted_golden_apple", 2);
            case "steel-16": return giveItem(player, "electrodynamics:ingotsteel", 16);
            case "dollars-100": return giveMoney(player, 100);
            case "dollars-110": return giveMoney(player, 110);
            case "dollars-120": return giveMoney(player, 120);
            case "dollars-130": return giveMoney(player, 130);
            case "dollars-140": return giveMoney(player, 140);
            case "dollars-150": return giveMoney(player, 150);
            case "dollars-200": return giveMoney(player, 200);
            case "dollars-210": return giveMoney(player, 210);
            case "dollars-220": return giveMoney(player, 220);
            case "dollars-230": return giveMoney(player, 230);
            case "dollars-240": return giveMoney(player, 240);
            case "dollars-250": return giveMoney(player, 250);
            case "dollars-5000": return giveMoney(player, 5000);
            case "netherite-sword": return giveItem(player, "minecraft:netherite_sword", 1);
            case "diamond-sword": return giveItem(player, "minecraft:diamond_sword", 1);
            case "missile-shrapnel": return giveItem(player, "ballistix:shrapnel", 1);
            case "missile-launcher-t2": return giveItem(player, "ballistix:lancherplatformtier2", 1);
            case "missile-incendiary": return giveItem(player, "ballistix:incendiary", 1);
            case "missile-condensed": return giveItem(player, "ballistix:condensive", 1);
            case "missile-fragmentation": return giveItem(player, "ballistix:fragmentation", 1);
            case "hazmat-torso": return giveItem(player, "nuclearscience:hazmatplate", 1);
            case "missile-nuclear": return giveItem(player, "ballistix:nuclear", 1);
            case "missile-contagious": return giveItem(player, "ballistix:contagious", 1);
            case "missile-launch-kit-t3":
                return giveItems(player,
                        "ballistix:launcherplatformtier3",
                        "ballistix:launchercontrolpaneltier3",
                        "ballistix:launchersupportframetier3");
            default: return false;
        }
    }

    private static boolean giveItem(ServerPlayer player, String itemId, int count) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) return false;
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            System.err.println("[War Contry Auth] Objet introuvable : " + itemId);
            return false;
        }
        giveStack(player, new ItemStack(item, count));
        return true;
    }

    private static boolean giveItems(ServerPlayer player, String... itemIds) {
        ItemStack[] stacks = new ItemStack[itemIds.length];
        for (int i = 0; i < itemIds.length; i++) {
            ResourceLocation id = ResourceLocation.tryParse(itemIds[i]);
            if (id == null) return false;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == null || item == net.minecraft.world.item.Items.AIR) {
                System.err.println("[War Contry Auth] Objet introuvable : " + itemIds[i]);
                return false;
            }
            stacks[i] = new ItemStack(item, 1);
        }
        for (ItemStack stack : stacks) giveStack(player, stack);
        return true;
    }

    private static void giveStack(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static boolean giveMoney(ServerPlayer player, int amount) {
        try {
            if (amount <= 0) return false;

            var serverSource = player.server
                    .createCommandSourceStack()
                    .withPermission(4);

            int result = player.server.getCommands().performPrefixedCommand(
                    serverSource,
                    "money add " + player.getGameProfile().getName() + " " + amount
            );

            if (result <= 0) {
                System.err.println("[War Contry Auth] Échec distribution argent : "
                        + player.getGameProfile().getName() + " / " + amount);
                return false;
            }

            return true;

        } catch (Exception exception) {
            System.err.println("[War Contry Auth] Erreur money : " + exception.getMessage());
            return false;
        }
    }

    private static boolean wasAlreadyDelivered(ServerPlayer player, String type, String id) {
        CompoundTag ledger = player.getPersistentData().getCompound("WarContryAuthDelivery");
        return ledger.getBoolean(type + id);
    }

    private static void rememberDelivered(ServerPlayer player, String type, String id) {
        CompoundTag ledger = player.getPersistentData().getCompound("WarContryAuthDelivery");
        ledger.putBoolean(type + id, true);
        player.getPersistentData().put("WarContryAuthDelivery", ledger);
    }

    private static void acknowledgeCalendar(ServerPlayer player, String claimId) {
        CompletableFuture.runAsync(() -> {
            try {
                WarContryAuthAPI.markCalendarClaimDelivered(player.getUUID(), claimId);
            } catch (Exception exception) {
                System.err.println("[War Contry Auth] Confirmation calendrier impossible : " + exception.getMessage());
            }
        });
    }

    private static void acknowledgeVote(ServerPlayer player, String rewardId) {
        CompletableFuture.runAsync(() -> {
            try {
                WarContryAuthAPI.markVoteRewardDelivered(player.getUUID(), rewardId);
            } catch (Exception exception) {
                System.err.println("[War Contry Auth] Confirmation récompense de vote impossible : " + exception.getMessage());
            }
        });
    }

    private static String errorMessage(JsonObject response) {
        return response.has("error") && !response.get("error").isJsonNull()
                ? response.get("error").getAsString() : "Erreur inconnue du Worker.";
    }

    private static void sendHelp(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("§6§lWar Contry — Commandes"), false);
        source.sendSuccess(() -> Component.literal("§e/calendar §7: récupère les récompenses du calendrier réclamées sur le site."), false);
        source.sendSuccess(() -> Component.literal("§e/vote §7: récupère tes récompenses de vote en attente."), false);
        source.sendSuccess(() -> Component.literal("§e/help warcontry §7: affiche cette aide."), false);
    }
}