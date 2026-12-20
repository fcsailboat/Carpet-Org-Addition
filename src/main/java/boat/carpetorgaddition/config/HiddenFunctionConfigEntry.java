package boat.carpetorgaddition.config;

import com.google.gson.JsonPrimitive;
import org.jspecify.annotations.Nullable;

public class HiddenFunctionConfigEntry implements ConfigEntry<JsonPrimitive> {
    private boolean enabled;
    private boolean shouldBeSaved = false;

    public HiddenFunctionConfigEntry() {
    }

    @Override
    public void load(@Nullable JsonPrimitive json) {
        if (json == null) {
            this.enabled = false;
        } else {
            this.shouldBeSaved = true;
            this.enabled = json.getAsBoolean();
        }
    }

    @Override
    public String getKey() {
        return "enableHiddenFunction";
    }

    @Override
    public boolean shouldBeSaved() {
        return this.shouldBeSaved;
    }

    @Override
    public JsonPrimitive getValue() {
        return new JsonPrimitive(this.enabled);
    }

    public boolean isEnabled() {
        return this.enabled;
    }
}
