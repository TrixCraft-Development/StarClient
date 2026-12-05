package net.starclient.setting;

import java.util.function.Supplier;

public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;
    private T value;
    private Supplier<String> lockReasonSupplier;

    public Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    public void reset() {
        setValue(defaultValue);
    }

    /**
     * Associates a dynamic lock-reason supplier with this setting. When it returns a non-null
     * non-blank string (for example {@code "Vulkan Only"}), ClickGUI renders the setting dimmed
     * with a lock badge and prevents editing it.
     */
    public Setting<T> setLockReasonSupplier(Supplier<String> supplier) {
        this.lockReasonSupplier = supplier;
        return this;
    }

    public String getLockReason() {
        if (lockReasonSupplier == null) return null;
        String reason = lockReasonSupplier.get();
        return (reason != null && !reason.isBlank()) ? reason : null;
    }

    public boolean isLocked() {
        return getLockReason() != null;
    }
}
