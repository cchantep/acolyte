package acolyte.datastore;

import com.google.cloud.datastore.EntityQuery;
import com.google.cloud.datastore.Query;
import com.google.cloud.datastore.StructuredQuery;

/** Builds entity queries (Scala 3.4 can't chain the client's generic builders). */
final class TestQueries {
    private TestQueries() {}

    static EntityQuery of(final String kind,
                          final StructuredQuery.Filter filter,
                          final StructuredQuery.OrderBy order,
                          final Integer limit) {
        final EntityQuery.Builder b = Query.newEntityQueryBuilder().setKind(kind);

        if (filter != null) b.setFilter(filter);
        if (order != null) b.setOrderBy(order);
        if (limit != null) b.setLimit(limit);

        return b.build();
    }
}
