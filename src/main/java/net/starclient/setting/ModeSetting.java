package net.starclient.setting;

import java.util.List;
import java.util.function.Function;

public class ModeSetting extends Setting<String> {
    private final List<String> modes;
    private int index;
    private Function<String, String> optionLockReasonProvider;

    public ModeSetting(String name, String description, String defaultMode, List<String> modes) {
        super(name, description, defaultMode);
        this.modes = modes;
        this.index = Math.max(0, modes.indexOf(defaultMode));
    }

    public List<String> getModes() {
        return modes;
    }

    public ModeSetting setOptionLockReasonProvider(Function<String, String> provider) {
        this.optionLockReasonProvider = provider;
        return this;
    }

    public String getOptionLockReason(String option) {
        if (optionLockReasonProvider == null || option == null) return null;
        String reason = optionLockReasonProvider.apply(option);
        return (reason != null && !reason.isBlank()) ? reason : null;
    }

    public boolean isOptionLocked(String option) {
        return getOptionLockReason(option) != null;
    }

    public void cycle() {
        if (modes.isEmpty()) return;
        int n = modes.size();
        for (int step = 1; step <= n; step++) {
            int candidate = (index + step) % n;
            String opt = modes.get(candidate);
            if (!isOptionLocked(opt)) {
                index = candidate;
                setValue(opt);
                return;
            }
        }
    }

    @Override
    public void setValue(String value) {
        int newIndex = modes.indexOf(value);
        if (newIndex >= 0) {
            this.index = newIndex;
        }
        super.setValue(value);
    }
}
