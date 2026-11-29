package acolyte.datastore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import com.google.cloud.BaseServiceException;
import com.google.cloud.datastore.AggregationQuery;
import com.google.cloud.datastore.AggregationResults;
import com.google.cloud.datastore.Batch;
import com.google.cloud.datastore.Cursor;
import com.google.cloud.datastore.Datastore;
import com.google.cloud.datastore.DatastoreException;
import com.google.cloud.datastore.DatastoreExecutionOptions;
import com.google.cloud.datastore.DatastoreOptions;
import com.google.cloud.datastore.Entity;
import com.google.cloud.datastore.FullEntity;
import com.google.cloud.datastore.IncompleteKey;
import com.google.cloud.datastore.Key;
import com.google.cloud.datastore.KeyFactory;
import com.google.cloud.datastore.Query;
import com.google.cloud.datastore.QueryResults;
import com.google.cloud.datastore.ReadOption;
import com.google.cloud.datastore.Transaction;
import com.google.cloud.datastore.models.ExplainMetrics;
import com.google.cloud.datastore.models.ExplainOptions;
import com.google.datastore.v1.QueryResultBatch;
import com.google.datastore.v1.TransactionOptions;
import com.google.protobuf.ByteString;

/**
 * Datastore client answering calls from declared cases.
 *
 * <p>Each call is matched against the cases of its kind, in declaration order;
 * the first matching case provides the answer. A call matching no case fails
 * with a {@link DatastoreException}.</p>
 *
 * <p>Transaction options and execution options are ignored. Entity queries
 * only; operations outside the v1 surface throw
 * {@link UnsupportedOperationException}.</p>
 */
public final class AcolyteDatastore implements Datastore {

    private static final ByteString TRANSACTION_ID =
        ByteString.copyFromUtf8("acolyte-transaction");

    private static final Transaction.Response NO_GENERATED_KEYS =
        () -> Collections.<Key>emptyList();

    private final List<Route<Query<?>, List<Entity>>> queries;
    private final List<Route<Key, Entity>> gets;
    private final List<Route<IncompleteKey, Key>> allocations;
    private final List<Route<FullEntity<?>, Entity>> inserts;
    private final List<Route<Entity, Void>> updates;
    private final List<Route<Key, Void>> deletes;
    private final Consumer<Transaction> whenCommit;
    private final Consumer<Transaction> whenRollback;
    private final DatastoreOptions options;
    private boolean closed;

    private AcolyteDatastore(final Builder builder) {
        this.options = builder.options != null ? builder.options :
            DatastoreOptions.newBuilder().setProjectId("acolyte")
                .setCredentials(com.google.cloud.NoCredentials.getInstance())
                .build();
        this.queries = new ArrayList<>(builder.queries);
        this.gets = new ArrayList<>(builder.gets);
        this.allocations = new ArrayList<>(builder.allocations);
        this.inserts = new ArrayList<>(builder.inserts);
        this.updates = new ArrayList<>(builder.updates);
        this.deletes = new ArrayList<>(builder.deletes);
        this.whenCommit = builder.whenCommit;
        this.whenRollback = builder.whenRollback;
    }

    /**
     * Returns a new builder, to declare the cases of a datastore.
     */
    public static Builder builder() {
        return new Builder();
    }

    // --- Service ---

    public DatastoreOptions getOptions() {
        return options;
    }

    // --- Datastore: transactions ---

    public Transaction newTransaction(final TransactionOptions options) {
        return new AcolyteTransaction();
    }

    public Transaction newTransaction() {
        return new AcolyteTransaction();
    }

    public Transaction newTransaction(final DatastoreExecutionOptions options) {
        return new AcolyteTransaction();
    }

    public Transaction newTransaction(final TransactionOptions transactionOptions,
                                      final DatastoreExecutionOptions options) {
        return new AcolyteTransaction();
    }

    public <T> T runInTransaction(final TransactionCallable<T> callable) {
        return transact(callable);
    }

    public <T> T runInTransaction(final TransactionCallable<T> callable,
                                  final TransactionOptions options) {
        return transact(callable);
    }

    public Batch newBatch() {
        throw unsupported("newBatch");
    }

    // --- Datastore: keys ---

    public Key allocateId(final IncompleteKey key) {
        return answer(allocations, key, "allocateId");
    }

    public List<Key> allocateId(final IncompleteKey... keys) {
        return allocateAll(Arrays.asList(keys));
    }

    public List<Key> allocateId(final List<IncompleteKey> keys,
                                final DatastoreExecutionOptions options) {
        return allocateAll(keys);
    }

