package acolyte.jdbc;

import java.sql.SQLException;
import java.util.List;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import static acolyte.jdbc.Driver.Property;
import static acolyte.jdbc.CompositeHandler.QueryHandler;

import acolyte.jdbc.DslCompositeHandler.ScalarQueryHandler;

/**
 * Acolyte DSL for JDBC.
 */
public final class AcolyteDSL {
    /**
     * Creates a configuration property for the Acolyte driver.
     *
     * @param name the name of the configuration property
     * @param value the configuration value
     * @return the created property
     */
    public static Property prop(String name, String value) {
        return new Property(name, value);
    }
    
    /**
     * Creates a connection, whose statement will be passed to given handler.
     *
     * @param h statement handler
     * @return a new Acolyte connection
     *
     * <pre>
     * {@code
     * import static acolyte.jdbc.AcolyteDSL.connection;
     *
     * connection(handler); // without connection properties
     * }}}
     * }
     * </pre>
     */
    public static Connection connection(AbstractCompositeHandler<?> h) {
        return Driver.connection(h);
    }
    
    /**
     * Creates a connection, whose statement will be passed to given handler.
     *
     * @param h the statement handler
     * @param ps the configuration properties for the new connection
     * @return a new Acolyte connection
     *
     * <pre>
     * {@code
     * import acolyte.jdbc.AcolyteDSL;
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.prop;
     *
     * // With connection property to fallback untyped null
     * connection(handler, prop("acolyte.parameter.untypedNull", "true"));
     * }
     * </pre>
     */
    public static Connection connection(AbstractCompositeHandler<?> h, Property... ps) { return Driver.connection(h, ps); }

    /**
     * Creates a connection, whose statement will be passed to given handler,
     * and whose transactions will be passed to given resource handler.
     *
     * @param h the statement handler
     * @param rh the resource handler
     * @param ps the configuration properties for the new connection
     * @return a new Acolyte connection
     */
    public static Connection connection(AbstractCompositeHandler<?> h,
                                        ResourceHandler rh,
                                        Property... ps) {
        final Properties info = new Properties();

        for (final Property p : ps) {
            info.put(p.name, p.value);
        }

        return Driver.connection(h, rh, info);
    }

    /**
     * Creates a connection, managed with given handler.
     *
     * @param h connection handler
     * @return a new Acolyte connection
     *
     * <pre>
     * {@code
     * connection(handler); // without connection properties
     * }
     * </pre>
     */
    public static Connection connection(ConnectionHandler h) {
        return Driver.connection(h);
    }    
    
    /**
     * Creates a connection, managed with given handler.
     *
     * @param h the connection handler
     * @param ps the connection properties
     * @return a new Acolyte connection
     *
     * <pre>
     * {@code
     * import acolyte.jdbc.AcolyteDSL;
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.prop;
     *
     * // With connection property to fallback untyped null
     * connection(handler, prop("acolyte.parameter.untypedNull", "true"));
     * }
     * </pre>
     */
    public static Connection connection(ConnectionHandler h, Property... ps) {
        return Driver.connection(h, ps);
    }

    /**
     * Creates an empty handler.
     *
     * <pre>
     * {@code
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.handleStatement;
     *
     * connection(handleStatement);
     * }
     * </pre>
     */
    public static final DslCompositeHandler handleStatement =
        new DslCompositeHandler(null, null, null);

    /**
     * Creates a new handler detecting all statements as queries
     * (like `handleStatement.withQueryDetection(".*").withQueryHandler(h)`).
     *
     * @param h the new query handler
     *
     * <pre>
     * {@code
     * import acolyte.jdbc.StatementHandler.Parameter;
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.handleQuery;
     *
     * connection(handleQuery((String sql, List<Parameter> ps) -> {
     *   if (sql == "SELECT * FROM Test WHERE id = ?") return aQueryResult;
     *   else return otherResult;
     * }));
     * }
     * </pre>
     */
    public static DslCompositeHandler handleQuery(QueryHandler h) {
        return AcolyteDSL.handleStatement.
            withQueryDetection(".*").withQueryHandler(h);
    }

