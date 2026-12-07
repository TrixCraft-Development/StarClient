package net.starclient.mixin;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenInvoker {
    @Invoker("createDefaultLoadConfig")
    static WorldLoader.InitConfig starclient$createDefaultLoadConfig(
            PackRepository packRepository,
            WorldDataConfiguration config) {
        throw new AssertionError();
    }
}