    public List<Key> reserveIds(final Key... keys) {
        throw unsupported("reserveIds");
    }

    public List<Key> reserveIds(final List<Key> keys,
                                final DatastoreExecutionOptions options) {
        throw unsupported("reserveIds");
    }

    public KeyFactory newKeyFactory() {
        return new KeyFactory(options.getProjectId(), options.getNamespace(),
                              options.getDatabaseId());
    }

    // --- Datastore: writes ---

    public Entity add(final FullEntity<?> entity) {
        return insert(entity);
    }

    public Entity add(final FullEntity<?> entity,
                      final DatastoreExecutionOptions options) {
        return insert(entity);
    }

    public List<Entity> add(final FullEntity<?>... entities) {
        return insertAll(Arrays.asList(entities));
    }

    public List<Entity> add(final List<FullEntity<?>> entities,
                            final DatastoreExecutionOptions options) {
        return insertAll(entities);
    }

    public void update(final Entity... entities) {
        for (final Entity entity : entities) {
            modify(entity);
        }
    }

    public void update(final List<Entity> entities,
                       final DatastoreExecutionOptions options) {
        for (final Entity entity : entities) {
            modify(entity);
        }
    }

    public Entity put(final FullEntity<?> entity) {
        return insert(entity);
    }

    public List<Entity> put(final FullEntity<?>... entities) {
        return insertAll(Arrays.asList(entities));
    }

    public List<Entity> put(final List<FullEntity<?>> entities,
                            final DatastoreExecutionOptions options) {
        return insertAll(entities);
    }

    public void delete(final Key... keys) {
        for (final Key key : keys) {
            remove(key);
        }
    }

    public void delete(final List<Key> keys,
                       final DatastoreExecutionOptions options) {
        for (final Key key : keys) {
            remove(key);
        }
    }

    // --- Datastore: reads ---

    public Entity get(final Key key) {
        return findEntity(key);
    }

    public Entity get(final Key key, final ReadOption... options) {
        return findEntity(key);
    }

    public Entity get(final Key key, final DatastoreExecutionOptions options) {
        return findEntity(key);
    }

    public Iterator<Entity> get(final Key... keys) {
        return findAll(Arrays.asList(keys)).iterator();
    }

    public Iterator<Entity> get(final Iterable<Key> keys,
                                final ReadOption... options) {
        return findAll(keys).iterator();
    }

    public Iterator<Entity> get(final Iterable<Key> keys,
                                final DatastoreExecutionOptions options) {
        return findAll(keys).iterator();
    }

    public List<Entity> fetch(final Key... keys) {
        return findAll(Arrays.asList(keys));
    }

    public List<Entity> fetch(final Iterable<Key> keys,
                              final ReadOption... options) {
        return findAll(keys);
    }

    public List<Entity> fetch(final Iterable<Key> keys,
                              final DatastoreExecutionOptions options) {
        return findAll(keys);
    }

    public <T> QueryResults<T> run(final Query<T> query) {
        return results(query);
    }

    public <T> QueryResults<T> run(final Query<T> query,
                                   final ReadOption... options) {
        return results(query);
    }

    public <T> QueryResults<T> run(final Query<T> query,
                                   final ExplainOptions explainOptions,
                                   final ReadOption... options) {
        throw unsupported("run with ExplainOptions");
    }

    public <T> QueryResults<T> run(final Query<T> query,
                                   final DatastoreExecutionOptions options) {
        return results(query);
    }

    public AggregationResults runAggregation(final AggregationQuery query) {
        throw unsupported("runAggregation");
    }

    public AggregationResults runAggregation(final AggregationQuery query,
                                             final ExplainOptions explainOptions) {
        throw unsupported("runAggregation");
    }

    public AggregationResults runAggregation(final AggregationQuery query,
                                             final ReadOption... options) {
        throw unsupported("runAggregation");
    }

    public AggregationResults runAggregation(final AggregationQuery query,
                                             final ExplainOptions explainOptions,
                                             final ReadOption... options) {
        throw unsupported("runAggregation");
    }

    public AggregationResults runAggregation(final AggregationQuery query,
                                             final DatastoreExecutionOptions options) {
        throw unsupported("runAggregation");
    }

    // --- Lifecycle ---

    public void close() {
        closed = true;
    }

    public boolean isClosed() {
        return closed;
    }

    // --- Routing ---

    private <T> T transact(final TransactionCallable<T> callable) {
        final AcolyteTransaction tx = new AcolyteTransaction();

        try {
            final T result = callable.run(tx);
            tx.commit();
            return result;
        } catch (Exception e) {
            if (tx.isActive()) {
                tx.rollback();
            }

            throw new DatastoreException(BaseServiceException.UNKNOWN_CODE,
                                         e.getMessage(), null, e);
        }
    }