    /**
     * Creates a new handler detecting all statements as queries
     * (like `handleStatement.withQueryDetection(".*").withQueryHandler(h)`).
     *
     * @param h the new query handler
     *
     * <pre>
     * {@code
     * import acolyte.jdbc.StatementHandler.Parameter;
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.handleQuery;
     *
     * connection(handleQuery((String sql, List<Parameter> ps) -> {
     *   if (sql == "SELECT * FROM Test WHERE id = ?") return "Foo";
     *   else return "Bar";
     * }));
     * }
     * </pre>
     */
    public static DslCompositeHandler handleQuery2(ScalarQueryHandler h) {
        return AcolyteDSL.handleStatement.
            withQueryDetection(".*").withQueryHandler2(h);
    }

    /**
     * Executes |f| using a connection accepting only queries,
     * and answering with |result| to any query.
     *
     * <pre>
     * {@code
     * import static acolyte.jdbc.AcolyteDSL.withQueryResult;
     *
     * String str = withQueryResult(queryRes, con -> "str");
     * }
     * </pre>
     */
    public static <A> A withQueryResult(QueryResult res,
                                        Function<java.sql.Connection, A> f) {

        return f.apply(connection(handleQuery((x, y) -> res)));
    }

    /**
     * Returns an update result with row |count| and generated |keys|.
     * @param count the updated (row) count
     * @param keys the generated keys
     *
     * <pre>
     * {@code
     * import acolyte.jdbc.AcolyteDSL.updateResult;
     * import acolyte.jdbc.RowLists;
     *
     * updateResult(2, RowLists.stringList("a", "b"));
     * }
     * </pre>
     */
    public static UpdateResult updateResult(int count, RowList<?> keys) {
        return new UpdateResult(count).withGeneratedKeys(keys);
    }

    /**
     * Returns a resource handler intercepting transaction commit or rollback.
     *
     * @param whenCommit the function handling commit
     * @param whenRollback the function handling rollback
     *
     * <pre>
     * {@code
     * import static acolyte.jdbc.AcolyteDSL.connection;
     * import static acolyte.jdbc.AcolyteDSL.handleStatement;
     * import static acolyte.jdbc.AcolyteDSL.handleTransaction;
     *
     * connection(handleStatement, handleTransaction(con -> {}, con -> {}));
     * }
     * </pre>
     *
     * @see java.sql.Connection#commit()
     * @see java.sql.Connection#rollback()
     */
    public static ResourceHandler handleTransaction(
        final Consumer<Connection> whenCommit,
        final Consumer<Connection> whenRollback) {

        return new ResourceHandler() {
            public void whenCommitTransaction(Connection con) {
                whenCommit.accept(con);
            }

            public void whenRollbackTransaction(Connection con) {
                whenRollback.accept(con);
            }
        };
    }

    /**
     * Executes |f| using a debug connection, which passes each executed
     * query to |printer| and does not answer it.
     *
     * @param printer the operation printing each executed query (SQL and parameters)
     * @param f the function working with the debug connection
     * @throws SQLException if closing the debug connection fails
     *
     * <pre>
     * {@code
     * import static acolyte.jdbc.AcolyteDSL.debuging;
     *
     * debuging((sql, ps) -> System.out.println(sql), con -> {
     *   con.prepareStatement("SELECT * FROM Test WHERE id = ?").executeQuery();
     *   return null;
     * });
     * }
     * </pre>
     */
    public static <A> void debuging(
        final BiConsumer<String, List<StatementHandler.Parameter>> printer,
        final ConnectionAction<A> f) throws SQLException {

        final java.sql.Connection con = connection(handleQuery((sql, ps) -> {
            printer.accept(sql, ps);
            throw DebugException.INSTANCE;
        }));

        try {
            f.apply(con);
        } catch (SQLException e) {
            if (e.getCause() != DebugException.INSTANCE) throw e;
        } finally {
            con.close();
        }
    }

    /**
     * Executes |f| using a debug connection, printing each executed query
     * to standard output.
     *
     * @param f the function working with the debug connection
     * @throws SQLException if closing the debug connection fails
     *
     * @see #debuging(BiConsumer, Function)
     */
    public static <A> void debuging(
        final ConnectionAction<A> f) throws SQLException {

        debuging((sql, ps) -> System.out.println(
                      "Executed query: " + sql + ", " + ps), f);
    }

    /**
     * Function working with a JDBC connection, able to throw {@link SQLException}.
     */
    public static interface ConnectionAction<A> {
        A apply(java.sql.Connection con) throws SQLException;
    }

    private static final class DebugException extends RuntimeException {
        static final DebugException INSTANCE = new DebugException();

        private DebugException() {
            super(null, null, false, false);
        }
    }
}
