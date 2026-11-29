package acolyte.datastore

import com.google.cloud.datastore.{ Entity, Key, StructuredQuery }
import com.googlecode.objectify.{ Objectify, ObjectifyFactory }

import org.specs2.mutable.Specification

object ObjectifySpec extends Specification {
  "Objectify on Acolyte datastore".title

  val kind = "Person"
  def key(id: Long) = Key.newBuilder("acolyte", kind, id).build()
  def person(id: Long, name: String) =
    Entity.newBuilder(key(id)).set("name", name).build()

  def voidFn[A](f: A => Any): java.util.function.Consumer[A] =
    new java.util.function.Consumer[A] {
      def accept(a: A): Unit = { f(a); () }
    }

  def withOfy[A](ds: AcolyteDatastore)(f: Objectify => A): A = {
    val factory = new ObjectifyFactory(ds)
    factory.register(classOf[Person])
    factory.run(() => f(factory.ofy()))
  }

  "Load" should {
    "map the entity of a declared get" in {
      val ds = AcolyteDatastore.builder().
        onGet(_ == key(1L), _ => person(1L, "Foo")).build()

      val p = withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).id(1L).now()
      }

      (p.id.longValue must_=== 1L) and (p.name must_=== "Foo")
    }

    "return null for an absent entity" in {
      val ds = AcolyteDatastore.builder().onGet(_ => true, _ => null).build()

      withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).id(2L).now()
      } must beNull
    }
  }

  "Query" should {
    "map entities of a declared query" in {
      val ds = AcolyteDatastore.builder().onQuery(
        q => q.asInstanceOf[StructuredQuery[_]].getKind == kind,
        _ => java.util.Arrays.asList(person(1L, "A"), person(2L, "B"))).build()

      val people = withOfy(ds) { ofy =>
        ofy.load().`type`(classOf[Person]).list()
      }

      (people.size must_=== 2) and (people.get(0).name must_=== "A") and (people.get(1).name must_=== "B")
    }
  }

  "Save" should {
    "reach the declared insert case" in {
      var saved = Option.empty[com.google.cloud.datastore.FullEntity[_]]
      val ds = AcolyteDatastore.builder().onInsert(
        _ => true, e => { saved = Some(e); Entity.newBuilder(key(3L), e).build() }).build()

      withOfy(ds) { ofy =>
        ofy.save().entity(new Person(3L, "C")).now()
      }

      saved.map(_.getString("name")) must beSome("C")
    }
  }

  "Delete" should {
    "reach the declared delete case" in {
      var deleted = Option.empty[Key]
      val ds = AcolyteDatastore.builder().onDelete(
        _ => true, voidFn { (k: Key) => deleted = Some(k) }).build()

      withOfy(ds) { ofy =>
        ofy.delete().`type`(classOf[Person]).id(4L).now()
      }

      deleted must beSome(key(4L))
    }
  }
}
