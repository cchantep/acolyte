package acolyte.datastore

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

import com.google.cloud.datastore.{
  DatastoreException,
  Entity,
  FullEntity,
  Key => DsKey,
  StructuredQuery
}
import com.googlecode.objectify.{ Objectify, ObjectifyFactory }

import org.specs2.mutable.Specification

/** Round trips through Objectify over a tiny in-memory store. */
object ObjectifyRoundTripSpec extends Specification {
  "Objectify round trips on Acolyte datastore".title

  def voidFn[A](f: A => Any): java.util.function.Consumer[A] =
    new java.util.function.Consumer[A] {
      def accept(a: A): Unit = { f(a); () }
    }

  final class Store {
    val data = new ConcurrentHashMap[DsKey, Entity]()
    val ids = new AtomicLong(100L)

    val datastore: AcolyteDatastore = AcolyteDatastore.builder().
      onAllocate(
        _ => true,
        k => DsKey.newBuilder(k, ids.incrementAndGet()).build()).
      onInsert(_ => true, { (e: FullEntity[_]) =>
        val k = e.getKey match {
          case c: DsKey => c
          case i => DsKey.newBuilder(i.asInstanceOf[com.google.cloud.datastore.IncompleteKey], ids.incrementAndGet()).build()
        }
        val saved = Entity.newBuilder(k, e).build()
        data.put(k, saved)
        saved
      }).
      onUpdate(_ => true, voidFn { (e: Entity) => data.put(e.getKey, e) }).
      onDelete(_ => true, voidFn { (k: DsKey) => data.remove(k) }).
      onGet(_ => true, k => data.get(k)).
      onQuery(_ => true, { q =>
        val kind = q.asInstanceOf[StructuredQuery[_]].getKind
        val out = new java.util.ArrayList[Entity]()
        data.values.forEach { e =>
          if (e.getKey.getKind == kind) { out.add(e); () }
        }
        out
      }).build()
  }

  def factoryOf(ds: AcolyteDatastore): ObjectifyFactory = {
    val factory = new ObjectifyFactory(ds)
    factory.register(classOf[Thing])
    factory.register(classOf[Child])
    factory
  }

  def withOfy[A](store: Store)(f: Objectify => A): A = {
    val factory = factoryOf(store.datastore)
    factory.run(() => f(factory.ofy()))
  }

  "Basic" should {
    "round trip all property kinds, except ignored ones" in {
      val store = new Store
      val thing = new Thing("Foo")
      thing.count = 3
      thing.color = Thing.Color.GREEN
      thing.tags.add("a")
      thing.tags.add("b")
      thing.address = new Thing.Address("Paris", 75001)
      thing.ignored = "secret"

      withOfy(store) { ofy =>
        val saved = ofy.save().entity(thing).now()
        ofy.clear()
        val loaded = ofy.load().key(saved).now()

        (loaded.name must_=== "Foo") and
          (loaded.count must_=== 3) and
          (loaded.color must_=== Thing.Color.GREEN) and
          (loaded.tags.size must_=== 2) and
          (loaded.address.city must_=== "Paris") and
          (loaded.address.zip must_=== 75001) and
          (loaded.ignored must beNull)
      }
    }

    "allocate an id for a new entity" in {
      val store = new Store

      withOfy(store) { ofy =>
        val saved = ofy.save().entity(new Thing("Bar")).now()

        saved.getId.longValue must beGreaterThan(100L)
      }
    }

    "store the ignored field nowhere" in {
      val store = new Store
      val thing = new Thing("Foo")
      thing.ignored = "secret"

      withOfy(store) { ofy =>
        val saved = ofy.save().entity(thing).now()
        val raw = store.data.get(
          DsKey.newBuilder("acolyte", "Thing", saved.getId).build())

        raw.contains("ignored") must beFalse
      }
    }
  }

  "Bulk" should {
    "get several entities at once" in {
      val store = new Store

      withOfy(store) { ofy =>
        val keys = ofy.save().entities(
          new Thing("A"), new Thing("B"), new Thing("C")).now()
        ofy.clear()
        val loaded = ofy.load().keys(keys.keySet).values()
        val names = new java.util.TreeSet[String]()
        loaded.forEach(t => { names.add(t.name); () })

        names.toString must_=== "[A, B, C]"
      }
    }

    "omit absent keys" in {
      val store = new Store

      withOfy(store) { ofy =>
        ofy.load().`type`(classOf[Thing]).ids(1L, 2L).size must_=== 0
      }
    }
  }

  "Parent" should {
    "round trip an entity with an ancestor" in {
      val store = new Store

      withOfy(store) { ofy =>
        val parent = ofy.save().entity(new Thing("P")).now()
        val child = ofy.save().entity(new Child(parent, "c1")).now()
        ofy.clear()
        val loaded = ofy.load().key(child).now()

        (loaded.label must_=== "c1") and (loaded.parent must_=== parent) and
          (child.getParent[Thing] must_=== parent)
      }
    }
  }

  "Delete" should {
    "remove the entity" in {
      val store = new Store

      withOfy(store) { ofy =>
        val saved = ofy.save().entity(new Thing("X")).now()
        ofy.delete().key(saved).now()
        ofy.clear()

        ofy.load().key(saved).now() must beNull
      }
    }
  }

  "Query" should {
    "list saved entities of a kind" in {
      val store = new Store

      withOfy(store) { ofy =>
        ofy.save().entities(new Thing("A"), new Thing("B")).now()
        ofy.clear()

        ofy.load().`type`(classOf[Thing]).list().size must_=== 2
      }
    }
  }

  "Transaction" should {
    "commit saved entities" in {
      val store = new Store

      withOfy(store) { ofy =>
        ofy.transact(new Runnable {
          def run(): Unit = { ofy.save().entity(new Thing("T")).now(); () }
        })

        store.data.size must_=== 1
      }
    }
  }

  "Failure" should {
    "propagate an unmatched call as a datastore exception" in {
      val factory = factoryOf(AcolyteDatastore.builder().build())

      factory.run(() =>
        factory.ofy().load().`type`(classOf[Thing]).id(1L).now()) must
        throwA[DatastoreException]
    }
  }
}
