
package com.warcontry.auth;

import net.minecraftforge.common.ForgeConfigSpec;

public class WarContryAuthConfig {

    private static final ForgeConfigSpec.Builder BUILDER =
            new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.ConfigValue<String> WORKER_URL =
            BUILDER
                    .comment("URL du Worker Cloudflare War Contry")
                    .define("workerUrl",
                            "https://warcontry-accounts.mr-mystermm.workers.dev");

    public static final ForgeConfigSpec.ConfigValue<String> MINECRAFT_LINK_SECRET =
            BUILDER
                    .comment("Secret serveur utilisé pour communiquer avec le Worker. Ne jamais partager.")
                    .define("minecraftLinkSecret", "");

    public static final ForgeConfigSpec.DoubleValue TELEPORT_X =
            BUILDER.comment("Coordonnée X après authentification")
                    .defineInRange("teleportX", 0.0, -30000000.0, 30000000.0);

    public static final ForgeConfigSpec.DoubleValue TELEPORT_Y =
            BUILDER.comment("Coordonnée Y après authentification")
                    .defineInRange("teleportY", 80.0, -2048.0, 2048.0);

    public static final ForgeConfigSpec.DoubleValue TELEPORT_Z =
            BUILDER.comment("Coordonnée Z après authentification")
                    .defineInRange("teleportZ", 0.0, -30000000.0, 30000000.0);

    public static final ForgeConfigSpec.ConfigValue<String> TELEPORT_DIMENSION =
            BUILDER.comment("Dimension après authentification (ex: minecraft:overworld)")
                    .define("teleportDimension", "minecraft:overworld");

    public static final ForgeConfigSpec SPEC = BUILDER.build();
}
