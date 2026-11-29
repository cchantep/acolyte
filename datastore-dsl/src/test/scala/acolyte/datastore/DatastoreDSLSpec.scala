package acolyte.datastore

import com.google.cloud.datastore.{ Key, Query, StructuredQuery }

import org.specs2.mutable.Specification

object DatastoreDSLSpec extends Specification {
  "Datastore DSL".title

  val key = Key.newBuilder("project", "Form", "f1").build()

  "Query matchers" should {
    "match queries of the given kind" in {
      val query = Query.newEntityQueryBuilder().setKind("Form").build()

      DatastoreDSL.queryOf("Form").test(query) must beTrue
    }

    "not match another kind" in {
      val query = Query.newEntityQueryBuilder().setKind("Other").build()

      DatastoreDSL.queryOf("Form").test(query) must beFalse
    }

    "match a filter equal to the declared one" in {
      val query = TestQueries.of("Form", StructuredQuery.PropertyFilter.eq("label", "Foo"), null, null)

      (DatastoreDSL.queryWith("Form", StructuredQuery.PropertyFilter.eq("label", "Foo")).test(query) must beTrue) and
        (DatastoreDSL.queryWith("Form", StructuredQuery.PropertyFilter.eq("label", "Bar")).test(query) must beFalse)
    }
  }

  "Key matchers" should {
    "match keys of the given kind" in {
      DatastoreDSL.keysOf("Form").test(key) must beTrue
    }
  }
}
