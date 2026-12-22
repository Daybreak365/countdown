package dev.newyear.countdown.decor;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.block.state.properties.Property;

/** 값이 문자열 목록인 블록 속성. 값마다 enum 을 만들지 않아도 decor_blocks.json 만으로 블록을 늘릴 수 있다. */
public final class ListProperty extends Property<String> {
    private final List<String> values;

    ListProperty(String name, List<String> values) {
        super(name, String.class);
        this.values = List.copyOf(values);
    }

    @Override
    public List<String> getPossibleValues() {
        return values;
    }

    @Override
    public String getName(String value) {
        return value;
    }

    @Override
    public Optional<String> getValue(String name) {
        return values.contains(name) ? Optional.of(name) : Optional.empty();
    }

    @Override
    public int getInternalIndex(String value) {
        return values.indexOf(value);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof ListProperty p && super.equals(o) && values.equals(p.values);
    }

    @Override
    public int generateHashCode() {
        return 31 * super.generateHashCode() + values.hashCode();
    }
}