    private List<Key> allocateAll(final List<IncompleteKey> keys) {
        final List<Key> allocated = new ArrayList<>(keys.size());

        for (final IncompleteKey key : keys) {
            allocated.add(answer(allocations, key, "allocateId"));
        }

        return allocated;
    }

    private Entity insert(final FullEntity<?> entity) {
        return answer(inserts, entity, "put/add");
    }

    private List<Entity> insertAll(final List<FullEntity<?>> entities) {
        final List<Entity> written = new ArrayList<>(entities.size());

        for (final FullEntity<?> entity : entities) {
            written.add(insert(entity));
        }

        return written;
    }

    private void modify(final Entity entity) {
        answer(updates, entity, "update");
    }

    private void remove(final Key key) {
        answer(deletes, key, "delete");
    }

    private Entity findEntity(final Key key) {
        return answer(gets, key, "get");
    }

    private List<Entity> findAll(final Iterable<Key> keys) {
        final List<Entity> found = new ArrayList<>();

        for (final Key key : keys) {
            final Entity entity = findEntity(key);

            if (entity != null) {
                found.add(entity);
            }
        }

        return found;
    }

    @SuppressWarnings("unchecked")
    private <T> QueryResults<T> results(final Query<T> query) {
        final List<T> items =
            (List<T>) (List<?>) answer(queries, query, "run");

        return new ListQueryResults<T>(items);
    }

    private static <I, O> O answer(final List<Route<I, O>> routes,
                                   final I input,
                                   final String operation) {
        for (final Route<I, O> route : routes) {
            if (route.matcher.test(input)) {
                return route.answer.apply(input);
            }
        }

        throw new DatastoreException(BaseServiceException.UNKNOWN_CODE,
                                     "No Acolyte case matches " + operation + ": " + input,
                                     "unmatched-acolyte-case");
    }

    private static UnsupportedOperationException unsupported(final String operation) {
        return new UnsupportedOperationException(
            "Not supported by Acolyte Datastore: " + operation);
    }

    // --- Transaction ---

    private final class AcolyteTransaction implements Transaction {
        private boolean active = true;

        public Entity get(final Key key) {
            checkActive();
            return findEntity(key);
        }

        public Iterator<Entity> get(final Key... keys) {
            checkActive();
            return findAll(Arrays.asList(keys)).iterator();
        }

        public List<Entity> fetch(final Key... keys) {
            checkActive();
            return findAll(Arrays.asList(keys));
        }

        public <T> QueryResults<T> run(final Query<T> query) {
            checkActive();
            return results(query);
        }

        public <T> QueryResults<T> run(final Query<T> query,
                                       final ExplainOptions explainOptions) {
            throw unsupported("Transaction.run with ExplainOptions");
        }

        public AggregationResults runAggregation(final AggregationQuery query) {
            throw unsupported("Transaction.runAggregation");
        }

        public AggregationResults runAggregation(final AggregationQuery query,
                                                 final ExplainOptions explainOptions) {
            throw unsupported("Transaction.runAggregation");
        }

        public void addWithDeferredIdAllocation(final FullEntity<?>... entities) {
            throw unsupported("addWithDeferredIdAllocation");
        }

        public Entity add(final FullEntity<?> entity) {
            checkActive();
            return insert(entity);
        }

        public List<Entity> add(final FullEntity<?>... entities) {
            checkActive();
            return insertAll(Arrays.asList(entities));
        }

        public void update(final Entity... entities) {
            checkActive();

            for (final Entity entity : entities) {
                modify(entity);
            }
        }

        public void delete(final Key... keys) {
            checkActive();

            for (final Key key : keys) {
                remove(key);
            }
        }

        public void putWithDeferredIdAllocation(final FullEntity<?>... entities) {
            throw unsupported("putWithDeferredIdAllocation");
        }

        public Entity put(final FullEntity<?> entity) {
            checkActive();
            return insert(entity);
        }

        public List<Entity> put(final FullEntity<?>... entities) {
            checkActive();
            return insertAll(Arrays.asList(entities));
        }

        public Transaction.Response commit(final DatastoreExecutionOptions options) {
            return commit();
        }

        public Transaction.Response commit() {
            checkActive();
            active = false;
            whenCommit.accept(this);
            return NO_GENERATED_KEYS;
        }

        public void rollback(final DatastoreExecutionOptions options) {
            rollback();
        }

        public void rollback() {
            checkActive();
            active = false;
            whenRollback.accept(this);
        }

