package acolyte.datastore

import com.google.cloud.datastore.{
  DatastoreException,
  Entity,
  Key,
  StructuredQuery
}
import com.googlecode.objectify.{ Objectify, ObjectifyFactory }

import org.specs2.mutable.Specification

object DatastoreDSLObjectifySpec extends Specification {
  "Datastore DSL with Objectify".title

  val kind = "Person"
  def key(id: Long) = Key.newBuilder("acolyte", kind, id).build()
  def person(id: Long, name: String) =
    Entity.newBuilder(key(id)).set("name", name).build()

  def withOfy[A](ds: AcolyteDatastore)(f: Objectify => A): A = {
    val factory = new ObjectifyFactory(ds)
    factory.register(classOf[Person])
    factory.run(() => f(factory.ofy()))
  }

  "Key matchers" should {
    "route loads by key" in {
      val ds = AcolyteDatastore.builder().
        onGet(DatastoreDSL.keyOf(key(1L)), _ => person(1L, "Foo")).
        onGet(DatastoreDSL.keysOf(kind), _ => null).build()

      withOfy(ds) { ofy =>
        val found = ofy.load().`type`(classOf[Person]).id(1L).now()
        val absent = ofy.load().`type`(classOf[Person]).id(2L).now()

        (found.name must_=== "Foo") and (absent must beNull)
      }
    }
  }

  "Query matchers" should {
    "match the kind of an Objectify query" in {
      val ds = AcolyteDatastore.builder().onQuery(
        DatastoreDSL.queryOf(kind),
        _ => DatastoreDSL.entities(person(1L, "A"), person(2L, "B"))).build()

      withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).list().size must_=== 2
      }
    }

    "match the filter of an Objectify query" in {
      val ds = AcolyteDatastore.builder().onQuery(
        DatastoreDSL.queryWith(
          kind, StructuredQuery.PropertyFilter.eq("name", "Foo")),
        _ => DatastoreDSL.entities(person(1L, "Foo"))).build()

      withOfy(ds) { ofy =>
        val found = ofy.load().`type`(classOf[Person]).
          filter("name", "Foo").list()

        (found.size must_=== 1) and (found.get(0).name must_=== "Foo")
      }
    }

    "not match another filter value" in {
      val ds = AcolyteDatastore.builder().onQuery(
        DatastoreDSL.queryWith(
          kind, StructuredQuery.PropertyFilter.eq("name", "Foo")),
        _ => DatastoreDSL.entities(person(1L, "Foo"))).build()

      withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).filter("name", "Bar").
          list() must throwA[DatastoreException]
      }
    }
  }

  "Failure" should {
    "surface through Objectify" in {
      val ds = AcolyteDatastore.builder().onGet(
        DatastoreDSL.keysOf(kind),
        _ => throw DatastoreDSL.failure(14, "unavailable")).build()

      withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).id(1L).now() must
          throwA[DatastoreException]("unavailable")
      }
    }
  }
}
