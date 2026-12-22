package net.starclient.mod;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.gui.screens.Screen;
import net.starclient.StarClient;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-dependency reflective bridge for invoking third-party Fabric mod configuration screens
 * exposed via the {@code modmenu} entrypoint (even when ModMenu itself is not installed).
 */
public final class ModConfigBridge {
    private final Map<String, Object> configFactories = new ConcurrentHashMap<>();

    public void scanConfigFactories() {
        configFactories.clear();
        try {
            var containers = FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class);
            for (EntrypointContainer<Object> container : containers) {
                String providerId = container.getProvider().getMetadata().getId();
                try {
                    Object entrypoint = container.getEntrypoint();
                    if (entrypoint == null) {
                        continue;
                    }

                    // 1. Direct factory: getModConfigScreenFactory()
                    Object factory = invokeZeroArg(entrypoint, "getModConfigScreenFactory");
                    if (factory != null) {
                        configFactories.putIfAbsent(providerId, factory);
                    }

                    // 2. Provided factories: getProvidedConfigScreenFactories()
                    Object providedObj = invokeZeroArg(entrypoint, "getProvidedConfigScreenFactories");
                    if (providedObj instanceof Map<?, ?> providedMap) {
                        for (Map.Entry<?, ?> entry : providedMap.entrySet()) {
                            if (entry.getKey() instanceof String targetModId
                                    && !targetModId.isBlank()
                                    && entry.getValue() != null) {
                                configFactories.putIfAbsent(targetModId, entry.getValue());
                            }
                        }
                    }
                } catch (Throwable t) {
                    StarClient.LOGGER.warn("Skipped incompatible modmenu entrypoint from '{}': {}",
                            providerId, t.toString());
                }
            }
            StarClient.LOGGER.info("ModConfigBridge discovered {} third-party mod config screen(s).",
                    configFactories.size());
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed scanning modmenu entrypoints: {}", t.toString());
        }
    }

    public boolean hasConfigScreen(String modId) {
        if (modId == null || modId.isBlank()) {
            return false;
        }
        return configFactories.containsKey(modId);
    }

    public int getConfigurableModCount() {
        return configFactories.size();
    }

    public Screen createConfigScreen(String modId, Screen parent) {
        if (modId == null || modId.isBlank()) {
            return null;
        }
        Object factory = configFactories.get(modId);
        if (factory == null) {
            return null;
        }
        try {
            Method createMethod = findCreateMethod(factory.getClass());
            if (createMethod == null) {
                StarClient.LOGGER.warn("Config factory for '{}' does not expose create(Screen).", modId);
                return null;
            }
            createMethod.setAccessible(true);
            Object result = createMethod.invoke(factory, parent);
            if (result instanceof Screen screen) {
                return screen;
            }
            if (result == null) {
                return null;
            }
            StarClient.LOGGER.warn("Config factory for '{}' returned non-Screen type: {}",
                    modId, result.getClass().getName());
            return null;
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed opening config screen for '{}': {}", modId, t.toString());
            return null;
        }
    }

    private static Object invokeZeroArg(Object target, String methodName) {
        try {
            Method m = findMethodNoArg(target.getClass(), methodName);
            if (m == null) {
                return null;
            }
            m.setAccessible(true);
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method findMethodNoArg(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {
            }
            for (Class<?> iface : c.getInterfaces()) {
                Method fromIface = findMethodNoArgRecursive(iface, name);
                if (fromIface != null) {
                    return fromIface;
                }
            }
        }
        return null;
    }

    private static Method findMethodNoArgRecursive(Class<?> iface, String name) {
        try {
            return iface.getDeclaredMethod(name);
        } catch (NoSuchMethodException ignored) {
        }
        for (Class<?> parent : iface.getInterfaces()) {
            Method found = findMethodNoArgRecursive(parent, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Method findCreateMethod(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod("create", Screen.class);
            } catch (NoSuchMethodException ignored) {
            }
            for (Class<?> iface : c.getInterfaces()) {
                Method fromIface = findCreateMethodRecursive(iface);
                if (fromIface != null) {
                    return fromIface;
                }
            }
        }
        return null;
    }

    private static Method findCreateMethodRecursive(Class<?> iface) {
        try {
            return iface.getDeclaredMethod("create", Screen.class);
        } catch (NoSuchMethodException ignored) {
        }
        for (Class<?> parent : iface.getInterfaces()) {
            Method found = findCreateMethodRecursive(parent);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
