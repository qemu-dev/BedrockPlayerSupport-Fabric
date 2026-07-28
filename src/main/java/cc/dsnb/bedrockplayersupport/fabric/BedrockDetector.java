package cc.dsnb.bedrockplayersupport.fabric;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;

final class BedrockDetector {
    private final Object floodgateApi;
    private final Method isFloodgatePlayer;
    private final Method sendForm;

    private BedrockDetector(Object floodgateApi, Method isFloodgatePlayer, Method sendForm) {
        this.floodgateApi = floodgateApi;
        this.isFloodgatePlayer = isFloodgatePlayer;
        this.sendForm = sendForm;
    }

    static BedrockDetector create() {
        boolean floodgateModLoaded = FabricLoader.getInstance().isModLoaded("floodgate")
                || FabricLoader.getInstance().isModLoaded("floodgate-fabric");
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            if (api == null) {
                throw new IllegalStateException("FloodgateApi has not been initialized");
            }
            Method method = apiClass.getMethod("isFloodgatePlayer", UUID.class);
            Method formMethod = null;
            try {
                Class<?> formClass = Class.forName("org.geysermc.cumulus.form.Form");
                formMethod = apiClass.getMethod("sendForm", UUID.class, formClass);
            } catch (ClassNotFoundException | NoSuchMethodException exception) {
                BedrockPlayerSupport.LOGGER.warn(
                        "Floodgate API detected, but its Cumulus form bridge is unavailable."
                );
            }
            BedrockPlayerSupport.LOGGER.info("Floodgate API detected; Bedrock player checks will use Floodgate.");
            return new BedrockDetector(api, method, formMethod);
        } catch (ClassNotFoundException exception) {
            if (floodgateModLoaded) {
                BedrockPlayerSupport.LOGGER.warn("Floodgate mod is loaded, but FloodgateApi was not found.");
            } else {
                BedrockPlayerSupport.LOGGER.info("Floodgate API not detected; falling back to backend Geyser API when available.");
            }
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException | RuntimeException exception) {
            BedrockPlayerSupport.LOGGER.warn("Unable to initialize Floodgate API integration.", exception);
        }
        return new BedrockDetector(null, null, null);
    }

    boolean isBedrock(UUID uuid) {
        if (floodgateApi == null || isFloodgatePlayer == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(isFloodgatePlayer.invoke(floodgateApi, uuid));
        } catch (IllegalAccessException | InvocationTargetException exception) {
            BedrockPlayerSupport.LOGGER.debug("Floodgate player check failed", exception);
            return false;
        }
    }

    boolean formsAvailable() {
        return floodgateApi != null && sendForm != null;
    }

    boolean sendForm(UUID uuid, Object form) {
        if (!formsAvailable()) {
            return false;
        }
        try {
            Object result = sendForm.invoke(floodgateApi, uuid, form);
            return !(result instanceof Boolean sent) || sent;
        } catch (IllegalAccessException | InvocationTargetException | IllegalArgumentException exception) {
            BedrockPlayerSupport.LOGGER.debug("Floodgate form delivery failed", exception);
            return false;
        }
    }
}
