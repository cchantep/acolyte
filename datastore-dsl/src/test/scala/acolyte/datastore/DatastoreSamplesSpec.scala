package acolyte.datastore

import java.util.concurrent.ConcurrentHashMap

import com.google.cloud.datastore.{
  Datastore,
  DatastoreException,
  DatastoreReaderWriter,
  Entity,
  FullEntity,
  Key,
  Query,
  StructuredQuery
}
import com.google.cloud.datastore.StructuredQuery.{ OrderBy, PropertyFilter }

import org.specs2.mutable.Specification

/** Scenarios inspired by the official Datastore Java samples. */
object DatastoreSamplesSpec extends Specification {
  "Datastore samples".title

  val kind = "Task"
  def key(name: String) = Key.newBuilder("acolyte", kind, name).build()

  def task(name: String, desc: String, done: Boolean = false) =
    Entity.newBuilder(key(name)).
      set("description", desc).set("done", done).build()

  def voidFn[A](f: A => Any): java.util.function.Consumer[A] =
    new java.util.function.Consumer[A] {
      def accept(a: A): Unit = { f(a); () }
    }

  def drain[T](it: java.util.Iterator[T]): List[T] =
    if (it.hasNext) it.next() :: drain(it) else Nil

  "Entities" should {
    "be upserted" in {
      val t = task("sample", "Learn Cloud Datastore")
      val ds = AcolyteDatastore.builder().
        onInsert(_ => true, _ => t).build()

      ds.put(Entity.newBuilder(key("sample")).
        set("description", "Learn Cloud Datastore").
        set("done", false).build()) must_=== t
    }

    "be inserted under an allocated key" in {
      val ds = AcolyteDatastore.builder().
        onAllocate(
          DatastoreDSL.incompleteKeysOf(kind),
          k => Key.newBuilder(k, 1234L).build()).build()
      val incomplete = ds.newKeyFactory().setKind(kind).newKey()
      val allocated = ds.allocateId(incomplete)

      allocated.getId.longValue must_=== 1234L
    }

    "not be inserted twice" in {
      val ds = AcolyteDatastore.builder().
        onInsert(_ => true, _ =>
          throw DatastoreDSL.failure(6, "entity already exists")).build()

      ds.add(task("sample", "Again")) must throwA[DatastoreException](
        "already exists")
    }

    "be looked up by key" in {
      val t = task("sample", "Learn")
      val ds = AcolyteDatastore.builder().
        onGet(DatastoreDSL.keyOf(key("sample")), _ => t).build()

      (ds.get(key("sample")) must_=== t) and
        (ds.get(key("other")) must throwA[DatastoreException])
    }

    "be updated" in {
      var updated = List.empty[Entity]
      val ds = AcolyteDatastore.builder().
        onUpdate(DatastoreDSL.entitiesOf(kind), voidFn { (e: Entity) => updated = e :: updated }).build()

      ds.update(task("sample", "Done it", done = true))

      updated.map(_.getBoolean("done")) must_=== List(true)
    }

    "not be updated when missing" in {
      val ds = AcolyteDatastore.builder().
        onUpdate(_ => true, _ =>
          throw DatastoreDSL.failure(5, "no entity to update")).build()

      ds.update(task("missing", "x")) must throwA[DatastoreException](
        "no entity to update")
    }

    "be deleted" in {
      var deleted = List.empty[Key]
      val ds = AcolyteDatastore.builder().
        onDelete(DatastoreDSL.keysOf(kind), voidFn { (k: Key) => deleted = k :: deleted }).build()

      ds.delete(key("sample"))

      deleted must_=== List(key("sample"))
    }
  }

  "Batch operations" should {
    val a = task("a", "A")
    val b = task("b", "B")

    "get several entities, in order" in {
      val ds = AcolyteDatastore.builder().
        onGet(DatastoreDSL.keyOf(key("a")), _ => a).
        onGet(DatastoreDSL.keyOf(key("b")), _ => b).build()

      drain(ds.get(key("a"), key("b"))) must_=== List(a, b)
    }

    "put several entities" in {
      val ds = AcolyteDatastore.builder().
        onInsert(_ => true, { (e: FullEntity[_]) =>
          Entity.newBuilder(e.getKey.asInstanceOf[Key], e).build()
        }).build()

      ds.put(a, b).size must_=== 2
    }

    "delete several keys" in {
      var deleted = 0
      val ds = AcolyteDatastore.builder().
        onDelete(_ => true, voidFn { (_: Key) => deleted += 1 }).build()

      ds.delete(key("a"), key("b"))

      deleted must_=== 2
    }
  }

