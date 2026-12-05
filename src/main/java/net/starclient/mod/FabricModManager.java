package net.starclient.mod;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.starclient.StarClient;

import java.util.ArrayList;
import java.util.List;

public class FabricModManager {

    public record InstalledModInfo(String id, String name, String version, String description) {}

    private volatile List<InstalledModInfo> installedMods = List.of();
    private volatile boolean scanned = false;

    public synchronized void scanInstalledMods() {
        List<InstalledModInfo> scannedList = new ArrayList<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();
            String name = mod.getMetadata().getName();
            String version = mod.getMetadata().getVersion().getFriendlyString();
            String description = mod.getMetadata().getDescription();

            scannedList.add(new InstalledModInfo(id, name, version, description));
        }
        this.installedMods = List.copyOf(scannedList);
        this.scanned = true;
        StarClient.LOGGER.info("Fabric Mod Manager detected {} loaded mods.", scannedList.size());
    }

    public List<InstalledModInfo> getInstalledMods() {
        if (!this.scanned) {
            scanInstalledMods();
        }
        return this.installedMods;
    }
}
