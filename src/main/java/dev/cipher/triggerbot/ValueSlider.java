// Java 21 | Fabric 1.21.4 client mod | integer slider widget
package dev.cipher.triggerbot;

import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public final class ValueSlider extends SliderWidget {
    private final String label, suffix;
    private final int min, max;
    private final IntConsumer set;

    public ValueSlider(int x, int y, int w, String label, String suffix, int min, int max,
                       IntSupplier get, IntConsumer set) {
        super(x, y, w, 20, Text.empty(), (double) (get.getAsInt() - min) / (max - min));
        this.label = label;
        this.suffix = suffix;
        this.min = min;
        this.max = max;
        this.set = set;
        updateMessage();
    }

    private int current() {
        return min + (int) Math.round(value * (max - min));
    }

    @Override
    protected void updateMessage() {
        setMessage(Text.literal(label + ": " + current() + suffix));
    }

    @Override
    protected void applyValue() {
        set.accept(current());
    }
}