        public boolean isActive() {
            return active;
        }

        public Datastore getDatastore() {
            return AcolyteDatastore.this;
        }

        public ByteString getTransactionId() {
            return TRANSACTION_ID;
        }

        private void checkActive() {
            if (!active) {
                throw new DatastoreException(BaseServiceException.UNKNOWN_CODE,
                                             "Transaction is not active",
                                             "inactive-transaction");
            }
        }
    }

    // --- Builder ---

    /**
     * Declares the cases of an Acolyte datastore.
     */
    public static final class Builder {
        private final List<Route<Query<?>, List<Entity>>> queries = new ArrayList<>();
        private final List<Route<Key, Entity>> gets = new ArrayList<>();
        private final List<Route<IncompleteKey, Key>> allocations = new ArrayList<>();
        private final List<Route<FullEntity<?>, Entity>> inserts = new ArrayList<>();
        private final List<Route<Entity, Void>> updates = new ArrayList<>();
        private final List<Route<Key, Void>> deletes = new ArrayList<>();
        private Consumer<Transaction> whenCommit = tx -> {};
        private Consumer<Transaction> whenRollback = tx -> {};

        private DatastoreOptions options;

        private Builder() {}

        /**
         * Sets the options returned by {@code getOptions()}
         * (by default, offline options for project "acolyte").
         */
        public Builder options(final DatastoreOptions options) {
            this.options = options;
            return this;
        }

        /**
         * Declares a query case, answered with the entities it returns.
         */
        public Builder onQuery(final Predicate<Query<?>> matcher,
                               final Function<Query<?>, List<Entity>> answer) {
            queries.add(new Route<>(matcher, answer));
            return this;
        }

        /**
         * Declares a get case, answered with the entity of the key
         * (or null if absent).
         */
        public Builder onGet(final Predicate<Key> matcher,
                             final Function<Key, Entity> answer) {
            gets.add(new Route<>(matcher, answer));
            return this;
        }

        /**
         * Declares an allocation case, answered with the allocated key.
         */
        public Builder onAllocate(final Predicate<IncompleteKey> matcher,
                                  final Function<IncompleteKey, Key> answer) {
            allocations.add(new Route<>(matcher, answer));
            return this;
        }

        /**
         * Declares an add/put case, answered with the written entity.
         */
        public Builder onInsert(final Predicate<FullEntity<?>> matcher,
                                final Function<FullEntity<?>, Entity> answer) {
            inserts.add(new Route<>(matcher, answer));
            return this;
        }

        /**
         * Declares an update case; the action may throw a {@link DatastoreException}.
         */
        public Builder onUpdate(final Predicate<Entity> matcher,
                                final Consumer<Entity> action) {
            updates.add(new Route<>(matcher, e -> {
                action.accept(e);
                return null;
            }));
            return this;
        }

        /**
         * Declares a delete case; the action may throw a {@link DatastoreException}.
         */
        public Builder onDelete(final Predicate<Key> matcher,
                                final Consumer<Key> action) {
            deletes.add(new Route<>(matcher, k -> {
                action.accept(k);
                return null;
            }));
            return this;
        }

        /**
         * Sets the action run on transaction commit.
         */
        public Builder onCommit(final Consumer<Transaction> action) {
            this.whenCommit = action;
            return this;
        }

        /**
         * Sets the action run on transaction rollback.
         */
        public Builder onRollback(final Consumer<Transaction> action) {
            this.whenRollback = action;
            return this;
        }

        /**
         * Builds a new datastore, with its own state.
         */
        public AcolyteDatastore build() {
            return new AcolyteDatastore(this);
        }
    }

    private static final class Route<I, O> {
        final Predicate<I> matcher;
        final Function<I, O> answer;

        Route(final Predicate<I> matcher, final Function<I, O> answer) {
            this.matcher = matcher;
            this.answer = answer;
        }
    }

    private static final class ListQueryResults<V> implements QueryResults<V> {
        private final Iterator<V> items;

        ListQueryResults(final List<V> items) {
            this.items = items.iterator();
        }

        public boolean hasNext() {
            return items.hasNext();
        }

        public V next() {
            return items.next();
        }

        public Class<?> getResultClass() {
            return Entity.class;
        }

        public Cursor getCursorAfter() {
            return null;
        }

        public int getSkippedResults() {
            return 0;
        }

        public QueryResultBatch.MoreResultsType getMoreResults() {
            return QueryResultBatch.MoreResultsType.NO_MORE_RESULTS;
        }

        public Optional<ExplainMetrics> getExplainMetrics() {
            return Optional.empty();
        }
    }
}