  "Queries" should {
    val a = task("a", "A")

    "filter on a property" in {
      val filter = PropertyFilter.eq("done", false)
      val ds = AcolyteDatastore.builder().
        onQuery(
          DatastoreDSL.queryWith(kind, filter),
          _ => DatastoreDSL.entities(a)).build()
      val query = TestQueries.of(kind, filter, null, null)

      drain(ds.run(query)) must_=== List(a)
    }

    "filter on an ancestor" in {
      val parent = Key.newBuilder("acolyte", "TaskList", "default").build()
      val filter = PropertyFilter.hasAncestor(parent)
      val ds = AcolyteDatastore.builder().
        onQuery(
          DatastoreDSL.queryWith(kind, filter),
          _ => DatastoreDSL.entities(a)).build()
      val query = TestQueries.of(kind, filter, null, null)

      drain(ds.run(query)) must_=== List(a)
    }

    "be ordered and limited" in {
      val ds = AcolyteDatastore.builder().
        onQuery({ (q: Query[_]) =>
          val s = q.asInstanceOf[StructuredQuery[_]]
          s.getLimit == 10 && s.getOrderBy.size == 1
        }, _ => DatastoreDSL.entities(a)).build()
      val query = TestQueries.of(kind, null, OrderBy.desc("created"), 10)

      drain(ds.run(query)) must_=== List(a)
    }

    "not match another kind" in {
      val ds = AcolyteDatastore.builder().
        onQuery(DatastoreDSL.queryOf(kind), _ => DatastoreDSL.entities(a)).
        build()
      val query = Query.newEntityQueryBuilder().setKind("Other").build()

      ds.run(query) must throwA[DatastoreException]
    }
  }

  "Transactions" should {
    final class Bank {
      val balances = new ConcurrentHashMap[Key, Long]()
      var commits = 0
      var rollbacks = 0

      def account(name: String) = Key.newBuilder("acolyte", "Account", name).build()

      def entity(k: Key) = Entity.newBuilder(k).set("balance", balances.get(k)).build()

      val datastore: Datastore = AcolyteDatastore.builder().
        onGet(k => balances.containsKey(k), k => entity(k)).
        onUpdate(_ => true, voidFn { (e: Entity) => balances.put(e.getKey, e.getLong("balance")) }).
        onCommit(_ => commits += 1).
        onRollback(_ => rollbacks += 1).build()

      def transfer(from: Key, to: Key, amount: Long): Option[Void] =
        Option(datastore.runInTransaction[Void] { (tx: DatastoreReaderWriter) =>
          val src = tx.get(from)
          val dst = tx.get(to)

          if (src.getLong("balance") < amount)
            throw new IllegalStateException("insufficient funds")

          tx.update(
            Entity.newBuilder(src).set("balance", src.getLong("balance") - amount).build(),
            Entity.newBuilder(dst).set("balance", dst.getLong("balance") + amount).build())
          null
        })
    }

    "transfer funds atomically" in {
      val bank = new Bank
      val (a, b) = (bank.account("a"), bank.account("b"))
      bank.balances.put(a, 100L)
      bank.balances.put(b, 10L)

      bank.transfer(a, b, 30L)

      (bank.balances.get(a) must_=== 70L) and
        (bank.balances.get(b) must_=== 40L) and
        (bank.commits must_=== 1) and (bank.rollbacks must_=== 0)
    }

    "roll back when funds are insufficient" in {
      val bank = new Bank
      val (a, b) = (bank.account("a"), bank.account("b"))
      bank.balances.put(a, 5L)
      bank.balances.put(b, 10L)

      (bank.transfer(a, b, 30L) must throwA[DatastoreException]) and
        (bank.balances.get(a) must_=== 5L) and
        (bank.balances.get(b) must_=== 10L) and
        (bank.commits must_=== 0) and (bank.rollbacks must_=== 1)
    }

    "get or create an entity" in {
      var created = List.empty[FullEntity[_]]
      val ds = AcolyteDatastore.builder().
        onGet(_ => true, _ => null).
        onInsert(_ => true, { (e: FullEntity[_]) =>
          created = e :: created
          Entity.newBuilder(e.getKey.asInstanceOf[Key], e).build()
        }).build()

      val result = ds.runInTransaction[Entity] { (tx: DatastoreReaderWriter) =>
        Option(tx.get(key("sample"))).getOrElse(
          tx.put(task("sample", "Created")))
      }

      (result.getString("description") must_=== "Created") and
        (created.size must_=== 1)
    }
  }
}
