package acolyte.datastore;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import com.google.cloud.datastore.DatastoreException;
import com.google.cloud.datastore.Entity;
import com.google.cloud.datastore.IncompleteKey;
import com.google.cloud.datastore.Key;
import com.google.cloud.datastore.Query;
import com.google.cloud.datastore.StructuredQuery;

/**
 * Helpers to declare Acolyte datastore cases.
 *
 * <pre>
 * {@code
 * import static acolyte.datastore.DatastoreDSL.*;
 *
 * AcolyteDatastore ds = AcolyteDatastore.builder()
 *   .onQuery(queryOf("Form"), q -> entities(formEntity))
 *   .onGet(keyOf(formKey), k -> formEntity)
 *   .build();
 * }
 * </pre>
 */
public final class DatastoreDSL {

    private DatastoreDSL() {}

    /**
     * Matches entity queries of the given kind.
     */
    public static Predicate<Query<?>> queryOf(final String kind) {
        return q -> q instanceof StructuredQuery
            && kind.equals(((StructuredQuery<?>) q).getKind());
    }

    /**
     * Matches entity queries of the given kind whose filter equals the given one,
     * e.g. {@code StructuredQuery.PropertyFilter.eq("label", "Foo")}.
     */
    public static Predicate<Query<?>> queryWith(final String kind,
                                                final StructuredQuery.Filter filter) {
        return q -> queryOf(kind).test(q)
            && filter.equals(((StructuredQuery<?>) q).getFilter());
    }

    /**
     * Matches the given key.
     */
    public static Predicate<Key> keyOf(final Key key) {
        return key::equals;
    }

    /**
     * Matches keys of the given kind.
     */
    public static Predicate<Key> keysOf(final String kind) {
        return k -> kind.equals(k.getKind());
    }

    /**
     * Matches incomplete keys of the given kind.
     */
    public static Predicate<IncompleteKey> incompleteKeysOf(final String kind) {
        return k -> kind.equals(k.getKind());
    }

    /**
     * Matches entities of the given kind.
     */
    public static Predicate<Entity> entitiesOf(final String kind) {
        return e -> kind.equals(e.getKey().getKind());
    }

    /**
     * Returns the given entities, as a query or get result.
     */
    public static List<Entity> entities(final Entity... entities) {
        return Arrays.asList(entities);
    }

    /**
     * Returns an error to throw from a case, with the given code and message.
     */
    public static DatastoreException failure(final int code, final String message) {
        return new DatastoreException(code, message, (String) null);
    }
}
