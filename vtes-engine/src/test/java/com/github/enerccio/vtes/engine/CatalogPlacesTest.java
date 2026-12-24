package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Primitive.Kind;
import com.github.enerccio.vtes.dsl.catalog.Primitive.Place;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the catalog says works in a place (so that the compiler lets it stand there) is what the kernel runs there, and nothing else. */
class CatalogPlacesTest {

    private static Set<String> of(Predicate<Primitive> which) {
        return Catalog.primitives().values().stream().filter(which).map(Primitive::name).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> sorted(Collection<String> names) {
        return new TreeSet<>(names);
    }

    @Test
    void primitives() {
        Set<String> applied = sorted(Statics.APPLIED);
        applied.remove("tag_blood_cost"); // what tag_pool_cost gives where blood is paid, no word of a script
        assertEquals(of(p -> p.places().contains(Place.STATIC)), applied);
        assertEquals(of(p -> p.places().contains(Place.LASTING)), sorted(Prims.LASTING_MODIFIERS));
        assertEquals(of(p -> p.places().contains(Place.EFFECT)), Stream.of(Prims.EFFECTS, Prims.ACTION_MODIFIERS, Prims.LASTING_MODIFIERS).flatMap(Set::stream)
                .collect(Collectors.toCollection(TreeSet::new)));
        assertEquals(of(p -> p.kind() == Kind.QUERY), sorted(Prims.QUERIES));
    }

    @Test
    void properties() {
        Set<String> notRun = Catalog.properties().stream().map(Property::name).collect(Collectors.toCollection(TreeSet::new));
        notRun.removeAll(Prims.PROPERTIES);
        assertEquals(Set.of(), notRun);
    }

    @Test
    void timings() {
        Set<String> events = Catalog.timings().values().stream().filter(Timing::usableAsEvent).map(Timing::name).collect(Collectors.toCollection(TreeSet::new));
        events.removeAll(Catalog.ONLY_AWAITED);
        assertEquals(events, sorted(Triggers.RAISED));
        assertEquals(sorted(Catalog.AWAITED), sorted(Prims.TRIGGERS));
        assertEquals(sorted(Catalog.DURING), sorted(Statics.DURING));
        assertEquals(sorted(Catalog.RELEASES), sorted(CardPlays.RELEASES));
        assertEquals(sorted(Catalog.LIMIT_SCOPES), sorted(CardPlays.SCOPES));
        Set<String> lasting = sorted(Prims.LASTING);
        lasting.add("referendum");
        assertEquals(sorted(Catalog.LASTING_SCOPES), lasting);
        assertEquals(Arrays.stream(Type.values()).filter(Type::choosable).collect(Collectors.toSet()), Prims.CHOOSABLE);
    }
}
